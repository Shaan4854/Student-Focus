package com.shaanguard.studyfocus

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.*
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.database.ContentObserver
import android.provider.Settings
import android.text.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.time.*
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val store by lazy { FocusStore.get(this) }
    private val workers=Executors.newSingleThreadExecutor()
    // Dialog identities are local to this Activity. A delayed callback from a
    // dismissed/replaced editor must never write a different or duplicate rule.
    private var choicePrompt:AlertDialog?=null
    private var syncUpdateChoice:(()->Unit)?=null
    private var activeRuleEditor:AlertDialog?=null
    private var activeRuleConfirmation:AlertDialog?=null
    private var tab="today"
    private val tabs=listOf("today","rules","focus","plan","insights")
    private val pages=tabs+"settings"
    lateinit var ui:UiKit
        private set
    private lateinit var surface:FrameLayout
    private var shellRoot:LinearLayout?=null
    // Effective policy last applied to the two retained canvas drawables. The
    // power-mode receiver deliberately does not run while the Activity is paused.
    private var canvasLight:Boolean?=null
    private fun syncCanvasPolicy(){
        val root=shellRoot?:return
        val light=ui.economy
        if(canvasLight==light)return
        canvasLight=light
        if(light)SceneCache.trim()
        ui.backdrop(root)
        (displayed as? ScrollView)?.let{ui.backdrop(it)}
    }
    private lateinit var settingsShortcut:FrameLayout
    private lateinit var navigation:LinearLayout
    private lateinit var navPill:View
    private data class NavItem(val root:LinearLayout,val icon:FieldIcon,val label:TextView)
    private val navItems=linkedMapOf<String,NavItem>()
    private var navigationPage:String?=null
    private var livePageRefresh:(()->Long?)?=null
    // Rows, filter membership and editor click targets depend on the saved rule revision.
    private var rulesNeedRebind:(()->Boolean)?=null
    private var liveBoundary:Long?=null
    // Only the visible diagnostics dialog owns this one-shot-on-resume binding.
    private var onDiagnosticReturn:(()->Unit)?=null
    private var onDiagnosticModesChange:(()->Unit)?=null
    // A different Activity may edit the saved launch setup while this one is stopped.
    // Reconcile only when returning to an existing launch surface, not at timer ticks.
    internal var onLaunchDraftReturn:(()->Unit)?=null
    private var protectionSubscription:AutoCloseable?=null
    private var scaleListening=false
    private var explicitThemeRequest=false
    private var animateThemeOnce=false
    private var tabScroll=mutableMapOf<String,Int>()
    private var started=false
    private var displayed:View?=null
    private val main=Handler(Looper.getMainLooper())
    // Guard only the handoff to Android, never the document contents or the returning result.
    private var exportPickerLaunching=false
    private var resumed=false
    // Activity pause/stop can precede the separate window focus/visibility callback.
    // A queued click must not acquire audio focus in that intermediate state.
    internal fun focusAudioResumed():Boolean=resumed
    private var tabChanged=false
    private var ruleFilter="All"
    private var rulePage=0
    private var todayBoundary=Long.MAX_VALUE
    private var clockListening=false
    // The visible Plan/Insights page owns the civil-calendar event callback.
    // Insights selections live only while visiting this tab, never in the ledger.
    internal var insightsSubjectPeriod=1
    internal var insightsHistoryDay:LocalDate?=null
    internal var onPlannerCalendarEvent:(()->Unit)?=null
    private val scaleObserver=object:ContentObserver(main){
        override fun onChange(selfChange:Boolean){
            if(resumed&&::ui.isInitialized&&!ui.motion.profile().animate)ui.motion.stopAll()
        }
    }
    private val clockChange=object:BroadcastReceiver(){
        override fun onReceive(c:Context,i:Intent){
            if(!resumed)return
            when(i.action){
                NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED,NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED->onDiagnosticModesChange?.invoke()
                Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,Intent.ACTION_DATE_CHANGED->onPlannerCalendarEvent?.invoke()
            }
            if(i.action==PowerManager.ACTION_POWER_SAVE_MODE_CHANGED){
                ui.motion.stopAll()
                syncCanvasPolicy()
            }
            requestLiveRefresh()
        }
    }
    private val repaint=Runnable{if(resumed)refreshLivePage()}
    private val boundaryRepaint=Runnable{if(resumed)refreshLivePage()}
    private fun requestLiveRefresh(){main.removeCallbacks(repaint);main.post(repaint)}
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(resumed&&(key==UpdateChecker.OPT_IN||key==null))syncUpdateChoice?.invoke()
        if(resumed&&key in setOf("guard_health_changed","session_seq","pause_until_wall","consented","protection_enabled",FocusStore.RULES_REVISION))requestLiveRefresh()
        if(resumed&&key in setOf(MotionPolicy.PREF_QUALITY,MotionPolicy.PREF_REDUCE,"economy")){
            ui.motion.stopAll()
            syncCanvasPolicy()
        }
    }
    private var registeredBack:Any?=null
    @android.annotation.TargetApi(33)
    private object NativeBack {
        fun add(a:MainActivity):Any {
            val cb=android.window.OnBackInvokedCallback{a.navigate("today")}
            a.onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cb)
            return cb
        }
        fun drop(a:MainActivity, cb:Any){a.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb as android.window.OnBackInvokedCallback)}
    }
    private fun updateBack(){
        if(Build.VERSION.SDK_INT>=33){
            val want=tab!="today"
            if(want && registeredBack==null)registeredBack=NativeBack.add(this)
            if(!want)registeredBack?.let{NativeBack.drop(this,it);registeredBack=null}
        }
    }

    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        if(packageName.endsWith(".lab")&&!store.prefs.contains(UiKit.THEME_KEY))
            store.prefs.edit().putString(UiKit.THEME_KEY,"paper").apply()
        tab=(state?.getString("page")?:if(intent?.action==NotificationManager.ACTION_AUTOMATIC_ZEN_RULE)"settings" else intent?.getStringExtra("tab")?:"today").lowercase(Locale.ROOT).takeIf{it in pages}?:"today"
        state?.getIntArray("offsets")?.forEachIndexed{i,n->if(i<pages.size)tabScroll[pages[i]]=n}
        animateThemeOnce=state?.getBoolean("explicit_theme_transition",false)==true
        applyDisplayTheme()
        refresh()
    }
    private fun applyDisplayTheme(){
        val dark=store.prefs.getBoolean("dark",false)
        setTheme(if(dark) R.style.AppThemeNight else R.style.AppTheme)
        ui=UiKit(this,dark)
        window.statusBarColor=ui.paper;window.navigationBarColor=ui.paper
        if(Build.VERSION.SDK_INT>=29){window.isNavigationBarContrastEnforced=false;window.isStatusBarContrastEnforced=false}
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility=if(dark)0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }
    override fun onResume(){
        super.onResume();resumed=true;exportPickerLaunching=false
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        NotificationFocus.reconcile(this)
        // Runtime protection snapshots are event-driven; no permanent listener or polling.
        protectionSubscription=ProtectionRuntime.subscribe{requestLiveRefresh()}
        scaleListening=runCatching{
            contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,scaleObserver)
            true
        }.getOrDefault(false)
        val filter=IntentFilter().apply{
            addAction(Intent.ACTION_TIME_CHANGED);addAction(Intent.ACTION_TIMEZONE_CHANGED);addAction(Intent.ACTION_DATE_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            if(Build.VERSION.SDK_INT>=35){
                addAction(NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED)
                addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED)
            }
        }
        clockListening=runCatching{if(Build.VERSION.SDK_INT>=33)registerReceiver(clockChange,filter,Context.RECEIVER_NOT_EXPORTED) else registerReceiver(clockChange,filter);true}.getOrDefault(false)
        syncCanvasPolicy()
        syncUpdateChoice?.invoke()
        if(started)onLaunchDraftReturn?.invoke()
        if(started||livePageRefresh!=null)refreshLivePage(forceUnbound=started)else scheduleLiveBoundary()
        started=true
        onDiagnosticReturn?.invoke()
        if(!packageName.endsWith(".lab")&&store.prefs.getBoolean(UpdateChecker.OPT_IN,false))checkUpdates(false)
    }
    override fun onPause(){
        resumed=false;choicePrompt?.dismiss();choicePrompt=null
        store.prefs.unregisterOnSharedPreferenceChangeListener(listener)
        protectionSubscription?.close();protectionSubscription=null
        if(clockListening)unregisterReceiver(clockChange);clockListening=false
        if(scaleListening)contentResolver.unregisterContentObserver(scaleObserver);scaleListening=false
        main.removeCallbacks(repaint);main.removeCallbacks(boundaryRepaint);ui.motion.stopAll()
        runCatching{SessionStore.checkpoint(this)}
        super.onPause()
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(!hasFocus&&::ui.isInitialized)ui.motion.stopAll()
        if(hasFocus&&resumed&&animateThemeOnce){
            animateThemeOnce=false;displayed?.let{ui.motion.enter(it)}
        }
    }
    override fun onSaveInstanceState(out:Bundle){
        rememberScroll();out.putString("page",tab);out.putIntArray("offsets",pages.map{tabScroll[it]?:0}.toIntArray())
        if(explicitThemeRequest){out.putBoolean("explicit_theme_transition",true);explicitThemeRequest=false}
        super.onSaveInstanceState(out)
    }
    override fun onNewIntent(i:Intent){super.onNewIntent(i);setIntent(i);if(i.action==NotificationManager.ACTION_AUTOMATIC_ZEN_RULE)navigate("settings")else i.getStringExtra("tab")?.let{navigate(it)}}
    override fun onTrimMemory(level:Int){
        super.onTrimMemory(level)
        if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)SceneCache.trim()
    }
    override fun onDestroy(){syncUpdateChoice=null;onLaunchDraftReturn=null;onDiagnosticReturn=null;onDiagnosticModesChange=null;onPlannerCalendarEvent=null;protectionSubscription?.close();protectionSubscription=null;main.removeCallbacks(repaint);main.removeCallbacks(boundaryRepaint);if(::ui.isInitialized)ui.motion.stopAll();workers.shutdownNow();super.onDestroy()}
    override fun onBackPressed(){if(tab!="today")navigate("today") else super.onBackPressed()}
    internal fun launchExportPicker(page:View,intent:Intent){
        // Ignore already queued taps from a removed page or after leaving the Activity.
        // Release on result, a fresh foreground visit, or an immediate launch failure.
        if(exportPickerLaunching||!resumed||isFinishing||isDestroyed||displayed!==page||!page.isAttachedToWindow)return
        exportPickerLaunching=true
        try{startActivityForResult(intent,FocusPages.EXPORT_REQUEST)}
        catch(e:RuntimeException){exportPickerLaunching=false;throw e}
    }
    @Deprecated("Framework delegate")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==FocusPages.EXPORT_REQUEST)exportPickerLaunching=false
        FocusPages.finishExport(this,requestCode,resultCode,data)
    }
    private fun rememberScroll(){(displayed as? ScrollView)?.let{tabScroll[tab]=it.scrollY}}
    fun navigate(tab:String){
        val next=tab.lowercase(Locale.ROOT);if(next !in pages)return
        if(next==this.tab && displayed!=null)return
        choicePrompt?.dismiss();choicePrompt=null
        if(this.tab=="insights"){insightsSubjectPeriod=1;insightsHistoryDay=null}
        tabChanged=true;rememberScroll();this.tab=next;displayed=null;refresh()
    }
    fun refreshTop(){tabScroll[tab]=0;displayed=null;refresh()}

    /** A page may bind its own native labels during construction. The callback updates
     * only the visible page and returns the next absolute wall-clock data boundary. */
    fun bindLivePageRefresh(update:()->Long?){livePageRefresh=update}
    private fun refreshLivePage(forceUnbound:Boolean=false){
        if(!resumed||isFinishing||isDestroyed)return
        if(rulesNeedRebind?.invoke()==true){refresh();return}
        val update=livePageRefresh
        if(update!=null&&displayed?.isAttachedToWindow==true){
            liveBoundary=update()
            scheduleLiveBoundary()
        }else if(forceUnbound||tab=="today"||tab=="settings")refresh()
    }
    private fun scheduleLiveBoundary(){
        // Do not remove a fresh runtime event posted during an in-place update.
        main.removeCallbacks(boundaryRepaint)
        if(!resumed)return
        val now=System.currentTimeMillis()
        val until=pauseUntil(now).takeIf{it>now}?:Long.MAX_VALUE
        val pageBoundary=liveBoundary?.takeIf{it>now}?:Long.MAX_VALUE
        val next=minOf(until,pageBoundary,if(tab=="today"&&todayBoundary>now)todayBoundary else Long.MAX_VALUE)
        if(next!=Long.MAX_VALUE)main.postDelayed(boundaryRepaint,(next-now)+80L)
    }

    /** Header, content host and navigation are created once for this Activity appearance.
     * Page edits may still replace page content, but never destroy the stable nav controls. */
    private fun ensureShell(){
        if(shellRoot!=null)return
        val outer=ui.column().apply{ui.backdrop(this)}
        shellRoot=outer;canvasLight=ui.economy
        // Keep the stock system insets and system navigation available at all times.
        if(Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(false)
            outer.setOnApplyWindowInsetsListener{v,ins->
                val bars=ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);ins
            }
        }
        val header=ui.horizontal();ui.pad(header,18,1,8,1)
        val brand=ui.horizontal();brand.gravity=Gravity.CENTER_VERTICAL
        brand.addView(ui.symbol(ui.skinGlyph,ui.lime,ui.deep,29),LinearLayout.LayoutParams(ui.dp(29),ui.dp(29)))
        val label=ui.text(if(ui.style=="orbit")"student focus" else if(ui.style=="pop")"STUDENT FOCUS" else "Student Focus",18,ui.ink,760)
        if(ui.style!="orbit")label.typeface=ui.displayFace(if(ui.style=="koi")400 else 700)
        label.letterSpacing=-.035f;ui.pad(label,7,0,0,0);brand.addView(label)
        header.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        settingsShortcut=FrameLayout(this).apply{
            ui.ripple(this,Color.TRANSPARENT,22);ui.tactile(this);minimumWidth=ui.dp(48);minimumHeight=ui.dp(48)
            contentDescription="Open settings";isFocusable=true;setOnClickListener{navigate("settings")}
            addView(FieldIcon(context,"settings",ui.ink).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},FrameLayout.LayoutParams(ui.dp(23),ui.dp(23),Gravity.CENTER))
        }
        val appearance=FrameLayout(this).apply{
            ui.ripple(this,Color.TRANSPARENT,22);contentDescription="Choose a visual theme"
            minimumWidth=ui.dp(48);minimumHeight=ui.dp(48);isFocusable=true;ui.tactile(this);setOnClickListener{themePicker()}
            addView(FieldIcon(context,"spark",ui.accent).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},FrameLayout.LayoutParams(ui.dp(21),ui.dp(21),Gravity.CENTER))
        }
        header.addView(appearance,LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)))
        header.addView(settingsShortcut,LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));outer.addView(header)
        surface=FrameLayout(this);outer.addView(surface,LinearLayout.LayoutParams(-1,0,1f))
        ui.divider(outer)
        val bar=FrameLayout(this);bar.setBackgroundColor(ui.surface)
        navigation=ui.horizontal();navigation.gravity=Gravity.CENTER;ui.pad(navigation,4,2,4,2)
        navPill=View(this).apply{
            background=ui.box(if(ui.style=="orbit")ui.soft else ui.skinAction,18)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;visibility=View.INVISIBLE
        }
        bar.addView(navPill,FrameLayout.LayoutParams(ui.dp(52),ui.dp(28),Gravity.TOP or Gravity.LEFT).apply{topMargin=ui.dp(4)})
        for(key in tabs){
            val item=ui.column();item.gravity=Gravity.CENTER;item.minimumHeight=ui.dp(53);item.isFocusable=true;ui.ripple(item,Color.TRANSPARENT,15)
            val icon=FieldIcon(this,if(key=="today")ui.skinGlyph else if(key=="plan")"calendar" else key,ui.muted)
            icon.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            item.addView(icon,LinearLayout.LayoutParams(ui.dp(21),ui.dp(21)));ui.gap(item,3)
            val name=key.replaceFirstChar{it.uppercaseChar()}
            val labelView=ui.text(name,12,ui.muted,500)
            labelView.gravity=Gravity.CENTER;labelView.textAlignment=View.TEXT_ALIGNMENT_CENTER
            labelView.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // The clickable tab owns the accessible name; its first word must
            // follow the visible caption, including when a smaller label is needed.
            val estimatedWidth=(ui.dp(resources.configuration.screenWidthDp)-ui.dp(8))/tabs.size
            labelView.text=navCaption(key,labelView,estimatedWidth)
            item.addView(labelView,LinearLayout.LayoutParams(-1,-2))
            item.setOnClickListener{navigate(key)}
            val navItem=NavItem(item,icon,labelView)
            navItems[key]=navItem;syncNavName(key,navItem)
            navigation.addView(item,LinearLayout.LayoutParams(0,-2,1f))
        }
        bar.addView(navigation,FrameLayout.LayoutParams(-1,-2));outer.addView(bar)
        navigation.addOnLayoutChangeListener{_,l,t,r,b,ol,ot,orr,ob->
            for((key,item)in navItems){
                val width=item.root.width-item.label.paddingLeft-item.label.paddingRight
                if(width>0){
                    applyText(item.label,navCaption(key,item.label,width))
                    syncNavName(key,item)
                }
            }
            if(r-l!=orr-ol||b-t!=ob-ot||navPill.visibility!=View.VISIBLE)positionPill(false)
        }
        setContentView(outer)
    }
    private fun syncNavName(key:String,item:NavItem){
        val destination=key.replaceFirstChar{it.uppercaseChar()}
        val caption=item.label.text.toString()
        val name=if(caption==destination)destination else "$caption, $destination"
        val description=if(item.root.isSelected)"$name, current tab" else name
        // A redundant accessibility update can interrupt speech on some services.
        if(item.root.contentDescription!=description)item.root.contentDescription=description
    }
    private fun navCaption(key:String,label:TextView,widthPx:Int):String {
        val full=key.replaceFirstChar{it.uppercaseChar()}
        if(widthPx<=0)return full
        val alternatives=when(key){
            "today"->listOf("Now")
            "rules"->listOf("Apps")
            "focus"->listOf("Timer","Time")
            "insights"->listOf("Stats")
            else->emptyList()
        }
        // Use the heavier selected-tab face as well, so a selection cannot push
        // a formerly fitting word onto two lines. Do not reduce scaled text.
        val paint=android.text.TextPaint(label.paint)
        val selected=if(Build.VERSION.SDK_INT>=28)
            android.graphics.Typeface.create(android.graphics.Typeface.create("sans-serif",0),730,false)
            else android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.BOLD)
        fun fits(candidate:String):Boolean{
            paint.typeface=label.typeface
            val ordinary=paint.measureText(candidate)
            paint.typeface=selected
            return maxOf(ordinary,paint.measureText(candidate))<=widthPx-1
        }
        return (listOf(full)+alternatives).firstOrNull(::fits)?:alternatives.lastOrNull()?:full
    }
    private fun positionPill(animate:Boolean){
        val target=navItems[tab]?.root
        if(target==null||navigation.width==0||target.width==0){
            ui.motion.cancel(navPill);navPill.visibility=View.INVISIBLE;return
        }
        val dest=target.left+(target.width-ui.dp(52))/2f
        val wasVisible=navPill.visibility==View.VISIBLE
        navPill.visibility=View.VISIBLE
        if(animate&&wasVisible)ui.motion.animate(navPill,MotionKind.NAVIGATION,translationX=dest)
        else {ui.motion.cancel(navPill);navPill.translationX=dest}
    }
    private fun updateNavigation(animate:Boolean){
        if(navigationPage==tab)return
        navigationPage=tab
        val settings=tab=="settings";settingsShortcut.isSelected=settings
        settingsShortcut.contentDescription=if(settings)"Settings, selected" else "Open settings"
        ui.ripple(settingsShortcut,if(settings)ui.soft else Color.TRANSPARENT,22)
        for((key,item)in navItems){
            val chosen=key==tab
            item.root.isSelected=chosen;syncNavName(key,item)
            item.icon.tint=if(chosen)if(ui.style=="orbit")ui.accent else ui.skinActionInk else ui.muted
            item.label.setTextColor(if(chosen)ui.accent else ui.muted)
            item.label.typeface=if(Build.VERSION.SDK_INT>=28)android.graphics.Typeface.create(android.graphics.Typeface.create("sans-serif",0),if(chosen)730 else 500,false)
                else android.graphics.Typeface.create("sans-serif-medium",if(chosen)android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
        positionPill(animate)
    }
    fun refresh(){
        if(isFinishing||isDestroyed)return
        rememberScroll();ensureShell()
        val entering=tabChanged
        syncUpdateChoice?.invoke();syncUpdateChoice=null
        tabChanged=false;livePageRefresh=null;onLaunchDraftReturn=null;rulesNeedRebind=null;liveBoundary=null;onPlannerCalendarEvent=null
        // Detach previous page before reading new prefs (e.g. final volume on hide).
        // Nav focus and shell identity are unaffected by this data rebind.
        surface.removeAllViews()
        val v=when(tab){
            "focus"->FocusPages.focus(this)
            "plan"->FocusPages.planner(this)
            "insights"->FocusPages.insights(this)
            "rules"->rulesPage()
            "settings"->settingsPage()
            else->if(ui.style=="orbit")todayPage()else themedTodayPage()
        }
        displayed=v
        if(Build.VERSION.SDK_INT>=28)v.accessibilityPaneTitle=tab.replaceFirstChar{it.uppercaseChar()}
        surface.addView(v,FrameLayout.LayoutParams(-1,-1))
        if(v is ScrollView){val y=tabScroll[tab]?:0;if(y>0)v.post{if(displayed===v)v.scrollTo(0,y)}}
        if(entering)ui.motion.enter(v)
        updateNavigation(entering);updateBack()
        liveBoundary=livePageRefresh?.invoke()
        scheduleLiveBoundary()
    }
    private fun title(c:LinearLayout,index:String,title:String,summary:String=""){
        val heading=ui.heading(title)
        val badge=if(index.isNotEmpty())ui.text(index,12,ui.accent,650).apply{
            ui.pad(this,9,4);background=ui.box(ui.soft,12)
        }else null
        val cfg=resources.configuration
        val available=ui.dp(cfg.screenWidthDp)-c.paddingLeft-c.paddingRight
        // At large text on a small screen, a mono display face can make even
        // a full-width single-word heading too wide. Keep its requested SP
        // and weight: use a naturally narrower face only for that one heading.
        if(cfg.fontScale>1.35f&&title.none{it.isWhitespace()}&&heading.paint.measureText(title)>available){
            val narrow=if(Build.VERSION.SDK_INT>=28)
                android.graphics.Typeface.create(android.graphics.Typeface.create("sans-serif-condensed",0),780,false)
                else android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD)
            val measure=android.text.TextPaint(heading.paint).apply{typeface=narrow}
            if(measure.measureText(title)<heading.paint.measureText(title))heading.typeface=narrow
        }
        val sideBySide=badge==null||heading.paint.measureText(title)+
            badge.paint.measureText(index)+badge.paddingLeft+badge.paddingRight+ui.dp(4)<=available
        if(badge!=null&&cfg.fontScale>1.35f&&!sideBySide){
            c.addView(badge,LinearLayout.LayoutParams(-2,-2));ui.gap(c,3)
            c.addView(heading,LinearLayout.LayoutParams(-1,-2))
        }else{
            val row=ui.horizontal()
            row.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
            badge?.let{row.addView(it)}
            c.addView(row)
        }
        if(summary.isNotBlank()){ui.gap(c,3);c.addView(ui.text(summary,15,ui.muted))};ui.gap(c,11)
    }
    private fun humanDays(mask:Int):String=when(mask){127->"Every day";31->"Mon–Fri";96->"Sat–Sun";else->listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun").filterIndexed{i,_->mask and (1 shl i)!=0}.joinToString(", ")}
    private fun label(r:Rule)=r.label.ifBlank{r.packageName}
    private fun pauseUntil(now:Long=System.currentTimeMillis())=GuardPause.until(this,store.prefs,now)
    private fun enabled()=store.prefs.getBoolean("protection_enabled",false)
    private fun consented()=store.prefs.getBoolean("consented",false)
    /** Read one authoritative snapshot; unavailable inputs remain unknown, never protected. */
    internal fun protectionSnapshot():ProtectionSnapshot {
        val revision=store.prefs.getLong(FocusStore.RULES_REVISION,0L)
        val rules=runCatching{store.rules()}.getOrNull()
        return protectionSnapshot(rules,revision)
    }
    private fun protectionSnapshot(knownRules:List<Rule>?,rulesReadRevision:Long):ProtectionSnapshot{
        val focus=runCatching{SessionStore.snapshot(this)}
        return ProtectionStatus.read(this,knownRules,focus.getOrNull(),focusKnown=focus.isSuccess,rulesReadRevision=rulesReadRevision)
    }
    private fun health():Pair<String,String> = protectionSnapshot().let{it.headline to it.detail}
    private data class TrustRow(val heading:TextView,val detail:TextView)
    private fun trustRow(parent:LinearLayout,title:String,detail:String,click:(()->Unit)?=null):TrustRow{
        // Reusable calm utility row; no textured hero effects for every status item.
        val row=ui.column().apply{ui.ripple(this,ui.surface,ui.skinRound,ui.line);ui.pad(this,12,11);minimumHeight=ui.dp(58)}
        val head=ui.text(title,16,ui.ink,700)
        val desc=ui.text(detail,14,ui.muted)
        if(click!=null){
            val top=ui.horizontal();top.addView(head,LinearLayout.LayoutParams(0,-2,1f))
            top.addView(ui.text("›",22,ui.accent,600).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO})
            row.addView(top);row.isFocusable=true;ui.tactile(row);row.setOnClickListener{click()}
        }else row.addView(head)
        ui.gap(row,4);row.addView(desc)
        parent.addView(row);ui.gap(parent,6)
        return TrustRow(head,desc)
    }
    private fun applyText(view:TextView,value:String){if(view.text.toString()!=value)view.text=value}
    private fun applyStatus(row:TrustRow,snapshot:ProtectionSnapshot){
        applyText(row.heading,"Protection · "+snapshot.headline)
        applyText(row.detail,snapshot.detail)
    }
    private fun timestamp(ms:Long)=java.text.DateFormat.getDateTimeInstance(
        java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT).format(java.util.Date(ms))

    private data class DiagnosticBuild(val label:String?, val description:String)

    // Read only this installation's public identity, once per explicitly opened dialog.
    // Without a resolvable label Android can return a class or package identifier.
    @Suppress("DEPRECATION")
    private fun diagnosticBuild():DiagnosticBuild {
        val own=packageName
        val label=try {
            val ai=applicationInfo
            if(ai.nonLocalizedLabel==null && ai.labelRes==0) null
            else ai.loadLabel(packageManager)?.toString()?.trim()?.takeIf{it.isNotEmpty() && it!=own && it!=ai.name}
        } catch (_:Exception){null}
        val info=try { packageManager.getPackageInfo(own,0) } catch (_:Exception){null}
        val name=info?.versionName?.trim()?.takeIf{it.isNotEmpty()}
        val code=info?.let{if(Build.VERSION.SDK_INT>=28)it.longVersionCode else it.versionCode.toLong()}?.takeIf{it>0}
        return DiagnosticBuild(label,"Installed build: ${label ?: "App label unavailable"} · ${name ?: "Version unavailable"} (code ${code?.toString() ?: "unavailable"})")
    }

    /** An on-demand snapshot, no content logs, permission mutation, system overlay, or polling. */
    fun showProtectionDiagnostics(){
        val build=diagnosticBuild()
        val box=ui.column();ui.pad(box,19,8,19,14)
        val scroll=ui.scroll(box)
        val dialog=AlertDialog.Builder(this).setTitle("Protection diagnostics").setView(scroll)
            .setNegativeButton("Close",null).setPositiveButton("Refresh",null).create()
        var bindProbe:()->Unit={}
        var bindAdmin:()->Unit={}
        var bindProtection:()->Unit={}
        var bindQuiet:()->Unit={}
        val onModes:()->Unit={if(dialog.isShowing)bindQuiet()}
        val onReturn:()->Unit={if(dialog.isShowing){bindProtection();bindAdmin();bindProbe();bindQuiet()}}
        fun draw(){
            box.removeAllViews()
            val status=trustRow(box,"","")
            val checked=ui.text("",14,ui.muted);box.addView(checked)
            ui.section(box,"Android access")
            val access=trustRow(box,"",""){
                dialog.dismiss()
                if(!consented())disclosure()
                else if(!Platform.openAccessibilitySettings(this))accessSettingsHelp()
            }
            val service=trustRow(box,"","")
            trustRow(box,"Android App info","On vivo/Funtouch OS, per-app background options may vary. Permission on is not proof the service is connected. Review Android's own settings if protection keeps disconnecting."){
                dialog.dismiss()
                if(!runCatching{
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.fromParts("package",packageName,null)));true
                }.getOrDefault(false))notice("App info unavailable","Open Android Settings → Apps → ${build.label ?: "this app"} → App info. Options vary by phone. Keep Android recovery controls available.")
            }
            val usage=trustRow(box,"","Optional for daily limits. Android's usage totals are estimates."){dialog.dismiss();usageDisclosure()}
            val quiet=trustRow(box,"Quiet notifications",""){dialog.dismiss();NotificationFocus.showControls(this) { refresh() }}
            bindQuiet={applyText(quiet.detail,NotificationFocus.settingsSummary(this))}
            bindQuiet()
            val adminRow=trustRow(box,"","Voluntary Device Admin adds uninstall friction only. Android can deactivate it at any time."){
                dialog.dismiss();navigate("settings")
            }
            // Android may revoke admin while this dialog is open in the background.
            bindAdmin={applyText(adminRow.heading,"Uninstall reminder · "+when(Platform.adminState(this)){
                AdminState.ACTIVE->"On";AdminState.INACTIVE->"Off";AdminState.UNAVAILABLE->"Unverified"
            })}
            bindAdmin()
            ui.section(box,"Rule evidence")
            val counts=ui.text("",14,ui.ink,650);box.addView(counts)
            ui.gap(box,5)
            val intervention=ui.text("",14,ui.muted);box.addView(intervention)
            val latest=ui.text("",14,ui.muted);box.addView(latest)
            val next=ui.text("",14,ui.muted);box.addView(next)
            val ruleBox=ui.column();box.addView(ruleBox)
            var ruleIds=emptyList<Long>()
            var statusRows=emptyList<TrustRow>()
            val overflow=ui.text("",13,ui.muted);box.addView(overflow)
            // Re-read one coherent snapshot only on open, explicit Refresh, or returning here.
            // Keep existing controls and accessibility targets when Android changes a grant.
            bindProtection={
                val revision=store.prefs.getLong(FocusStore.RULES_REVISION,0L)
                val rs=runCatching{store.rules()}.getOrNull()
                val s=protectionSnapshot(rs,revision)
                applyStatus(status,s)
                applyText(checked,"Checked locally: "+timestamp(System.currentTimeMillis())+". A saved or scheduled rule does not prove a distraction is currently blocked.")
                val accessLabel=when(s.permission){
                    ProtectionPermission.GRANTED->"On in Android"
                    ProtectionPermission.DENIED->"Off in Android"
                    else->"Unverified"
                }
                applyText(access.heading,"Accessibility · $accessLabel")
                applyText(access.detail,when(s.permission){
                    ProtectionPermission.GRANTED->"Allows recognition of the selected app and supported visible controls. Service connection is separate."
                    ProtectionPermission.DENIED->"App boundaries cannot run without this permission. Your timer still works."
                    else->"Android access could not be verified. Do not rely on app boundaries."
                })
                applyText(service.heading,"Service · "+when(s.connection){
                    ProtectionLink.LOADING->"Loading rules"
                    ProtectionLink.LOADED->"Connected"
                    ProtectionLink.FAILED->"Could not load rules"
                    ProtectionLink.DISCONNECTED->"Disconnected"
                    else->"Not seen"
                })
                applyText(service.detail,"Android's service listing: "+when(s.boundListed){true->"Listed";false->"Not listed";null->"Unverified"}+". Authorization, service connection and proven blocking are separate. Review Android settings if connection is missing.")
                applyText(usage.heading,"Usage Access · "+when(s.usageAccess){true->"Available";false->"Unavailable";null->"Not verified by current rules"})
                applyText(counts,if(s.rulesKnown)"${s.enabledCount} enabled · ${s.dueCount} due by schedule · ${s.readyCount} ready · ${s.experimentalCount} experimental" else "Saved rule count is unverified")
                applyText(intervention,if(s.interventionCount>0)"A current in-app interruption is verified." else "No current interruption is verified. Rules may act only when reliable window evidence is available.")
                applyText(latest,s.verifiedAtMillis?.let{"Last confirmed intervention: "+timestamp(it)} ?: "Latest live intervention: not verified")
                next.visibility=if(s.nextBoundaryMillis!=null)View.VISIBLE else View.GONE
                s.nextBoundaryMillis?.let{applyText(next,"Next schedule or timer check: "+timestamp(it))}
                val visible=s.rules.take(12)
                val ids=visible.map{it.ruleId}
                if(ids!=ruleIds){
                    ruleBox.removeAllViews()
                    statusRows=ids.map{trustRow(ruleBox,"","")}
                    ruleIds=ids
                }
                visible.forEachIndexed{i,item->
                    val name=rs?.firstOrNull{it.id==item.ruleId}?.let(::label)?:"Saved rule"
                    applyText(statusRows[i].heading,"$name · ${item.headline}")
                    applyText(statusRows[i].detail,item.detail)
                }
                val count=s.rules.size
                overflow.visibility=if(count>12)View.VISIBLE else View.GONE
                if(count>12)applyText(overflow,"Showing 12 of $count rule statuses. Open Rules for the rest.")
            }
            bindProtection()
            ui.section(box,"Optional blocking test")
            box.addView(ui.text(build.description,14,ui.muted))
            val row=trustRow(box,"","")
            val instructions="Start a fresh test for each screen. Open one configured app from Home, visit the screen you want to test, wait two seconds, then return here. The last result may refer to an earlier screen. This test records no app names, content, timestamps or history. This is not live blocking status."
            val help=ui.text(instructions,14,ui.muted);box.addView(help)
            ui.gap(box,6)
            var displayedActive=false
            val control=ui.action("Start local test",false){
                val active=GuardDiagnosticProbe.latest!=null
                // A service interruption may clear the test before a queued Stop tap.
                // Reconcile stale intent; never interpret a stale Stop as consent to start.
                if(active==displayedActive){
                    if(active) GuardDiagnosticProbe.clear() else GuardDiagnosticProbe.begin()
                }
                bindProbe()
            }
            box.addView(control)
            bindProbe={
                val sample=GuardDiagnosticProbe.latest
                displayedActive=sample!=null
                applyText(row.heading,if(displayedActive)"Last test result" else "Entry test off")
                applyText(row.detail,sample?.message ?: "This optional test only remembers one reason from a configured-app entry or an attached interruption, until you stop it or protection changes.")
                applyText(control,if(displayedActive)"Stop and clear test" else "Start local test")
                applyText(help,if(sample==GuardProbeReason.WAITING) "No configured-app entry has been observed in this test yet. Check that the service is connected and your chosen app has an enabled rule. "+instructions else instructions)
            }
            bindProbe()
            ui.gap(box,7)
            ui.section(box,"Recovery")
            box.addView(ui.text("Home, Android Settings and immediate pause remain available. Experimental filters allow use when a layout is uncertain. Device-specific background behavior can affect connection; do not turn off Android safety protections.",14,ui.muted))
            ui.gap(box,7)
            box.addView(ui.action("Open app protection settings",false){dialog.dismiss();navigate("settings")})
            ui.gap(box,6)
            box.addView(ui.action("Keep studying without changing permissions",false){dialog.dismiss();navigate("focus")})
        }
        dialog.show();draw()
        onDiagnosticReturn=onReturn;onDiagnosticModesChange=onModes
        dialog.setOnDismissListener{
            if(onDiagnosticReturn===onReturn)onDiagnosticReturn=null
            if(onDiagnosticModesChange===onModes)onDiagnosticModesChange=null
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{draw()}
    }
    private fun accessSettingsHelp(){
        notice("Android Accessibility","Open Android Settings → Accessibility and review Student Focus if you choose. Android may restrict sensitive settings. You do not need this permission to use the timer.")
    }
    /** One optional, foreground-only disclosure from Rules, Insights, Settings or Diagnostics.
     * Opening the Android panel is not a grant and must not edit any local rule. */
    internal fun usageDisclosure(): AlertDialog? = confirmForegroundChoice(
        "Allow daily usage estimates?",
        "Student Focus uses Android's app usage history to calculate optional daily limits and show local usage totals. Android's estimates may differ from actual screen time. Usage access is not needed for the timer. You can decline or revoke it in Android.",
        "Not now","Open Android settings"
    ){
        if(!Platform.openUsageSettings(this))notice("Android usage access","Open Android Settings → Special app access → Usage access. The timer and other available rules still work.")
    }
    private fun segment(text:String,selected:Boolean,night:Boolean=false,onClick:()->Unit):Button {
        val b=ui.action(text,false,onClick);b.minHeight=ui.dp(48);b.minimumHeight=ui.dp(48);b.setTextSize(14f);ui.pad(b,6,5)
        b.isSelected=selected;b.contentDescription=if(selected)"$text, selected" else text
        if(ui.style=="orbit"&&night){
            ui.ripple(b,if(selected)ui.lavender else ui.c("#413968"),14);b.setTextColor(if(selected)ui.deep else Color.WHITE)
        }else{
            ui.ripple(b,if(selected)ui.skinAction else ui.surface,if(ui.style=="paper"||ui.style=="koi")24 else ui.skinRound,if(selected)null else ui.line)
            b.setTextColor(if(selected)ui.skinActionInk else ui.muted)
        }
        return b
    }
    fun badges(week:Map<LocalDate,Long>,allRules:List<Rule>?){
        val minutesDone=week.values.sum()>=60_000;val days=week.values.count{it>=60_000};val enabled=allRules?.count{it.enabled}
        val body=ui.column();ui.pad(body,18,5,18,14)
        fun badge(icon:String,name:String,info:String,earned:Boolean){
            val r=ui.horizontal();ui.pad(r,1,8);r.addView(ui.symbol(icon,ui.deep,if(earned)ui.lime else ui.lavender,42),LinearLayout.LayoutParams(ui.dp(42),ui.dp(42)))
            val t=ui.column();ui.pad(t,12,0,0,0);t.addView(ui.text(name,17,ui.ink,700));ui.gap(t,2);t.addView(ui.text(if(earned)"Earned · $info" else info,14,ui.muted));r.addView(t,LinearLayout.LayoutParams(0,-2,1f));body.addView(r)
        }
        badge("spark","Ignition","File one minute of study this week.",minutesDone)
        badge("orbit","Constellation","Log a minute on three of the last seven days (${days.coerceAtMost(3)}/3).",days>=3)
        badge("shield","Boundary keeper",if(enabled==null)"Saved rule status unavailable." else "Enable an app rule ($enabled enabled).",enabled!=null&&enabled>0)
        AlertDialog.Builder(this).setTitle("Weekly badges").setView(ui.scroll(body)).setPositiveButton("Got it",null).show()
    }
    private fun todayPage():View=studyTodayPage()
    private fun themedTodayPage():View=studyTodayPage()

    /**
     * Today is a launch surface, not a report. Plan owns exams and suggestions,
     * Insights owns study records, and Focus owns alternate timers. Reading the
     * journal or planner here would leave the cost of the old dashboard behind.
     */
    private fun studyTodayPage():View {
        val c=ui.body()
        val prefs=store.prefs
        var draft=StudyLaunchPlan.draft(prefs.all)
        var live:FocusSnapshot?=null
        var liveKnown=false
        var cachedRulesRevision=Long.MIN_VALUE
        var rules:List<Rule>?=null
        val cfg=resources.configuration
        val compact=cfg.screenWidthDp<355 || cfg.fontScale>1.25f

        // One readout. The illustration is optional: it never takes width from
        // text on small screens or starts a perpetual animation.
        val hero=ui.column().apply{ui.material(this,ui.skinHero,ui.skinRound);ui.pad(this,16,if(compact)10 else 16)}
        val heroRow=ui.horizontal()
        val words=ui.column()
        val state=ui.tag("",ui.skinHeroAccent)
        val time=ui.text("",if(compact)36 else 48,ui.skinHeroInk,750).apply{
            typeface=ui.displayFace();letterSpacing=-.04f
            if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
        }
        val context=ui.text("",14,ui.skinHeroMuted,500).apply{
            maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END
        }
        words.addView(state);ui.gap(words,3);words.addView(time);words.addView(context)
        heroRow.addView(words,LinearLayout.LayoutParams(0,-2,1f))
        val accentView:View?=if(compact)null else if(ui.style=="orbit")OrbitSeed(this,ui.motion) else ui.art(86)
        accentView?.let{
            it.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            heroRow.addView(it,LinearLayout.LayoutParams(ui.dp(100),ui.dp(86)).apply{marginStart=ui.dp(6)})
        }
        hero.addView(heroRow)
        val progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{
            max=1000;progressTintList=android.content.res.ColorStateList.valueOf(ui.skinHeroAccent)
            progressBackgroundTintList=android.content.res.ColorStateList.valueOf(ui.skinHeroMuted)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;visibility=View.GONE
        }
        hero.addView(progress,LinearLayout.LayoutParams(-1,ui.dp(5)))
        c.addView(hero);ui.gap(c,8)

        lateinit var renderDraft:()->Unit
        val subject=ui.action("",false){
            FocusPages.chooseSubject(this,draft.subject){name->
                draft=draft.withSubject(name)
                FocusPages.saveLaunchDraft(this,draft)
                renderDraft()
            }
        }.apply{
            maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
        }
        c.addView(subject);ui.gap(c,6)
        val primary=ui.action("Start session"){
            if(!liveKnown){toast("Check the timer before starting.");return@action}
            val active=live
            if(active!=null){
                if(active.paused){
                    val ok=runCatching{SessionStore.resumeIfCurrent(this,active.id,active.sequence)}.getOrDefault(false)
                    if(!ok){toast("The session changed. Review the current timer.");navigate("focus");return@action}
                }
                navigate("focus")
            }else if(FocusPages.startConfigured(this,draft))navigate("focus")
        }
        c.addView(primary);ui.gap(c,3)
        // Secondary links retain a native button role and 49dp target but don't
        // compete visually with the single filled primary action.
        val edit=ui.action("Edit timer",false){navigate("focus")}.apply{
            ui.ripple(this,Color.TRANSPARENT,ui.skinRound)
        }
        val protection=ui.action("Protection",false){showProtectionDiagnostics()}.apply{
            ui.ripple(this,Color.TRANSPARENT,ui.skinRound);setTextColor(ui.muted);setTextSize(14f)
        }
        c.addView(edit);c.addView(protection)

        fun updateDraftViews(){
            subject.text="Subject · "+draft.subject
            subject.contentDescription="Change subject. "+draft.subject
            if(liveKnown&&live==null){
                state.text=draft.mode.uppercase(Locale.ROOT)
                time.text=if(draft.mode=="Stopwatch")"00:00" else "${draft.work} min"
                context.text=if(draft.mode=="Pomodoro")"${draft.rounds} rounds · ${draft.rest} min rest" else ""
                context.visibility=if(context.text.isEmpty())View.GONE else View.VISIBLE
                primary.text="Start session"
                primary.contentDescription="Start ${draft.configurationLabel()} for ${draft.subject}"
                if(accentView is OrbitSeed)accentView.pose=when(draft.work){15->0;45->2;else->1}
            }
        }
        renderDraft={updateDraftViews()}
        onLaunchDraftReturn={draft=StudyLaunchPlan.draft(prefs.all)}
        fun update():Long?{
            val now=ZonedDateTime.now();val wall=now.toInstant().toEpochMilli()
            val read=runCatching{SessionStore.snapshot(this)}
            live=read.getOrNull();liveKnown=read.isSuccess
            primary.isEnabled=liveKnown
            val revision=prefs.getLong(FocusStore.RULES_REVISION,0L)
            if(rules==null||revision!=cachedRulesRevision){
                rules=runCatching{store.rules()}.getOrNull()
                cachedRulesRevision=revision
            }
            // Optional protection must not prevent starting a valid study timer.
            val currentStatus=runCatching{
                ProtectionStatus.read(this,rules,live,now,focusKnown=liveKnown,rulesReadRevision=cachedRulesRevision)
            }.getOrNull()
            protection.text="Protection · "+(currentStatus?.headline?:"Unverified")
            protection.contentDescription=protection.text.toString()+". Open diagnostics."
            var next=now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
            currentStatus?.nextBoundaryMillis?.takeIf{it>wall}?.let{next=minOf(next,it)}
            val active=live
            subject.visibility=if(liveKnown&&active==null)View.VISIBLE else View.GONE
            edit.visibility=if(active==null)View.VISIBLE else View.GONE
            progress.visibility=if(active==null||active.mode=="Stopwatch")View.GONE else View.VISIBLE
            if(!liveKnown){
                state.text="TIMER";time.text="Unavailable";context.visibility=View.GONE
                primary.text="Timer unavailable";primary.contentDescription=null
                edit.text="Check timer"
            }else if(active==null){
                edit.text="Edit timer";updateDraftViews()
            }else{
                val up=active.mode=="Stopwatch"
                val ms=if(up)active.elapsed else active.phase.remaining
                val minutes=if(up)ms/60_000 else (ms+59_999)/60_000
                state.text=when{active.paused->"PAUSED";active.phase.rest->"BREAK";else->"IN FOCUS"}
                time.text="$minutes min"
                context.visibility=View.VISIBLE
                context.text=active.subject+" · "+if(up)"elapsed" else "remaining"
                primary.text=if(active.paused)"Resume session" else "Open session"
                primary.contentDescription=primary.text.toString()+". "+active.subject
                progress.progress=((1f-active.phase.remaining.toFloat()/active.phase.length.coerceAtLeast(1)).coerceIn(0f,1f)*1000f).toInt()
                if(accentView is OrbitSeed){accentView.pose=if(active.paused)0 else if(active.phase.rest)2 else 1;accentView.progress=progress.progress/1000f}
                if(!active.paused){
                    if(resumed&&hasWindowFocus())runCatching{SessionStore.checkpointDashboard(this)}
                    val minute=if(up)60_000-active.elapsed%60_000 else (active.phase.remaining%60_000).let{if(it==0L)60_000 else it}
                    next=minOf(next,wall+minOf(active.phase.remaining,minute).coerceAtLeast(1L))
                }
            }
            todayBoundary=next
            return next
        }
        // refresh() invokes the live binder immediately after adding this page.
        bindLivePageRefresh(::update)
        return ui.scroll(c)
    }

    private fun ruleSummary(r:Rule,stamp:(Int)->String):String{
        if(r.mode !in setOf("BLOCK","LIMIT","DELAY")&&ContentRules.choices(r.packageName).none{it.first==r.mode})
            return "Unavailable in this build · tap to manage"
        val type=when(r.mode){"BLOCK"->"Block";"LIMIT"->"Daily limit · ${r.minutes} min";"DELAY"->"Opening delay · ${r.delaySeconds} sec";"SHORTS"->"YouTube Shorts · experimental";else->ContentRules.choices(r.packageName).firstOrNull{it.first==r.mode}?.second?.plus(" · experimental")?:r.mode}
        val window=if(r.startMinute==r.endMinute)"all day" else "${stamp(r.startMinute)}–${stamp(r.endMinute)}"+(if(r.endMinute<r.startMinute)" (+1 day)" else "")
        return type+"\n"+humanDays(r.daysMask)+" · "+window+(if(r.duringFocus)" · Focus sessions only" else "")
    }
    private fun rulesPage():View{
        val c=ui.body()
        val revision=store.prefs.getLong(FocusStore.RULES_REVISION,0L)
        val localConsent=consented()
        rulesNeedRebind={store.prefs.getLong(FocusStore.RULES_REVISION,0L)!=revision||consented()!=localConsent}
        val loaded=runCatching{store.rules()}.getOrNull();val rules=loaded.orEmpty()
        val snapshot=protectionSnapshot(loaded,revision)
        title(c,"Boundaries","Rules.","Protect the apps and hours you choose.")
        val status=trustRow(c,"",""){showProtectionDiagnostics()}
        applyStatus(status,snapshot)
        val cover=ui.column();ui.material(cover,ui.surface,ui.skinRound,ui.line);ui.pad(cover,13,12)
        cover.addView(ui.text("Create a boundary",19,ui.ink,750));ui.gap(cover,4)
        val counts=ui.text(if(snapshot.rulesKnown)"${snapshot.enabledCount} enabled · ${snapshot.dueCount} scheduled now" else "Rule list unverified",14,ui.muted)
        cover.addView(counts);ui.gap(cover,8)
        cover.addView(ui.action("Add an app rule"){appPicker()})
        ui.gap(cover,5)
        cover.addView(ui.action("Choose a schedule preset",false){chooseBoundaryTemplate()})
        c.addView(cover);ui.gap(c,7)
        if(!localConsent)c.addView(ui.action("Set up protection (optional)",false){disclosure()})
        val stamp=wallMinuteFormatter(this)
        val visibleRows=mutableListOf<Pair<Rule,TrustRow>>()
        fun rowText(r:Rule,s:ProtectionSnapshot):String {
            val rs=s.rule(r.id)
            return ruleSummary(r,stamp)+"\n"+(rs?.let{it.headline+" · "+it.detail}?:"Rule state unverified")
        }
        if(loaded==null){
            ui.section(c,"Your rules")
            c.addView(ui.text("Saved rules could not be read. Try opening Rules again. Your timer remains available.",14,ui.muted))
        }else if(rules.isEmpty()){
            ui.section(c,"Try a starting point")
            val examples=listOf(Triple("Pause before opening","A few seconds to rethink the tap.","DELAY"),Triple("Set a daily budget","Choose how many minutes an app gets.","LIMIT"))
            examples.forEach{(name,hint,mode)->ui.lineItem(c,name,hint,{appPicker(mode)},"+") }
            c.addView(ui.text("No rule is enabled until you save one. App blocking also requires Android Accessibility.",14,ui.muted))
        }else{
            ui.section(c,"Your rules")
            val filters=ui.horizontal();listOf("All","On","Off").forEachIndexed{i,key->filters.addView(segment(key,key==ruleFilter){ruleFilter=key;rulePage=0;refreshTop()},LinearLayout.LayoutParams(0,-2,1f).apply{if(i>0)marginStart=ui.dp(6)})};c.addView(filters);ui.gap(c,7)
            val visible=rules.filter{ruleFilter=="All"||(it.enabled==(ruleFilter=="On"))}
            if(visible.isEmpty())c.addView(ui.text("No "+ruleFilter.lowercase()+" rules.",14,ui.muted))
            rulePage=rulePage.coerceIn(0,(visible.size-1).coerceAtLeast(0)/15)
            val start=rulePage*15
            if(visible.size>15){
                val row=ui.horizontal()
                fun pageButton(label:String,delta:Int,enabled:Boolean){
                    val button=ui.action(label,false){rulePage+=delta;refreshTop()}
                    button.isEnabled=enabled;button.alpha=if(enabled)1f else .5f
                    row.addView(button,LinearLayout.LayoutParams(0,-2,1f))
                }
                pageButton("Previous",-1,rulePage>0)
                row.addView(ui.text("  ${rulePage+1} / ${(visible.size+14)/15}  ",14,ui.ink,600))
                pageButton("Next",1,start+15<visible.size)
                c.addView(row);ui.gap(c,8)
            }
            visible.subList(start,minOf(start+15,visible.size)).forEach{r->
                visibleRows.add(r to trustRow(c,label(r)+(if(!r.enabled)" · Off" else ""),rowText(r,snapshot)){
                    ruleEditor(r.packageName,label(r),r)
                })
            }
        }
        ui.lineItem(c,"What can I limit?","Apps, schedules and experimental content filters.",{
            notice("Rule coverage","Block a whole app, add an opening delay, or set a daily Android usage budget. Rules can follow weekdays, a time window or active focus sessions. Some system apps are always excluded.\n\nExperimental controls depend on app version and visible controls. Choose a supported app to see its filters. Site and creator rules ask for additional consent. Editing, ambiguous windows and unknown layouts stay available.")
        })
        bindLivePageRefresh {
            val fresh=protectionSnapshot()
            applyStatus(status,fresh)
            applyText(counts,if(fresh.rulesKnown)"${fresh.enabledCount} enabled · ${fresh.dueCount} scheduled now" else "Rule list unverified")
            visibleRows.forEach{(r,row)->applyText(row.detail,rowText(r,fresh))}
            fresh.nextBoundaryMillis
        }
        return ui.scroll(c)
    }
    private fun chooseBoundaryTemplate(){
        val stamp=wallMinuteFormatter(this)
        val choices=BoundaryPresets.templates
        AlertDialog.Builder(this).setTitle("Choose an editable starting point")
            .setItems(choices.map{it.title+" · "+it.draft.summary(humanDays(it.draft.days),stamp)}.toTypedArray()){_,i->
                appPicker("BLOCK",choices[i])
            }.setNegativeButton("Cancel",null).show()
    }
    private data class AppChoice(val pkg:String,val label:String,val uid:Int)
    private fun appPicker(initialMode:String="BLOCK",preset:BoundaryPresets.Template?=null){
        val box=ui.column();ui.pad(box,19,4,19,0)
        val search=EditText(this).apply{isSingleLine=true;hint="Search app or package";contentDescription="Search selectable apps";setTextSize(16f);minHeight=ui.dp(48)}
        box.addView(search)
        val status=ui.text("Loading installed apps…",14,ui.muted);ui.pad(status,0,8,0,8);box.addView(status)
        // A fixed 280dp child can extend below the dialog's clipped custom panel.
        // If ListView thinks those hidden rows are on screen, it cannot scroll them into reach.
        val list=object:ListView(this){
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
                val preferred=ui.dp(280)
                val available=if(View.MeasureSpec.getMode(heightMeasureSpec)==View.MeasureSpec.UNSPECIFIED)preferred
                    else minOf(preferred,View.MeasureSpec.getSize(heightMeasureSpec))
                super.onMeasure(widthMeasureSpec,View.MeasureSpec.makeMeasureSpec(available,View.MeasureSpec.EXACTLY))
            }
        };list.isTextFilterEnabled=false
        box.addView(list,LinearLayout.LayoutParams(-1,-2))
        val d=AlertDialog.Builder(this).setTitle("Choose an app").setView(box).setNegativeButton("Cancel",null).create()
        var options:List<AppChoice> = emptyList();var shown:List<AppChoice> = emptyList()
        val adapter=object:BaseAdapter(){
            override fun getCount()=shown.size
            override fun getItem(p:Int)=shown[p]
            override fun getItemId(p:Int)=p.toLong()
            override fun getView(p:Int,convert:View?,parent:ViewGroup?):View{
                val a=getItem(p)
                val row=convert as? LinearLayout?:ui.column().apply{
                    minimumHeight=ui.dp(58);gravity=Gravity.CENTER_VERTICAL;ui.pad(this,2,7)
                    addView(ui.text("",16,ui.ink,600));ui.gap(this,3);addView(ui.text("",12,ui.muted))
                }
                row.tag=a
                (row.getChildAt(0) as TextView).text=a.label
                (row.getChildAt(2) as TextView).text=a.pkg
                return row
            }
        };list.adapter=adapter
        var loaded=false
        fun filter(){
            val q=search.text.toString().trim();shown=options.filter{it.label.contains(q,true)||it.pkg.contains(q,true)}
            adapter.notifyDataSetChanged()
            if(loaded)status.text=if(shown.isEmpty())"No selectable apps match. System tools are excluded." else "${shown.size} selectable apps · system tools excluded"
        }
        search.addTextChangedListener(object:TextWatcher{override fun afterTextChanged(e:Editable?)=filter();override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){}})
        list.setOnItemClickListener{_,row,pos,_->
            if(!resumed || !d.isShowing || isFinishing || isDestroyed)return@setOnItemClickListener
            val picked=shown.getOrNull(pos)?:return@setOnItemClickListener
            if(row?.tag!=picked)return@setOnItemClickListener
            d.dismiss();openRuleEditor(picked.pkg,picked.label,null,initialMode,preset,picked)
        }
        box.isFocusableInTouchMode=true;box.requestFocus();d.show()
        workers.execute{
            val result=runCatching{
                val excluded=GuardEligibility.protectedRoles(this)?:error("Can't verify protected apps")
                val otherImes=runCatching{getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.map{it.packageName}.orEmpty()}.getOrDefault(emptyList())
                val exclude=excluded+otherImes;val pm=packageManager
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).asSequence().filter{it.activityInfo!=null}.mapNotNull{info->
                    val pkg=info.activityInfo.packageName
                    val ai=info.activityInfo.applicationInfo
                    if(!GuardEligibility.allowed(ai,packageName,exclude))null else AppChoice(pkg,runCatching{info.loadLabel(pm).toString()}.getOrDefault(pkg),ai.uid)
                }.distinctBy{it.pkg}.sortedWith(compareBy<AppChoice>{it.label.lowercase(Locale.getDefault())}.thenBy{it.pkg}).toList()
            }
            runOnUiThread{if(!isDestroyed&&!isFinishing&&d.isShowing){result.onSuccess{options=it;loaded=true;filter()}.onFailure{status.text="App list unavailable. Close and try again."}}}
        }
    }
    private fun savedRuleStillMatches(rule:Rule):Boolean =
        runCatching{store.rules().firstOrNull{it.id==rule.id}==rule}.getOrDefault(false)
    private fun confirmRuleDeletion(rule:Rule,onSuccess:()->Unit,onFailure:()->Unit,ownerReady:()->Boolean={true}):AlertDialog{
        val confirmation=AlertDialog.Builder(this).setTitle("Delete this rule?").setMessage("Other rules for ${label(rule)} will not change.")
            .setNegativeButton("Keep",null).setPositiveButton("Delete"){dialog,_->
                val current=dialog as? AlertDialog ?:return@setPositiveButton
                if(!ownerReady()||activeRuleConfirmation!==current||!current.isShowing||isFinishing||isDestroyed)return@setPositiveButton
                // The positive choice consumes this confirmation; a fresh
                // explicit confirmation can still retry a failed operation.
                activeRuleConfirmation=null
                runCatching{check(savedRuleStillMatches(rule));store.deleteRule(rule.id)}.onSuccess{onSuccess()}.onFailure{onFailure()}
            }.create()
        activeRuleConfirmation=confirmation
        confirmation.setOnDismissListener{if(activeRuleConfirmation===confirmation)activeRuleConfirmation=null}
        confirmation.show()
        return confirmation
    }
    private fun ruleEditor(pkg:String,name:String,r:Rule?,initialMode:String="BLOCK",preset:BoundaryPresets.Template?=null)=
        openRuleEditor(pkg,name,r,initialMode,preset,null)
    private fun openRuleEditor(pkg:String,name:String,r:Rule?,initialMode:String,preset:BoundaryPresets.Template?,picked:AppChoice?){
        val stamp=wallMinuteFormatter(this)
        val body=ui.column();ui.pad(body,20,7,20,18)
        val identity=ui.horizontal();identity.background=ui.box(ui.soft,14);ui.pad(identity,10,8);identity.addView(ui.symbol("shield",ui.deep,ui.lime,34),LinearLayout.LayoutParams(ui.dp(34),ui.dp(34)));val words=ui.column();ui.pad(words,9,0,0,0);words.addView(ui.text(name,18,ui.ink,700));ui.gap(words,2);words.addView(ui.text(pkg,12,ui.muted));identity.addView(words,LinearLayout.LayoutParams(0,-2,1f));body.addView(identity);ui.gap(body,10)
        body.addView(ui.tag("BEHAVIOR"))
        val modes=(listOf("BLOCK" to "Block this app","LIMIT" to "Daily time limit","DELAY" to "Delay each opening")+ContentRules.choices(pkg).map{it.first to (it.second+" · experimental")})
        if(r!=null && modes.none{it.first==r.mode}){
            AlertDialog.Builder(this).setTitle("Unavailable rule")
                .setMessage("This saved rule for ${label(r)} is not supported by this build. You can keep it or remove just this rule.")
                .setNegativeButton("Keep",null).setPositiveButton("Remove rule…"){_,_->
                    confirmRuleDeletion(r,{ruleChanged();toast("Rule removed")},{toast("Couldn't remove this rule.")})
                }.show()
            return
        }
        val spin=Spinner(this);spin.minimumHeight=ui.dp(48);spin.contentDescription="Rule behavior"
        spin.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,modes.map{it.second})
        spin.setSelection(modes.indexOfFirst{it.first==(r?.mode?:initialMode)}.coerceAtLeast(0));body.addView(spin)
        val detail=ui.text("",14,ui.muted);body.addView(detail)
        // Android can queue two eligible touch clicks in one dispatch batch. If the first
        // opens a modal, the covered editor must not commit the second click's stale draft.
        lateinit var d:AlertDialog
        var child:AlertDialog?=null
        fun ownsDraft() = resumed && activeRuleEditor===d && d.isShowing && !isFinishing && !isDestroyed
        fun editorReady() = ownsDraft() && child?.isShowing!=true
        fun ownsChild(dialog:AlertDialog) = ownsDraft() && child===dialog && dialog.isShowing
        val usageButton=ui.action("Optional · Usage Access",false){if(editorReady())child=usageDisclosure()}
        body.addView(usageButton)
        var updatePreview:()->Unit={}
        val number=EditText(this).apply{inputType=InputType.TYPE_CLASS_NUMBER;minHeight=ui.dp(48);isSingleLine=true}
        val numberLabel=ui.text("",14,ui.ink,600);body.addView(numberLabel);body.addView(number)
        // A silently clipped domain/handle can still be a valid *different* target.
        // Reject the whole overlong edit, not just its suffix. No clipboard inspection:
        // this filter sees only the replacement Android dispatches to the open field.
        var rejectedTargetEdit=false
        val targetLimitNotice="List is too long (512 characters maximum). Your previous text was kept. Edit it or paste a shorter list."
        val targets=EditText(this).apply{
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            var rejectionNoticePosted=false
            filters=arrayOf(android.text.InputFilter { source,start,end,dest,from,to ->
                val inserted=end-start
                val removed=to-from
                if(dest.length.toLong()-removed+inserted>512L){
                    rejectedTargetEdit=true
                    // TextView clears an error during replacement, even for an unchanged
                    // selection. Present it after the change; coalesce queued feedback.
                    if(!rejectionNoticePosted){
                        rejectionNoticePosted=true
                        post {
                            rejectionNoticePosted=false
                            if(rejectedTargetEdit && isAttachedToWindow) error=targetLimitNotice
                        }
                    }
                    dest.subSequence(from,to)
                }else{
                    // A queued no-op (e.g. unchanged composing text) does not acknowledge
                    // a rejected paste. A genuine bounded correction re-enables Save.
                    if(rejectedTargetEdit && (inserted!=removed || (0 until inserted).any{source[start+it]!=dest[from+it]})){
                        rejectedTargetEdit=false
                        error=null
                    }
                    null
                }
            })
            setText(r?.target.orEmpty());minHeight=ui.dp(48)
        }
        val ruleEnabled=CheckBox(this).apply{text="Rule enabled";isChecked=r?.enabled?:true;minHeight=ui.dp(48);textSize=15f}
        fun disablingSavedField() = r!=null && r.enabled && r.mode in ContentRules.fields && !ruleEnabled.isChecked
        val consent=CheckBox(this).apply{minHeight=ui.dp(48)}
        body.addView(targets);body.addView(consent)
        var previous=-1;val values=mutableMapOf("LIMIT" to (r?.minutes?:30).toString(),"DELAY" to (r?.delaySeconds?:10).toString())
        fun modeChange(index:Int){
            if(previous==index)return
            modes.getOrNull(previous)?.first?.let{if(it=="LIMIT"||it=="DELAY")values[it]=number.text.toString()}
            previous=index;val mode=modes[index].first;val numeric=mode=="LIMIT"||mode=="DELAY"
            number.visibility=if(numeric)View.VISIBLE else View.GONE;numberLabel.visibility=number.visibility
            if(numeric){numberLabel.text=if(mode=="LIMIT")"Daily budget in minutes (1–1440)" else "Opening delay in seconds (1–3600)";number.contentDescription=numberLabel.text;number.setText(values[mode]);number.setSelection(number.text.length)}
            usageButton.visibility=if(mode=="LIMIT")View.VISIBLE else View.GONE
            val web=mode in ContentRules.websites
            val field=mode in ContentRules.fields
            targets.visibility=if(field)View.VISIBLE else View.GONE
            targets.hint=if(web)"example.org, school.edu" else "@creator, @teacher"
            consent.visibility=if(field&&!disablingSavedField())View.VISIBLE else View.GONE;consent.isChecked=false
            consent.text=if(web)"Allow local comparison of the visible address bar for this rule" else "Allow local comparison of the visible creator handle for this rule"
            detail.text=when(mode){
                in ContentRules.fields-> (if(web)"Enter up to 20 domains, including subdomains automatically. " else "Enter up to 20 exact @handles (Latin A–Z or Devanagari). ")+
                    (if(mode.endsWith("_ALLOW"))"Only listed matches are allowed when recognized. Active study lists combine. " else "Listed matches trigger a pause. ")+
                    "Separate entries with commas. Only your list is saved. Unknown layouts stay open."+
                    (if(web && pkg=="org.mozilla.firefox")" Firefox needs a marked domain in the address bar; plain search or address labels stay open." else "")
                "CLIPS","YT_HOME"->"Checks visible control IDs. Unsupported layouts stay open. Compatibility is unverified."
                "LIMIT"->"Uses Android's daily usage estimate if Usage Access is available. Without it, this rule cannot enforce the budget."
                "DELAY"->"Adds a deliberate pause before opening the selected app."
                "SHORTS"->"Only recognized Shorts player screens trigger this rule. Unsupported layouts are allowed. Compatibility with your installed YouTube version is unverified."
                else->"Intervenes when this app opens during the times you select."
            }
            updatePreview()
        }
        modeChange(spin.selectedItemPosition.coerceAtLeast(0))
        spin.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){modeChange(i)}
            override fun onNothingSelected(p:AdapterView<*>?){}
        }
        ui.section(body,"When it applies")
        val initial=if(r==null&&preset!=null)preset.draft else BoundaryPresets.fromRule(r)
        fun check(label:String,value:Boolean)=CheckBox(this).apply{text=label;isChecked=value;minHeight=ui.dp(48);textSize=15f}
        val templateButton=ui.action("Use an editable schedule preset",false){}
        body.addView(templateButton);ui.gap(body,4)
        val focus=check("Only during a focus session",initial.focusOnly);body.addView(focus)
        val custom=check("Set a daily time window",initial.window);body.addView(custom)
        var start=initial.start;var end=initial.end
        val times=ui.column()
        fun timeButton(isStart:Boolean):Button{
            lateinit var button:Button
            button=ui.action((if(isStart)"From  " else "Until  ")+stamp(if(isStart)start else end),false){
                if(!editorReady())return@action
                val current=if(isStart)start else end
                val picker=TimePickerDialog(this,{view,h,m->
                    val owner=child as? TimePickerDialog
                    if(!resumed || activeRuleEditor!==d || !d.isShowing || owner?.isShowing!=true ||
                        view.rootView!==owner.window?.decorView)return@TimePickerDialog
                    if(isStart)start=h*60+m else end=h*60+m
                    button.text=(if(isStart)"From  " else "Until  ")+stamp(if(isStart)start else end)
                    updatePreview()
                },current/60,current%60,android.text.format.DateFormat.is24HourFormat(this))
                child=picker;picker.show()
            }
            return button
        }
        val fromButton=timeButton(true);val untilButton=timeButton(false)
        times.addView(fromButton);ui.gap(times,4);times.addView(untilButton);ui.gap(times,5)
        times.addView(ui.text("An end earlier than the start continues past midnight. The chosen weekdays refer to the starting day.",13,ui.muted))
        body.addView(times);times.visibility=if(custom.isChecked)View.VISIBLE else View.GONE
        custom.setOnCheckedChangeListener{_,v->times.visibility=if(v)View.VISIBLE else View.GONE;updatePreview()}
        focus.setOnCheckedChangeListener{_,_->updatePreview()}
        var days=initial.days
        val dayButton=ui.action("Days · "+humanDays(days),false){}
        dayButton.setOnClickListener{
            if(!editorReady())return@setOnClickListener
            var draft=days
            val dd=AlertDialog.Builder(this).setTitle("Active days").setMultiChoiceItems(arrayOf("Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"),BooleanArray(7){days and (1 shl it)!=0}){_,i,isOn->draft=if(isOn)draft or (1 shl i) else draft and (1 shl i).inv()}
                .setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create()
            child=dd;dd.show();dd.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener applyDays@{if(!ownsChild(dd))return@applyDays;if(draft==0)toast("Choose at least one day.")else{days=draft;dayButton.text="Days · "+humanDays(days);updatePreview();dd.dismiss()}}
        };ui.gap(body,8);body.addView(dayButton)
        templateButton.setOnClickListener{
            if(!editorReady())return@setOnClickListener
            val choices=BoundaryPresets.templates
            child=AlertDialog.Builder(this).setTitle("Change this draft schedule")
                .setItems(choices.map{it.title+" · "+it.draft.summary(humanDays(it.draft.days),stamp)}.toTypedArray()){dialog,i->
                    // A list selection may arrive after Cancel or after another child opens.
                    // Only the current foreground chooser may change the retained draft.
                    if(dialog !is AlertDialog || !ownsChild(dialog))return@setItems
                    // Edit only local controls; never save a rule or change Android access.
                    val choice=choices[i].draft
                    start=choice.start;end=choice.end;days=choice.days
                    focus.isChecked=choice.focusOnly;custom.isChecked=choice.window
                    times.visibility=if(choice.window)View.VISIBLE else View.GONE
                    fromButton.text="From  "+stamp(start);untilButton.text="Until  "+stamp(end)
                    dayButton.text="Days · "+humanDays(days);updatePreview()
                }.setNegativeButton("Cancel",null).show()
        }
        body.addView(ruleEnabled)
        fun draftSchedule()=BoundaryPresets.Draft(focus.isChecked,custom.isChecked,start,end,days)
        ui.section(body,"Review before saving")
        val preview=ui.text("",15,ui.ink,650)
        body.addView(preview)
        body.addView(ui.text("This is a draft, not active protection. Only Save changes the rule.",13,ui.muted))
        updatePreview={
            val mode=modes[spin.selectedItemPosition]
            val numeric=number.text.toString().toIntOrNull()
            val behavior=when(mode.first){
                "LIMIT"->if(numeric!=null&&numeric in 1..1440)"Daily budget · $numeric min" else "Daily budget · enter minutes"
                "DELAY"->if(numeric!=null&&numeric in 1..3600)"Opening pause · $numeric sec" else "Opening pause · enter seconds"
                else->mode.second
            }
            applyText(preview,if(disablingSavedField())"$name · turn off the saved rule only" else
                "$name · $behavior\n"+draftSchedule().summary(humanDays(days),stamp)+"\n"+if(ruleEnabled.isChecked)"Enabled after save, subject to permission and evidence" else "Off after save")
        }
        number.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){updatePreview()}
            override fun afterTextChanged(s:Editable?){}
        })
        updatePreview()
        val issue=ui.text("",14,ui.warm);issue.accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE;body.addView(issue)
        body.isFocusableInTouchMode=true;body.requestFocus()
        val scroll=ui.scroll(body)
        val b=AlertDialog.Builder(this).setTitle(if(r==null)"New rule" else "Edit rule").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null)
        if(r!=null)b.setNeutralButton("Delete",null)
        d=b.create()
        activeRuleEditor=d
        d.setOnDismissListener{
            if(activeRuleEditor===d)activeRuleEditor=null
            // A queued Cancel may finish this editor immediately after its picker opens.
            // Do not leave a child (especially Delete) acting for a cancelled draft.
            child?.takeIf{it.isShowing}?.dismiss()
            child=null
        }
        d.show()
        if(r!=null)d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
            if(!editorReady())return@setOnClickListener
            child=confirmRuleDeletion(r,{d.dismiss();ruleChanged()},{issue.text="Couldn't delete this rule."},{activeRuleEditor===d && d.isShowing})
        }
        ruleEnabled.setOnCheckedChangeListener{_,_->
            val turnOff=disablingSavedField()
            d.getButton(AlertDialog.BUTTON_POSITIVE).text=if(turnOff)"Turn off rule" else "Save"
            issue.text=if(turnOff)"Only this rule will turn off. Its saved settings stay unchanged; other edits are not applied." else ""
            consent.error=null;consent.isChecked=false
            val field=modes[spin.selectedItemPosition].first in ContentRules.fields
            consent.visibility=if(field&&!turnOff)View.VISIBLE else View.GONE
            updatePreview()
        }
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(!editorReady())return@setOnClickListener
            if(r!=null&&!savedRuleStillMatches(r)){issue.text="Rule changed or unavailable. Close and reopen it before saving. You can pause protection in Settings.";return@setOnClickListener}
            if(r!=null && disablingSavedField()){
                // Revoking this one rule never requires permission to inspect its target.
                // Copy the last saved version; do not silently apply unconfirmed field edits.
                runCatching{check(store.turnOffSavedRule(r))}
                    .onSuccess{if(activeRuleEditor===d)activeRuleEditor=null;d.dismiss();ruleChanged();toast("Rule turned off")}
                    .onFailure{issue.text="Rule changed or unavailable. Close and reopen it before saving. You can pause protection in Settings.";scroll.post{scroll.fullScroll(View.FOCUS_DOWN)}}
                return@setOnClickListener
            }
            val mode=modes[spin.selectedItemPosition].first
            val n=number.text.toString().toIntOrNull()
            if(mode=="LIMIT" && (n==null || n !in 1..1440)){number.error="Enter 1 to 1440 minutes";return@setOnClickListener}
            if(mode=="DELAY" && (n==null || n !in 1..3600)){number.error="Enter 1 to 3600 seconds";return@setOnClickListener}
            if(custom.isChecked&&start==end){issue.text="Use different start and end times, or turn off the window for all-day coverage.";scroll.post{scroll.fullScroll(View.FOCUS_DOWN)};return@setOnClickListener}
            if(mode in ContentRules.fields && rejectedTargetEdit){
                targets.error=targetLimitNotice;targets.requestFocus();return@setOnClickListener
            }
            if(mode in ContentRules.fields && !consent.isChecked){
                consent.error="Review this opt-in first";consent.requestFocus();return@setOnClickListener
            }
            val schedule=draftSchedule()
            if(!schedule.valid){issue.text="Check weekdays and time window.";return@setOnClickListener}
            val updated=schedule.apply(Rule(id=r?.id?:0L,packageName=pkg,label=name.take(250),mode=mode,minutes=if(mode=="LIMIT")n!! else r?.minutes?:30,delaySeconds=if(mode=="DELAY")n!! else r?.delaySeconds?:10,enabled=ruleEnabled.isChecked,target=if(mode in ContentRules.fields)targets.text.toString().trim() else ""))
            if(mode in ContentRules.fields&&!ContentRules.valid(updated)){
                targets.error=if(mode in ContentRules.websites)"Use plain domains like school.edu, not page links; up to 20, separated by commas." else "Use exact @handles, not display names or links: Latin A–Z or Devanagari, up to 20 separated by commas.";targets.requestFocus();return@setOnClickListener
            }
            // New choices come from a snapshot. Recheck only the selected package when Save
            // is explicitly pressed; do not make an old rule's off/delete path depend on installation.
            if(picked!=null && !runCatching{
                val pm=packageManager
                val info=pm.getApplicationInfo(picked.pkg,0)
                val setting=pm.getApplicationEnabledSetting(picked.pkg)
                info.packageName==picked.pkg && info.uid==picked.uid && info.enabled &&
                    (setting==android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ||
                     setting==android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            }.getOrDefault(false)){
                issue.text="App changed or is unavailable. Cancel and choose it again."
                scroll.post{scroll.fullScroll(View.FOCUS_DOWN)}
                return@setOnClickListener
            }
            runCatching{store.saveRule(updated)}.onSuccess{
                if(activeRuleEditor===d)activeRuleEditor=null
                d.dismiss();ruleChanged()
                toast(if(updated.enabled&&!consented())"Rule saved. Set up protection when ready." else "Rule saved")
            }.onFailure{issue.text=it.message?.take(120)?:"Couldn't save this rule.";scroll.post{scroll.fullScroll(View.FOCUS_DOWN)}}
        }
    }
    private fun ruleChanged(){Platform.updateSurfaces(this);refresh()}
    private fun notice(title:String,text:String){AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK",null).show()}
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private fun setPrefs(block:SharedPreferences.Editor.()->Unit){store.prefs.edit().apply(block).apply();Platform.updateSurfaces(this)}
    private fun disclosure(){
        // Android queues AlertDialog actions. An offer dismissed in the meantime,
        // or a choice answered in another Activity, is no longer fresh consent.
        fun valid(dialog:DialogInterface)=resumed&&!isFinishing&&!isDestroyed&&(dialog as? AlertDialog)?.isShowing==true
        AlertDialog.Builder(this).setTitle("Allow app boundaries?")
            .setMessage("Android Accessibility can expose screen content. Student Focus uses app identity to recognize selected apps and show a pause. Optional video rules check recognized visible controls. Site and creator rules separately ask to compare the visible address bar or creator handle. Viewed addresses, messages and handles are never logged.\n\nSaved rules and observed stop counts stay on this device. You can pause protection or turn off Accessibility in Android at any time. This permission is not needed for the timer.")
            .setNegativeButton("Not now",null).setNeutralButton("Android settings"){dialog,_->
                if(!valid(dialog))return@setNeutralButton
                // Reviewing or revoking a previous grant never requires new local consent.
                if(!Platform.openAccessibilitySettings(this))accessSettingsHelp()
            }.setPositiveButton("Agree & continue"){dialog,_->
                if(!valid(dialog)||consented())return@setPositiveButton
                setPrefs{putBoolean("consented",true);putBoolean("protection_enabled",true);putLong("pause_until_wall",0L)}
                if(!Platform.openAccessibilitySettings(this))accessSettingsHelp()
                refresh()
            }.show()
    }
    private fun appearanceChanged(style:String?=null,dark:Boolean?=null){
        if(!resumed||isFinishing||isDestroyed)return
        // Skin and light mode are independent settings. A second Activity can change
        // one while this view is stopped, so never write a cached value for the other.
        val prefs=store.prefs
        val savedStyle=UiKit.validateStyle(prefs.getString(UiKit.THEME_KEY,null))
        val savedDark=prefs.getBoolean("dark",false)
        val id=style?.let{UiKit.validateStyle(it)}?:savedStyle
        val mode=dark?:savedDark
        if(id==savedStyle&&mode==savedDark&&id==ui.style&&mode==ui.dark)return
        val edit=prefs.edit()
        if(style!=null&&id!=savedStyle)edit.putString(UiKit.THEME_KEY,id)
        if(dark!=null&&mode!=savedDark)edit.putBoolean("dark",mode)
        edit.apply()
        Platform.updateSurfaces(this)
        explicitThemeRequest=true
        recreate()
    }
    private fun themePicker(){
        val list=ui.column();ui.pad(list,15,8,15,12)
        val intro=ui.text("Choose one complete look. Your timer, rules and study history stay the same.",14,ui.muted)
        list.addView(intro);ui.gap(list,9)
        val d=AlertDialog.Builder(this).setTitle("Choose your theme").setView(ui.scroll(list)).setNegativeButton("Close",null).create()
        val descriptions=listOf("Mint planet · textured violet","Paper planes · sunshine & sky","Calm pond · warm editorial","Acid lime · oscilloscope grid","Pixel window · cosy desk","Comic poster · joyful star")
        UiKit.STYLES.forEachIndexed{i,id->
            val sample=UiKit(this,ui.dark,id);val chosen=id==ui.style
            val row=ui.horizontal();ui.pad(row,10,8,10,8);ui.ripple(row,ui.surface,14,if(chosen)ui.accent else ui.line);ui.tactile(row)
            val thumb=FrameLayout(this);thumb.background=sample.box(sample.skinHero,9);thumb.clipToOutline=true
            thumb.addView(sample.art(56),FrameLayout.LayoutParams(-1,-1));row.addView(thumb,LinearLayout.LayoutParams(ui.dp(106),ui.dp(56)))
            val words=ui.column();ui.pad(words,10,1,0,1);val title=sample.text(sample.skinName,17,ui.ink,750);title.typeface=sample.displayFace();words.addView(title);ui.gap(words,3);words.addView(ui.text(descriptions[i],12,ui.muted));if(chosen)words.addView(ui.text("Selected",12,ui.accent,700))
            row.addView(words,LinearLayout.LayoutParams(0,-2,1f));row.isFocusable=true;row.isSelected=chosen;row.contentDescription=sample.skinName+(if(chosen)", selected" else "")
            row.setOnClickListener{if(d.isShowing&&resumed&&row.isAttachedToWindow){d.dismiss();appearanceChanged(style=id)}}
            list.addView(row);ui.gap(list,6)
        }
        d.show()
    }
    private fun checkUpdates(manual:Boolean){
        UpdateChecker.check(this,force=manual){result->
            if(isFinishing||isDestroyed)return@check
            if(result.code=="available"&&result.release!=null){
                if(resumed||manual){
                    val release=result.release
                    AlertDialog.Builder(this).setTitle("Update available · v"+release.version)
                        .setMessage(result.message+"\n\nReview the release in your browser. Nothing is installed automatically.")
                        .setNegativeButton("Later",null)
                        .setPositiveButton("Open release"){_,_->if(!UpdateChecker.openRelease(this,release))toast("Couldn't open the release.")}.show()
                }
            } else if(manual)notice("Update check",result.message)
        }
    }

    private fun adminSettings(){
        if(!Platform.openAdminSettings(this))notice("Android security","Open Android Settings and find Device admin apps to review or deactivate this access.")
    }

    private fun showAdminControls(){
        val state=Platform.adminState(this)
        if(state==AdminState.UNAVAILABLE){
            AlertDialog.Builder(this).setTitle("Device Admin status unverified")
                .setMessage("Android did not confirm Student Focus's admin state. You can review or deactivate it in Android settings without changing protection.")
                .setNegativeButton("Close",null).setPositiveButton("Open Android settings"){_,_->adminSettings()}.show()
            return
        }
        val active=state==AdminState.ACTIVE
        AlertDialog.Builder(this).setTitle(if(active)"Deactivate admin?" else "Optional Device Admin")
            .setMessage(if(active)"App rules and local data stay as they are. When Android finishes deactivation, you can uninstall this app normally." else "Android will ask you to activate Student Focus as an administrator. This adds uninstall friction, not an unbreakable lock. We do not use admin to wipe data, lock the screen or change your home screen. You can deactivate it in Settings.")
            .setNeutralButton("Android settings"){_,_->adminSettings()}
            .setNegativeButton("Cancel",null).setPositiveButton(if(active)"Deactivate" else "Continue to Android"){_,_->
                when(if(active)Platform.removeAdmin(this) else Platform.setupAdmin(this)){
                    AdminAction.PROMPT_OPENED->Unit
                    AdminAction.ALREADY_ACTIVE->toast("Android reports Device Admin is already active.")
                    AdminAction.ALREADY_INACTIVE->toast("Android reports Device Admin is already inactive.")
                    AdminAction.REMOVAL_REQUESTED->{toast("Deactivation requested; Android may take a moment.");main.postDelayed(repaint,650)}
                    AdminAction.UNAVAILABLE->toast("Could not confirm the admin action. Review Android settings.")
                }
                refresh()
            }.show()
    }

    private fun settingsPage():View{
        val c=ui.body();title(c,"Your space","Settings.")
        val initialProtection=protectionSnapshot()
        ui.section(c,"Protection center")
        val protectionRow=trustRow(c,"","")
        applyStatus(protectionRow,initialProtection)
        c.addView(ui.action("View protection diagnostics",false){showProtectionDiagnostics()})
        ui.gap(c,8)
        // Grant and master control are separate. Android settings always remain reachable.
        if(!consented())c.addView(ui.action("Set up app protection (optional)"){disclosure()}) else{
            val renderedEnabled=enabled()
            var masterActionUsed=false
            lateinit var master:Button
            master=ui.action(if(renderedEnabled)"Turn protection off" else "Turn protection on",false){
                if(masterActionUsed||!master.isAttachedToWindow||tab!="settings"||isFinishing||isDestroyed||!consented())return@action
                if(enabled()!=renderedEnabled){refresh();return@action}
                masterActionUsed=true
                setPrefs{putBoolean("protection_enabled",!renderedEnabled);putLong("pause_until_wall",0L)};refresh()
            }
            c.addView(master)
        }
        var pauseRow:TrustRow?=null
        var renderedPaused:Boolean?=null
        if(consented()&&enabled()){
            val holder=ui.column()
            var pauseActionUsed=false
            pauseRow=trustRow(holder,"",""){
                val expected=renderedPaused?:return@trustRow
                val now=System.currentTimeMillis()
                if(pauseActionUsed||!holder.isAttachedToWindow||tab!="settings"||isFinishing||isDestroyed||!consented()||!enabled())return@trustRow
                if((pauseUntil(now)>now)!=expected){refresh();return@trustRow}
                pauseActionUsed=true
                if(expected)setPrefs{putLong("pause_until_wall",0L)} else {
                    GuardPause.start(this,store.prefs,15*60*1000L,now);Platform.updateSurfaces(this)
                }
                refresh()
            }
            c.addView(holder)
        }
        val accessRow=trustRow(c,"Accessibility","Optional for app boundaries. You may deny or revoke it.") {
            if(!consented())disclosure() else if(!Platform.openAccessibilitySettings(this))accessSettingsHelp()
        }
        val usageRow=trustRow(c,"Usage Access","Optional for daily budgets and usage totals."){usageDisclosure()}
        val quietRow=trustRow(c,"Quiet notifications",NotificationFocus.settingsSummary(this)){
            NotificationFocus.showControls(this) { refresh() }
        }
        val adminRow=trustRow(c,"Device Admin","Optional uninstall reminder. Does not keep Accessibility enabled."){showAdminControls()}
        fun updateTrust(s:ProtectionSnapshot){
            applyStatus(protectionRow,s)
            applyText(accessRow.heading,"Accessibility · "+when(s.permission){
                ProtectionPermission.GRANTED->"On"
                ProtectionPermission.DENIED->"Off"
                else->"Unverified"
            })
            applyText(accessRow.detail,if(s.permission==ProtectionPermission.GRANTED)
                "Permission is on in Android. Service connection is reported above. You can revoke access in Android."
            else "Optional for app boundaries. Without verified access, the timer still works.")
            applyText(usageRow.heading,"Usage Access · "+when(s.usageAccess){true->"On";false->"Off or unavailable";null->"Not verified"})
            applyText(quietRow.detail,NotificationFocus.settingsSummary(this))
            val admin=Platform.adminState(this)
            applyText(adminRow.heading,"Device Admin · "+when(admin){
                AdminState.ACTIVE->"On";AdminState.INACTIVE->"Off";AdminState.UNAVAILABLE->"Unverified"
            })
            applyText(adminRow.detail,when(admin){
                AdminState.ACTIVE->"Deactivate here or in Android before uninstalling; changes may complete asynchronously."
                AdminState.INACTIVE->"Optional uninstall reminder. It does not make your rules permanent or keep Accessibility on."
                AdminState.UNAVAILABLE->"Review its state in Android settings. No admin change is confirmed."
            })
            // Pause is local recovery and must remain reachable when OS permission evidence is unavailable.
            pauseRow?.let{
                val paused=(s.pausedUntilMillis?:0L)>System.currentTimeMillis()
                renderedPaused=paused
                applyText(it.heading,if(paused)"Resume now" else "Pause for 15 minutes")
                applyText(it.detail,if(paused)"Resume saved boundaries whenever you choose." else "Temporarily suspend all interventions.")
            }
        }
        updateTrust(initialProtection)
        ui.section(c,"Appearance and study")
        val themePanel=ui.horizontal();ui.material(themePanel,if(ui.dark)ui.soft else ui.peach,18,specular=.72f,grain=.50f);ui.pad(themePanel,12,8)
        val themeInk=if(ui.dark)ui.ink else ui.deep
        themePanel.addView(ui.symbol("moon",ui.peach,ui.deep,38),LinearLayout.LayoutParams(ui.dp(38),ui.dp(38)))
        val themeWords=ui.column();ui.pad(themeWords,9,0,5,0);themeWords.addView(ui.text(ui.skinName,17,themeInk,700));ui.gap(themeWords,1);themeWords.addView(ui.text(if(ui.dark)"Midnight" else "Daylight",13,themeInk));themePanel.addView(themeWords,LinearLayout.LayoutParams(0,-2,1f))
        val toggle=Switch(this);toggle.isChecked=ui.dark;toggle.minWidth=ui.dp(48);toggle.minHeight=ui.dp(48);toggle.contentDescription="Midnight theme";toggle.setOnCheckedChangeListener{v,on->if(v.isAttachedToWindow)appearanceChanged(dark=on)};themePanel.addView(toggle)
        c.addView(themePanel);ui.gap(c,7)
        ui.lineItem(c,"Choose a visual theme",ui.skinName+" · 6 distinct styles",{themePicker()})
        fun option(label:String,detail:String,key:String,default:Boolean=false,rebuild:Boolean=false){
            val row=ui.horizontal();ui.pad(row,10,10);ui.material(row,ui.surface,ui.skinRound,ui.line)
            val words=ui.column();words.addView(ui.text(label,16,ui.ink,670));ui.gap(words,4)
            words.addView(ui.text(detail,13,ui.muted));row.addView(words,LinearLayout.LayoutParams(0,-2,1f))
            val toggle=Switch(this);toggle.contentDescription=label;toggle.minimumHeight=ui.dp(48)
            toggle.minWidth=ui.dp(48);toggle.isChecked=store.prefs.getBoolean(key,default)
            toggle.setOnCheckedChangeListener{_,on->
                store.prefs.edit().putBoolean(key,on).apply()
                if(rebuild){SceneCache.trim();recreate()}
            }
            row.addView(toggle);c.addView(row);ui.gap(c,7)
        }
        val qualityNames=listOf("High","Balanced","Light")
        val qualityKeys=listOf("high","balanced","light")
        val quality=if(store.prefs.getBoolean("economy",false))"light" else
            store.prefs.getString(MotionPolicy.PREF_QUALITY,"balanced")?.takeIf{it in qualityKeys}?:"balanced"
        fun motionDetail():String{
            val activeMotion=ui.motion.profile()
            return qualityNames[qualityKeys.indexOf(quality)]+" preference · "+activeMotion.label+" now"+(if(activeMotion.reduced)" · Reduced motion" else "")
        }
        val motionRow=trustRow(c,"Motion quality",motionDetail()){
            AlertDialog.Builder(this).setTitle("Motion quality").setSingleChoiceItems(qualityNames.toTypedArray(),qualityKeys.indexOf(quality)){dialog,i->
                store.prefs.edit().putString(MotionPolicy.PREF_QUALITY,qualityKeys[i]).putBoolean("economy",i==2).apply()
                dialog.dismiss();SceneCache.trim();recreate()
            }.setNegativeButton("Cancel",null).show()
        }
        bindLivePageRefresh { val state=protectionSnapshot();updateTrust(state);applyText(motionRow.detail,motionDetail());state.nextBoundaryMillis }
        option("Reduce motion","Keep visuals steady without removing controls. Android's animation preference is also respected.",MotionPolicy.PREF_REDUCE,rebuild=true)
        option("Touch feedback","Optional vibration for intentional actions; respects Android settings.",MotionPolicy.PREF_HAPTICS,default=true)
        option("Study suggestions","Uses the upcoming exams you added and existing study plans. No predictions or account.",StudyLaunchPlan.SUGGEST_PREF,default=true)
        option("Pause before stopping","Take ten seconds to reconsider pausing or ending a timer. You can always stop immediately.","reflect")
        option("Strict focus","During active study, pausing or ending a study timer, or pausing app protection, adds a ten-second reflection. Home, immediate stop and Android recovery stay available.","strict_focus")
        ui.section(c,"Make it yours")
        ui.lineItem(c,"Timer shortcuts","Add the Focus timer widget from your launcher, or its tile from the Quick Settings editor. Both open the timer without starting a session.")
        if(!packageName.endsWith(".lab")){
        ui.section(c,"Updates")
        val updateRow=ui.horizontal();ui.material(updateRow,ui.surface,ui.skinRound,ui.line);ui.pad(updateRow,11,8)
        val updateText=ui.column();updateText.addView(ui.text("Check on app open",16,ui.ink,650));ui.gap(updateText,3)
        updateText.addView(ui.text("Optional GitHub request, at most once a day. No background polling or automatic installs.",13,ui.muted))
        updateRow.addView(updateText,LinearLayout.LayoutParams(0,-2,1f))
        val updateToggle=Switch(this);updateToggle.isChecked=store.prefs.getBoolean(UpdateChecker.OPT_IN,false);updateToggle.minWidth=ui.dp(48);updateToggle.minHeight=ui.dp(48);updateToggle.contentDescription="Automatic update checks"
        // The switch reports the saved choice, not a request awaiting confirmation.
        // Only a click can write consent. Rebinding after another Activity changes it is read-only.
        var pending:AlertDialog?=null
        fun sync(){updateToggle.isChecked=store.prefs.getBoolean(UpdateChecker.OPT_IN,false)}
        syncUpdateChoice={pending?.dismiss();pending=null;sync()}
        updateToggle.setOnClickListener{
            if(!resumed||!updateToggle.isAttachedToWindow){sync();return@setOnClickListener}
            val requested=updateToggle.isChecked
            val saved=store.prefs.getBoolean(UpdateChecker.OPT_IN,false)
            sync()
            if(requested==saved)return@setOnClickListener
            if(!requested){
                store.prefs.edit().putBoolean(UpdateChecker.OPT_IN,false).apply();sync()
            }else{
                pending=confirmForegroundChoice("Enable optional update checks?",
                    "Student Focus will request the public release information from GitHub when you open the app, at most once per day. GitHub receives a normal internet request. No study data is uploaded and nothing installs automatically.","Cancel","Enable"){
                    if(updateToggle.isAttachedToWindow){
                        store.prefs.edit().putBoolean(UpdateChecker.OPT_IN,true).apply();sync()
                    }
                }
            }
        };updateRow.addView(updateToggle);c.addView(updateRow);ui.gap(c,6)
        ui.lineItem(c,"Check for updates","Manual check of the official GitHub releases.",{checkUpdates(true)})
        }
        ui.section(c,"Your data")
        val offline=packageName.endsWith(".lab")
        ui.lineItem(c,"Privacy",if(offline)"No Internet permission. Local records only." else "No account, groups, ads or cloud uploads. Optional updater asks GitHub for public release info only.",{
            notice("Private by design","Rules, timer history and observed stop counts are stored locally. With Usage Access, Android supplies app activity totals. The Android usage database is separate and is not erased when you reset Student Focus.\n\nThe app excludes its data from Android backup. Exports go to a location you choose. No permissions are needed just to use the timer. ${if(offline)"This Lab build has no Internet permission." else "Optional update checks use GitHub and never send private study records."}")
        })
        ui.lineItem(c,"Export study records","Save a local copy from Insights.",{navigate("insights")})
        ui.lineItem(c,"Reset local data","Erase rules, sessions, exam plans and stops. Android grants are managed separately.",{resetDialog()})
        return ui.scroll(c)
    }
    /** A consequential decision belongs to one visible prompt, in this foreground Activity.
     * Stock dialog buttons post separate action and dismiss messages. Take the choice
     * synchronously on the UI thread so a queued second click cannot spend it again. */
    internal fun confirmForegroundChoice(title:String,message:String,keep:String,accept:String,immediate:String?=null,closed:()->Unit={},action:()->Unit):AlertDialog?{
        if(!resumed||isFinishing||isDestroyed)return null
        choicePrompt?.dismiss()
        val builder=AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setNegativeButton(keep,null).setPositiveButton(accept,null)
        if(immediate!=null)builder.setNeutralButton(immediate,null)
        val dialog=builder.create()
        choicePrompt=dialog
        dialog.setOnDismissListener{if(choicePrompt===dialog)choicePrompt=null;closed()}
        dialog.show()
        fun decide(confirmed:Boolean){
            if(choicePrompt!==dialog||!dialog.isShowing)return
            choicePrompt=null
            dialog.dismiss()
            if(confirmed&&resumed&&!isFinishing&&!isDestroyed)action()
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener{decide(false)}
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{if(it.isEnabled)decide(true)}
        if(immediate!=null)dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{decide(true)}
        return dialog
    }
    private fun resetDialog(){
        confirmForegroundChoice("Erase your local data?","All rules, timer sessions, plans, stops and local settings will be deleted. This can't be undone. Android's usage records and permission grants are separate. Protection will be switched off. Export your study records from Insights first if needed.","Keep data","Erase local data"){
                runCatching{
                    val quietStopped=NotificationFocus.stopForReset(this)
                    setPrefs{putBoolean("consented",false);putBoolean("protection_enabled",false);putLong("pause_until_wall",0L)}
                    SessionStore.clearAll(this);store.clearRules();store.clearInterventions()
                    store.prefs.edit().clear().putBoolean("consented",false).putBoolean("protection_enabled",false).apply()
                    GuardService.refresh();Platform.updateSurfaces(this)
                    toast(if(quietStopped)"Local data erased. Android permissions can be revoked in Settings." else "Local study data erased. Check Android Modes to stop any remaining Student Focus Quiet rule.");recreate()
                }.onFailure{notice("Reset incomplete","Some local data could not be removed. Check your rules and history, then try again.")}
        }
    }
}
