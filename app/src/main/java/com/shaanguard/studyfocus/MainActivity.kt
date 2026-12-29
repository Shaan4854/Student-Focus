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
import android.animation.ValueAnimator
import android.view.animation.OvershootInterpolator
import android.text.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val store by lazy { FocusStore.get(this) }
    private val workers=Executors.newSingleThreadExecutor()
    private var tab="today"
    private val tabs=listOf("today","rules","focus","plan","insights")
    private val pages=tabs+"settings"
    lateinit var ui:UiKit
        private set
    private lateinit var surface:FrameLayout
    private var tabScroll=mutableMapOf<String,Int>()
    private var started=false
    private var displayed:View?=null
    private val main=Handler(Looper.getMainLooper())
    private var resumed=false
    private var previousNav=-1
    private var tabChanged=false
    private var ruleFilter="All"
    private var rulePage=0
    private var todayBoundary=Long.MAX_VALUE
    private var clockListening=false
    private val clockChange=object:BroadcastReceiver(){
        override fun onReceive(c:Context,i:Intent){if(resumed){main.removeCallbacks(repaint);main.post(repaint)}}
    }
    private val repaint=Runnable{if(resumed && (tab=="today"||tab=="settings"))refresh()}
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(resumed && key in setOf("guard_health_changed","session_seq","pause_until_wall","consented","protection_enabled")){
            main.removeCallbacks(repaint);main.post(repaint)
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
        super.onResume();resumed=true;store.prefs.registerOnSharedPreferenceChangeListener(listener)
        NotificationFocus.reconcile(this)
        val filter=IntentFilter().apply{
            addAction(Intent.ACTION_TIME_CHANGED);addAction(Intent.ACTION_TIMEZONE_CHANGED);addAction(Intent.ACTION_DATE_CHANGED)
            if(Build.VERSION.SDK_INT>=35){
                addAction(NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED)
                addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED)
            }
        }
        clockListening=runCatching{if(Build.VERSION.SDK_INT>=33)registerReceiver(clockChange,filter,Context.RECEIVER_NOT_EXPORTED) else registerReceiver(clockChange,filter);true}.getOrDefault(false)
        if(started)refresh();started=true
        if(!packageName.endsWith(".lab")&&store.prefs.getBoolean(UpdateChecker.OPT_IN,false))checkUpdates(false)
    }
    override fun onPause(){resumed=false;store.prefs.unregisterOnSharedPreferenceChangeListener(listener);if(clockListening)unregisterReceiver(clockChange);clockListening=false;main.removeCallbacks(repaint);super.onPause()}
    override fun onSaveInstanceState(out:Bundle){rememberScroll();out.putString("page",tab);out.putIntArray("offsets",pages.map{tabScroll[it]?:0}.toIntArray());super.onSaveInstanceState(out)}
    override fun onNewIntent(i:Intent){super.onNewIntent(i);setIntent(i);if(i.action==NotificationManager.ACTION_AUTOMATIC_ZEN_RULE)navigate("settings")else i.getStringExtra("tab")?.let{navigate(it)}}
    override fun onTrimMemory(level:Int){
        super.onTrimMemory(level)
        if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)SceneCache.trim()
    }
    override fun onDestroy(){workers.shutdownNow();super.onDestroy()}
    override fun onBackPressed(){if(tab!="today")navigate("today") else super.onBackPressed()}
    @Deprecated("Framework delegate")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        FocusPages.finishExport(this,requestCode,resultCode,data)
    }
    private fun rememberScroll(){(displayed as? ScrollView)?.let{tabScroll[tab]=it.scrollY}}
    fun navigate(tab:String){
        val next=tab.lowercase(Locale.ROOT);if(next !in pages)return
        if(next==this.tab && displayed!=null)return
        previousNav=tabs.indexOf(this.tab);tabChanged=true;rememberScroll();this.tab=next;displayed=null;refresh()
    }
    fun refreshTop(){ tabScroll[tab]=0;displayed=null;refresh() }
    fun refresh(){
        if(isFinishing || isDestroyed)return
        rememberScroll()
        val outer=ui.column().apply{ui.backdrop(this)}
        // On edge-to-edge targets keep the app content outside the system bars/cutout.
        if(Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(false)
            outer.setOnApplyWindowInsetsListener{v,ins->
                val bars=ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);ins
            }
        }
        setContentView(outer)
        val header=ui.horizontal();ui.pad(header,18,1,8,1)
        val brand=ui.horizontal();brand.gravity=Gravity.CENTER_VERTICAL
        brand.addView(ui.symbol(ui.skinGlyph,ui.lime,ui.deep,29),LinearLayout.LayoutParams(ui.dp(29),ui.dp(29)))
        val label=ui.text(if(ui.style=="orbit")"student focus" else if(ui.style=="pop")"STUDENT FOCUS" else "Student Focus",18,ui.ink,760);if(ui.style!="orbit")label.typeface=ui.displayFace(if(ui.style=="koi")400 else 700);label.letterSpacing=-.035f;ui.pad(label,7,0,0,0);brand.addView(label)
        header.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        val settings=FrameLayout(this).apply{
            ui.ripple(this,if(tab=="settings")ui.soft else Color.TRANSPARENT,22);ui.tactile(this)
            contentDescription=if(tab=="settings")"Settings, selected" else "Open settings"
            isFocusable=true;setOnClickListener{navigate("settings")}
            addView(FieldIcon(context,"settings",ui.ink),FrameLayout.LayoutParams(ui.dp(23),ui.dp(23),Gravity.CENTER))
        }
        val appearance=FrameLayout(this).apply{ui.ripple(this,Color.TRANSPARENT,22);contentDescription="Choose a visual theme";isFocusable=true;setOnClickListener{themePicker()};addView(FieldIcon(context,"spark",ui.accent),FrameLayout.LayoutParams(ui.dp(21),ui.dp(21),Gravity.CENTER))}
        header.addView(appearance,LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)))
        header.addView(settings,LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));outer.addView(header)
        surface=FrameLayout(this);outer.addView(surface,LinearLayout.LayoutParams(-1,0,1f))
        val v=when(tab){
            "focus"->FocusPages.focus(this)
            "plan"->FocusPages.planner(this)
            "insights"->FocusPages.insights(this)
            "rules"->rulesPage()
            "settings"->settingsPage()
            else->if(ui.style=="orbit")todayPage()else themedTodayPage()
        }
        displayed=v;if(Build.VERSION.SDK_INT>=28)v.accessibilityPaneTitle=tab.replaceFirstChar{it.uppercaseChar()};surface.addView(v);if(v is ScrollView){val y=tabScroll[tab]?:0;if(y>0)v.post{v.scrollTo(0,y)}}
        val animateTransition=tabChanged && !ui.economy && ValueAnimator.areAnimatorsEnabled()
        if(animateTransition){v.alpha=.76f;v.translationY=ui.dp(6).toFloat();v.animate().alpha(1f).translationY(0f).setDuration(190).start()}
        val previous=previousNav;tabChanged=false;previousNav=-1
        ui.divider(outer);val bar=FrameLayout(this);bar.setBackgroundColor(ui.surface)
        val nav=ui.horizontal();nav.gravity=Gravity.CENTER;ui.pad(nav,4,2,4,2)
        val which=tabs.indexOf(tab);val pill=View(this).apply{background=ui.box(if(ui.style=="orbit")ui.soft else ui.skinAction,18);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        if(which>=0)bar.addView(pill,FrameLayout.LayoutParams(ui.dp(52),ui.dp(28)).apply{topMargin=ui.dp(4)})
        for(key in tabs){
            val chosen=key==tab
            val item=ui.column();item.gravity=Gravity.CENTER;item.minimumHeight=ui.dp(53);item.isFocusable=true;ui.ripple(item,Color.TRANSPARENT,15)
            val icon=FieldIcon(this,if(key=="today")ui.skinGlyph else if(key=="plan")"calendar" else key,if(chosen)if(ui.style=="orbit")ui.accent else ui.skinActionInk else ui.muted);icon.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            item.addView(icon,LinearLayout.LayoutParams(ui.dp(21),ui.dp(21)));ui.gap(item,3)
            val title=key.replaceFirstChar{it.uppercaseChar()};val labelView=ui.text(title,12,if(chosen)ui.accent else ui.muted,if(chosen)730 else 500)
            labelView.gravity=Gravity.CENTER;labelView.textAlignment=View.TEXT_ALIGNMENT_CENTER;labelView.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;item.addView(labelView,LinearLayout.LayoutParams(-1,-2))
            item.contentDescription=if(chosen)"$title, current tab" else title;item.isSelected=chosen;item.setOnClickListener{navigate(key)}
            nav.addView(item,LinearLayout.LayoutParams(0,-2,1f))
        };bar.addView(nav,FrameLayout.LayoutParams(-1,-2));outer.addView(bar)
        if(which>=0)bar.addOnLayoutChangeListener(object:View.OnLayoutChangeListener{
            override fun onLayoutChange(v:View,l:Int,t:Int,r:Int,b:Int,ol:Int,ot:Int,orr:Int,ob:Int){
                bar.removeOnLayoutChangeListener(this)
                fun at(i:Int):Float{val child=nav.getChildAt(i);return child.left+(child.width-ui.dp(52))/2f}
                val dest=at(which);pill.translationX=if(animateTransition&&previous in tabs.indices)at(previous) else dest
                if(pill.translationX!=dest)pill.animate().translationX(dest).setDuration(245).setInterpolator(OvershootInterpolator(.6f)).start()
            }
        })
        updateBack()
        if(tab=="today"||tab=="settings"){
            main.removeCallbacks(repaint)
            val now=System.currentTimeMillis()
            val until=pauseUntil().takeIf{it>now}?:Long.MAX_VALUE
            val next=minOf(until,if(tab=="today")todayBoundary else Long.MAX_VALUE)
            if(next!=Long.MAX_VALUE)main.postDelayed(repaint,(next-now).coerceAtLeast(0L)+80L)
        }
    }
    private fun title(c:LinearLayout,index:String,title:String,summary:String=""){
        val row=ui.horizontal()
        row.addView(ui.heading(title),LinearLayout.LayoutParams(0,-2,1f))
        if(index.isNotEmpty()){
            val badge=ui.text(index,12,ui.accent,650);ui.pad(badge,9,4);badge.background=ui.box(ui.soft,12);row.addView(badge)
        }
        c.addView(row);if(summary.isNotBlank()){ui.gap(c,3);c.addView(ui.text(summary,15,ui.muted))};ui.gap(c,11)
    }
    private fun stamp(t:LocalTime)=java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date.from(t.atDate(LocalDate.now()).atZone(ZoneId.systemDefault()).toInstant()))
    private fun stamp(minute:Int)=stamp(LocalTime.of(minute/60,minute%60))
    private fun humanDays(mask:Int):String=when(mask){127->"Every day";31->"Mon–Fri";96->"Sat–Sun";else->listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun").filterIndexed{i,_->mask and (1 shl i)!=0}.joinToString(", ")}
    private fun label(r:Rule)=r.label.ifBlank{r.packageName}
    private fun pauseUntil()=store.prefs.getLong("pause_until_wall",0L)
    private fun enabled()=store.prefs.getBoolean("protection_enabled",false)
    private fun consented()=store.prefs.getBoolean("consented",false)
    private fun health():Pair<String,String>{
        val ms=pauseUntil()-System.currentTimeMillis()
        return when{
            !consented()->"Not set up" to "Your timer works without permissions. App rules need your consent."
            !enabled()->"Off" to "Your rules are saved, but protection is switched off."
            !Platform.isAccessibilityEnabled(this)->"Permission is off" to "Accessibility access is off in Android settings. App rules aren't running."
            !GuardService.connected->"Not connected" to "Android has not connected the protection service. App rules aren't running."
            ms>0->"Paused" to "App rules are paused until "+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(pauseUntil()))+"."
            else->"Connected" to "Protection is connected. Only the rules you enabled can intervene."
        }
    }
    private fun studyTime(ms:Long)=when{ms<=0L->"0 min";ms<60_000L->"<1 min";ms<3_600_000L->"${ms/60_000} min";else->"${ms/3_600_000}h ${ms/60_000%60}m"}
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
    fun badges(week:Map<LocalDate,Long>,allRules:List<Rule>){
        val minutesDone=week.values.sum()>=60_000;val days=week.values.count{it>=60_000};val enabled=allRules.count{it.enabled}
        val body=ui.column();ui.pad(body,18,5,18,14)
        fun badge(icon:String,name:String,info:String,earned:Boolean){
            val r=ui.horizontal();ui.pad(r,1,8);r.addView(ui.symbol(icon,ui.deep,if(earned)ui.lime else ui.lavender,42),LinearLayout.LayoutParams(ui.dp(42),ui.dp(42)))
            val t=ui.column();ui.pad(t,12,0,0,0);t.addView(ui.text(name,17,ui.ink,700));ui.gap(t,2);t.addView(ui.text(if(earned)"Earned · $info" else info,14,ui.muted));r.addView(t,LinearLayout.LayoutParams(0,-2,1f));body.addView(r)
        }
        badge("spark","Ignition","File one minute of study this week.",minutesDone)
        badge("orbit","Constellation","Log a minute on three of the last seven days (${days.coerceAtMost(3)}/3).",days>=3)
        badge("shield","Boundary keeper","Enable an app rule ($enabled enabled).",enabled>0)
        AlertDialog.Builder(this).setTitle("Weekly badges").setView(ui.scroll(body)).setPositiveButton("Got it",null).show()
    }
    private fun todayPage():View{
        val c=ui.body();val now=ZonedDateTime.now();todayBoundary=now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        title(c,now.format(DateTimeFormatter.ofPattern("EEE d MMM",Locale.getDefault())),"Your orbit.")
        val active=SessionStore.snapshot(this);val week=SessionStore.lastWeek(this);val all=store.rules();val enabledRules=all.filter{it.enabled};val stops=store.interventionCountToday()
        var preset=store.prefs.getInt("quick_minutes",25).takeIf{it in setOf(15,25,45)}?:25
        val hero=FrameLayout(this);hero.background=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,intArrayOf(ui.c("#282344"),ui.c("#574B91"))).apply{cornerRadius=ui.dp(24).toFloat()};hero.clipToOutline=true
        hero.addView(OrbitalSky(this,ui.dark).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},FrameLayout.LayoutParams(-1,-1))
        val panel=ui.column();ui.pad(panel,13,10,13,12);hero.addView(panel,FrameLayout.LayoutParams(-1,-2))
        val row=ui.horizontal();val type=ui.column();ui.pad(type,3,0,0,0)
        val currentTitle=when{active==null->"LAUNCH PAD";active.paused->"SESSION PAUSED";active.phase.rest->"ON A BREAK";else->"FOCUS IN ORBIT"}
        type.addView(ui.tag(currentTitle,ui.lime));ui.gap(type,4)
        val timer=ui.text("",40,Color.WHITE,750);timer.letterSpacing=-.05f;type.addView(timer)
        val tip=ui.text("",13,ui.c("#EEE9FF"),450);ui.gap(type,3);type.addView(tip)
        row.addView(type,LinearLayout.LayoutParams(0,-2,1f))
        val seed=OrbitSeed(this)
        val size=if(resources.configuration.fontScale>1.4f)76 else if(resources.configuration.screenWidthDp<355)94 else 117
        row.addView(seed,LinearLayout.LayoutParams(ui.dp(size),ui.dp(if(size<100)90 else 102)))
        seed.isFocusable=true;seed.contentDescription="Orbit seed. Tap for a short study cue."
        var cue=-1;val cues=listOf("Pick one page to finish.","Keep a rough-work page handy.","Write the first tiny step.")
        seed.setOnClickListener{cue=(cue+1)%cues.size;tip.text=cues[cue];if(!ui.economy)seed.greet();seed.announceForAccessibility(cues[cue])}
        panel.addView(row)
        val choices=ui.horizontal();val options=listOf(15,25,45)
        val action=ui.action(if(active!=null)"Open session" else "Start $preset min"){
            if(active==null)runCatching{SessionStore.start(this,"Countdown","Study",preset)}.onFailure{toast("Couldn’t start this session. Check your timer on Focus.")}
            navigate("focus")
        };ui.ripple(action,ui.lime,15);action.setTextColor(ui.deep)
        fun drawPresets(){
            choices.removeAllViews();timer.text="$preset min";tip.text="One clear stretch of study.";action.text="Start $preset min";seed.pose=options.indexOf(preset)
            options.forEachIndexed{i,n->
                val chip=segment("$n min",preset==n,true){
                    preset=n;store.prefs.edit().putInt("quick_minutes",n).apply();drawPresets();if(!ui.economy)seed.greet()
                }
                choices.addView(chip,LinearLayout.LayoutParams(0,-2,1f).apply{if(i>0)marginStart=ui.dp(6)})
            }
        }
        if(active==null){drawPresets();panel.addView(choices);ui.gap(panel,7)}else{
            val ms=if(active.mode=="Stopwatch")active.elapsed else active.phase.remaining
            val minutes=if(active.mode=="Stopwatch")ms/60_000 else (ms+59_999)/60_000
            timer.text="$minutes min";tip.text=active.subject+" · "+if(active.paused)"paused" else if(active.mode=="Stopwatch")"elapsed" else "remaining"
            seed.pose=if(active.paused)0 else if(active.phase.rest)2 else 1;seed.progress=(1f-active.phase.remaining/active.phase.length.toFloat().coerceAtLeast(1f)).coerceIn(0f,1f)
            if(!active.paused){
                val phaseBoundary=active.phase.remaining
                val minuteBoundary=if(active.mode=="Stopwatch")60_000-active.elapsed%60_000 else (active.phase.remaining%60_000).let{if(it==0L)60_000 else it}
                todayBoundary=minOf(todayBoundary,System.currentTimeMillis()+minOf(phaseBoundary,minuteBoundary))
            }
            val progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=1000;this.progress=(1000*seed.progress).toInt();progressTintList=android.content.res.ColorStateList.valueOf(ui.lime);contentDescription="Current phase: ${(seed.progress*100).toInt()} percent complete"}
            panel.addView(progress,LinearLayout.LayoutParams(-1,ui.dp(8)));ui.gap(panel,9)
        }
        panel.addView(action);c.addView(hero)
        ui.gap(c,11);val duo=ui.horizontal()
        fun stat(label:String,value:String,glyph:String,fill:Int,onClick:()->Unit):LinearLayout{
            val item=ui.column();ui.pad(item,12,11,12,10);ui.ripple(item,fill,17);ui.tactile(item);item.isFocusable=true;item.setOnClickListener{onClick()}
            val top=ui.horizontal();top.addView(ui.text(label,13,ui.deep,650),LinearLayout.LayoutParams(0,-2,1f));top.addView(FieldIcon(this,glyph,ui.deep),LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));item.addView(top);ui.gap(item,5)
            item.addView(ui.text(value,24,ui.deep,760));return item
        }
        val logged=week[now.toLocalDate()]?:0;val log=stat("Study today",studyTime(logged),"focus",ui.lavender){navigate("insights")}
        val badgesEarned=listOf(week.values.sum()>=60_000,week.values.count{it>=60_000}>=3,enabledRules.isNotEmpty()).count{it}
        val wins=stat("Orbit badges","$badgesEarned / 3","spark",ui.peach){badges(week,all)}
        duo.addView(log,LinearLayout.LayoutParams(0,-2,1f));duo.addView(wins,LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=ui.dp(8)});c.addView(duo)
        ui.section(c,"Boundaries")
        val health=health();ui.lineItem(c,"Protection · "+health.first,when{
            health.first=="Connected"->"${enabledRules.size} enabled rules · $stops stops today"
            !consented()->"Set up only if you want help with distracting apps."
            else->health.second
        },{navigate("settings")})
        val next=enabledRules.mapNotNull{r->Rules.nextBoundary(r,now)?.let{r to it}}.minByOrNull{it.second.toInstant()}
        if(next!=null){val (r,t)=next;todayBoundary=minOf(todayBoundary,t.toInstant().toEpochMilli());val day=if(t.toLocalDate()==now.toLocalDate())"Today" else t.format(DateTimeFormatter.ofPattern("EEE d MMM",Locale.getDefault()))
            ui.lineItem(c,"Next schedule change","$day, ${stamp(t.toLocalTime())} · ${label(r)}",{navigate("rules")})
        }else ui.lineItem(c,"Your app rules",if(all.isEmpty())"No rules yet. Pick one app to start." else "${enabledRules.size} enabled · no upcoming time boundary.",{navigate("rules")})
        return ui.scroll(c)
    }
    private fun themedTodayPage():View{
        val c=ui.body()
        val now=ZonedDateTime.now();val day=now.toLocalDate()
        todayBoundary=day.plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        val live=SessionStore.snapshot(this);val week=SessionStore.lastWeek(this)
        val rules=store.rules();val enabledRules=rules.filter{it.enabled}
        val entriesToday=SessionStore.dayCount(this,day)
        val planned=SessionStore.plans(this).firstOrNull{!it.day.isBefore(day)}
        var preset=store.prefs.getInt("quick_minutes",25).takeIf{it in setOf(15,25,45)}?:25
        val date=day.format(DateTimeFormatter.ofPattern("EEE, d MMM",Locale.getDefault()))
        val headline=when(ui.style){"paper"->if(live==null)"Ready for takeoff?" else "Back to focus?";"koi"->"Find your flow.";"signal"->"Find your signal.";"after"->"Study time";else->"LOCK IN!"}
        val image=ui.column();ui.material(image,ui.skinHero,if(ui.style=="after")7 else if(ui.style=="signal")10 else 22);image.clipToOutline=true
        if(ui.style=="after"){
            image.addView(ui.art(174))
            val title=ui.column();ui.pad(title,12,11);title.addView(ui.tag(date,ui.ink));ui.gap(title,4);title.addView(ui.heading(headline));image.addView(title)
        }else{
            val title=ui.column();ui.pad(title,13,13,13,0)
            val dateText=ui.tag(date,ui.skinHeroAccent);val caption=ui.text(headline,if(ui.style=="pop")57 else if(ui.style=="koi")42 else 33,ui.skinHeroInk,750)
            caption.typeface=ui.displayFace(if(ui.style=="koi")400 else 750);caption.letterSpacing=if(ui.style=="pop")-.055f else -.040f
            if(ui.style=="paper"){dateText.gravity=Gravity.CENTER;dateText.textAlignment=View.TEXT_ALIGNMENT_CENTER;caption.gravity=Gravity.CENTER;caption.textAlignment=View.TEXT_ALIGNMENT_CENTER}
            title.addView(dateText);ui.gap(title,4);title.addView(caption);image.addView(title)
            image.addView(ui.art(if(ui.style=="pop")180 else if(ui.style=="signal")163 else if(ui.style=="paper")155 else 160))
        }
        c.addView(image)
        ui.gap(c,9)
        val primary=ui.action(if(live!=null)"Open session" else "Start $preset min"){
            if(live==null)runCatching{SessionStore.start(this,"Countdown","Study",preset)}.onFailure{toast("Couldn’t start this session. Check your timer on Focus.")}
            navigate("focus")
        }
        val choiceRow=ui.horizontal()
        val minutes=listOf(15,25,45)
        fun redrawChoices(){
            choiceRow.removeAllViews();minutes.forEachIndexed{i,n->
                choiceRow.addView(segment("$n min",preset==n){preset=n;store.prefs.edit().putInt("quick_minutes",n).apply();primary.text="Start $preset min";redrawChoices()},LinearLayout.LayoutParams(0,-2,1f).apply{if(i>0)marginStart=ui.dp(5)})
            }
        }
        if(live==null){
            redrawChoices();c.addView(choiceRow);ui.gap(c,7)
        }else{
            val ms=if(live.mode=="Stopwatch")live.elapsed else live.phase.remaining
            val min=if(live.mode=="Stopwatch")ms/60000 else (ms+59_999)/60000
            val state=ui.horizontal();ui.material(state,ui.surface,ui.skinRound,ui.line);ui.pad(state,13,9)
            val details=ui.column();details.addView(ui.text(if(live.paused)"Paused" else if(live.phase.rest)"Break" else "In session",14,ui.muted,650));ui.gap(details,3)
            details.addView(ui.text("$min min · "+live.subject,17,ui.ink,700));state.addView(details,LinearLayout.LayoutParams(0,-2,1f));c.addView(state);ui.gap(c,7)
            if(!live.paused){
                val b=if(live.mode=="Stopwatch")60000-live.elapsed%60000 else (live.phase.remaining%60000L).let{if(it==0L)60000L else it}
                todayBoundary=minOf(todayBoundary,System.currentTimeMillis()+minOf(live.phase.remaining,b))
            }
        }
        c.addView(primary)
        ui.section(c,"Today")
        val totals=ui.horizontal()
        val summary=listOf(Triple("Study time",studyTime(week[day]?:0L),"focus"),Triple("Sessions",entriesToday.toString(),"calendar"),Triple("App rules",rules.size.toString(),"shield"))
        summary.forEachIndexed{i,(label,value,glyph)->
            val item=ui.column();ui.pad(item,7,10,7,10);item.gravity=if(ui.style=="signal"||ui.style=="pop")Gravity.START else Gravity.CENTER
            val fill=when(ui.style){"after"->listOf(ui.lavender,ui.surface,ui.peach)[i];"pop"->listOf(ui.lime,ui.peach,ui.lavender)[i];else->ui.surface}
            val fg=if(ui.style=="pop"||(ui.style=="after"&&i!=1))ui.deep else ui.ink
            ui.ripple(item,fill,ui.skinRound,ui.line);item.minimumHeight=ui.dp(67);item.isFocusable=true;ui.tactile(item)
            val icon=FieldIcon(this,glyph,fg);icon.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;item.addView(icon,LinearLayout.LayoutParams(ui.dp(21),ui.dp(21)))
            ui.gap(item,4)
            val valueView=ui.text(value,if(ui.style=="pop")23 else 21,fg,750);if(ui.style!="paper")valueView.typeface=ui.displayFace(if(ui.style=="koi")400 else 750);item.addView(valueView)
            ui.gap(item,2);item.addView(ui.text(label,12,fg))
            item.setOnClickListener{navigate(if(i==2)"rules" else "insights")}
            totals.addView(item,LinearLayout.LayoutParams(0,-2,1f).apply{if(i>0)marginStart=ui.dp(5)})
        }
        c.addView(totals);ui.section(c,"Up next")
        ui.lineItem(c,planned?.subject?.let{"Exam · $it"}?:"Add your first exam",
            if(planned!=null)"${planned.day.format(DateTimeFormatter.ofPattern("d MMM"))} · ${java.time.temporal.ChronoUnit.DAYS.between(day,planned.day)} days left" else "Set a date and a study goal.",{store.prefs.edit().putInt("focus_plan_tab",0).apply();navigate("plan")})
        val h=health();val stops=store.interventionCountToday();ui.lineItem(c,"Protection · "+h.first,
            if(h.first=="Connected")"${enabledRules.size} enabled rules · $stops stops today" else h.second,{navigate("settings")})
        val next=enabledRules.mapNotNull{r->Rules.nextBoundary(r,now)?.let{r to it}}.minByOrNull{it.second.toInstant()}
        if(next!=null){val (r,t)=next;todayBoundary=minOf(todayBoundary,t.toInstant().toEpochMilli());ui.lineItem(c,"Next schedule change","${t.toLocalDate().format(DateTimeFormatter.ofPattern("EEE d MMM"))}, ${stamp(t.toLocalTime())} · ${label(r)}",{navigate("rules")})}
        val wins=listOf(week.values.sum()>=60_000,week.values.count{it>=60_000}>=3,enabledRules.isNotEmpty()).count{it}
        ui.lineItem(c,"Study badges","$wins / 3 earned from your actual record.",{badges(week,rules)})
        return ui.scroll(c)
    }

    private fun ruleSummary(r:Rule):String{
        if(r.mode !in setOf("BLOCK","LIMIT","DELAY")&&ContentRules.choices(r.packageName).none{it.first==r.mode})
            return "Unavailable in this build · tap to manage"
        val type=when(r.mode){"BLOCK"->"Block";"LIMIT"->"Daily limit · ${r.minutes} min";"DELAY"->"Opening delay · ${r.delaySeconds} sec";"SHORTS"->"YouTube Shorts · experimental";else->ContentRules.choices(r.packageName).firstOrNull{it.first==r.mode}?.second?.plus(" · experimental")?:r.mode}
        val window=if(r.startMinute==r.endMinute)"all day" else "${stamp(r.startMinute)}–${stamp(r.endMinute)}"+(if(r.endMinute<r.startMinute)" (+1 day)" else "")
        return type+"\n"+humanDays(r.daysMask)+" · "+window+(if(r.duringFocus)" · Focus sessions only" else "")
    }
    private fun rulesPage():View{
        val c=ui.body();val rules=store.rules()
        title(c,"Boundaries","Rules.","Protect the apps and hours you choose.")
        val cover=ui.column();ui.material(cover,ui.lime,21,specular=.85f,grain=.50f);ui.pad(cover,14,13,14,12)
        val intro=ui.horizontal();intro.addView(ui.symbol("shield",ui.lime,ui.deep,42),LinearLayout.LayoutParams(ui.dp(42),ui.dp(42)))
        val note=ui.column();ui.pad(note,11,0,0,0);note.addView(ui.text("Distraction shield",20,ui.deep,750));ui.gap(note,3);note.addView(ui.text("${rules.count{it.enabled}} enabled · ${store.interventionCountToday()} stops today",14,ui.deep,500));intro.addView(note,LinearLayout.LayoutParams(0,-2,1f));cover.addView(intro);ui.gap(cover,10)
        val add=ui.action("Add an app rule"){appPicker()};ui.ripple(add,ui.skinAction,if(ui.style=="paper"||ui.style=="koi")30 else ui.skinRound);add.setTextColor(ui.skinActionInk);cover.addView(add);c.addView(cover)
        if(rules.isEmpty()){
            ui.section(c,"Try a starting point")
            val examples=listOf(Triple("Pause before opening","A few seconds to rethink the tap.","DELAY"),Triple("Set a daily budget","Choose how many minutes an app gets.","LIMIT"))
            examples.forEach{(name,hint,mode)->ui.lineItem(c,name,hint,{appPicker(mode)},"+") }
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
            visible.subList(start,minOf(start+15,visible.size)).forEach{r->ui.lineItem(c,label(r)+(if(!r.enabled)" · Off" else ""),ruleSummary(r),{ruleEditor(r.packageName,label(r),r)})}
        }
        val h=health()
        if(h.first!="Connected"){ui.section(c,"Protection");ui.lineItem(c,h.first,h.second,{navigate("settings")})}
        ui.lineItem(c,"What can I limit?","Apps, schedules and experimental content filters.",{
            notice("Rule coverage","Block a whole app, add an opening delay, or set a daily Android usage budget. Rules can follow weekdays, a time window or active focus sessions. Some system apps are always excluded.\n\nExperimental controls depend on app version and visible controls. Choose a supported app to see its filters. Site and creator rules ask for additional consent. Editing, ambiguous windows and unknown layouts stay available.")
        })
        return ui.scroll(c)
    }
    private data class AppChoice(val pkg:String,val label:String)
    private fun appPicker(initialMode:String="BLOCK"){
        val box=ui.column();ui.pad(box,19,4,19,0)
        val search=EditText(this).apply{isSingleLine=true;hint="Search app or package";contentDescription="Search selectable apps";setTextSize(16f);minHeight=ui.dp(48)}
        box.addView(search)
        val status=ui.text("Loading installed apps…",14,ui.muted);ui.pad(status,0,8,0,8);box.addView(status)
        val list=ListView(this);list.isTextFilterEnabled=false
        box.addView(list,LinearLayout.LayoutParams(-1,ui.dp(280)))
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
        list.setOnItemClickListener{_,_,pos,_->val picked=shown.getOrNull(pos)?:return@setOnItemClickListener;d.dismiss();ruleEditor(picked.pkg,picked.label,null,initialMode)}
        box.isFocusableInTouchMode=true;box.requestFocus();d.show()
        workers.execute{
            val result=runCatching{
                val excluded=GuardEligibility.protectedRoles(this)?:error("Can't verify protected apps")
                val otherImes=runCatching{getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.map{it.packageName}.orEmpty()}.getOrDefault(emptyList())
                val exclude=excluded+otherImes;val pm=packageManager
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).asSequence().filter{it.activityInfo!=null}.mapNotNull{info->
                    val pkg=info.activityInfo.packageName
                    val ai=info.activityInfo.applicationInfo
                    if(!GuardEligibility.allowed(ai,packageName,exclude))null else AppChoice(pkg,runCatching{info.loadLabel(pm).toString()}.getOrDefault(pkg))
                }.distinctBy{it.pkg}.sortedWith(compareBy<AppChoice>{it.label.lowercase(Locale.getDefault())}.thenBy{it.pkg}).toList()
            }
            runOnUiThread{if(!isDestroyed&&!isFinishing&&d.isShowing){result.onSuccess{options=it;loaded=true;filter()}.onFailure{status.text="App list unavailable. Close and try again."}}}
        }
    }
    private fun confirmRuleDeletion(rule:Rule,onSuccess:()->Unit,onFailure:()->Unit){
        AlertDialog.Builder(this).setTitle("Delete this rule?").setMessage("Other rules for ${label(rule)} will not change.")
            .setNegativeButton("Keep",null).setPositiveButton("Delete"){_,_->
                runCatching{store.deleteRule(rule.id)}.onSuccess{onSuccess()}.onFailure{onFailure()}
            }.show()
    }
    private fun ruleEditor(pkg:String,name:String,r:Rule?,initialMode:String="BLOCK"){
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
        val number=EditText(this).apply{inputType=InputType.TYPE_CLASS_NUMBER;minHeight=ui.dp(48);isSingleLine=true}
        val numberLabel=ui.text("",14,ui.ink,600);body.addView(numberLabel);body.addView(number)
        val targets=EditText(this).apply{
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters=arrayOf(android.text.InputFilter.LengthFilter(512))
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
            val web=mode in ContentRules.websites
            val field=mode in ContentRules.fields
            targets.visibility=if(field)View.VISIBLE else View.GONE
            targets.hint=if(web)"example.org, school.edu" else "@creator, @teacher"
            consent.visibility=if(field&&!disablingSavedField())View.VISIBLE else View.GONE;consent.isChecked=false
            consent.text=if(web)"Allow local comparison of the visible address bar for this rule" else "Allow local comparison of the visible creator handle for this rule"
            detail.text=when(mode){
                in ContentRules.fields-> (if(web)"Enter up to 20 domains, including subdomains automatically. " else "Enter up to 20 exact @handles. ")+
                    (if(mode.endsWith("_ALLOW"))"Only listed matches are allowed when recognized. Active study lists combine. " else "Listed matches trigger a pause. ")+
                    "Separate entries with commas. Only your list is saved. Unknown layouts stay open."
                "CLIPS","YT_HOME"->"Checks visible control IDs. Unsupported layouts stay open. Compatibility is unverified."
                "LIMIT"->if(UsageReader.hasAccess(this))"Uses Android's daily usage estimate." else "Needs Usage Access in Settings. With access off, this rule cannot enforce the budget."
                "DELAY"->"Adds a deliberate pause before opening the selected app."
                "SHORTS"->"Only recognized Shorts player screens trigger this rule. Unsupported layouts are allowed. Compatibility with your installed YouTube version is unverified."
                else->"Intervenes when this app opens during the times you select."
            }
        }
        modeChange(spin.selectedItemPosition.coerceAtLeast(0))
        spin.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){modeChange(i)}
            override fun onNothingSelected(p:AdapterView<*>?){}
        }
        ui.section(body,"When it applies")
        fun check(label:String,value:Boolean)=CheckBox(this).apply{text=label;isChecked=value;minHeight=ui.dp(48);textSize=15f}
        val focus=check("Only during a focus session",r?.duringFocus?:false);body.addView(focus)
        val custom=check("Set a daily time window",r!=null&&r.startMinute!=r.endMinute);body.addView(custom)
        var start=r?.startMinute?:540;var end=r?.endMinute?:1020
        val times=ui.column()
        fun timeButton(isStart:Boolean):Button{
            lateinit var button:Button
            button=ui.action((if(isStart)"From  " else "Until  ")+stamp(if(isStart)start else end),false){
                val current=if(isStart)start else end
                TimePickerDialog(this,{_,h,m->if(isStart)start=h*60+m else end=h*60+m;button.text=(if(isStart)"From  " else "Until  ")+stamp(if(isStart)start else end)},current/60,current%60,android.text.format.DateFormat.is24HourFormat(this)).show()
            }
            return button
        }
        times.addView(timeButton(true));ui.gap(times,4);times.addView(timeButton(false));ui.gap(times,5)
        times.addView(ui.text("An end earlier than the start continues past midnight.",13,ui.muted))
        body.addView(times);times.visibility=if(custom.isChecked)View.VISIBLE else View.GONE
        custom.setOnCheckedChangeListener{_,v->times.visibility=if(v)View.VISIBLE else View.GONE}
        var days=r?.daysMask?:127
        val dayButton=ui.action("Days · "+humanDays(days),false){}
        dayButton.setOnClickListener{
            var draft=days
            val dd=AlertDialog.Builder(this).setTitle("Active days").setMultiChoiceItems(arrayOf("Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"),BooleanArray(7){days and (1 shl it)!=0}){_,i,isOn->draft=if(isOn)draft or (1 shl i) else draft and (1 shl i).inv()}
                .setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create()
            dd.show();dd.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{if(draft==0)toast("Choose at least one day.")else{days=draft;dayButton.text="Days · "+humanDays(days);dd.dismiss()}}
        };ui.gap(body,8);body.addView(dayButton)
        body.addView(ruleEnabled)
        val issue=ui.text("",14,ui.warm);issue.accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE;body.addView(issue)
        body.isFocusableInTouchMode=true;body.requestFocus()
        val scroll=ui.scroll(body)
        val b=AlertDialog.Builder(this).setTitle(if(r==null)"New rule" else "Edit rule").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null)
        if(r!=null)b.setNeutralButton("Delete",null)
        val d=b.create();d.show()
        if(r!=null)d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
            confirmRuleDeletion(r,{d.dismiss();ruleChanged()},{issue.text="Couldn't delete this rule."})
        }
        ruleEnabled.setOnCheckedChangeListener{_,_->
            val turnOff=disablingSavedField()
            d.getButton(AlertDialog.BUTTON_POSITIVE).text=if(turnOff)"Turn off rule" else "Save"
            issue.text=if(turnOff)"Only this rule will turn off. Its saved settings stay unchanged; other edits are not applied." else ""
            consent.error=null;consent.isChecked=false
            val field=modes[spin.selectedItemPosition].first in ContentRules.fields
            consent.visibility=if(field&&!turnOff)View.VISIBLE else View.GONE
        }
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(r!=null && disablingSavedField()){
                // Revoking this one rule never requires permission to inspect its target.
                // Copy the last saved version; do not silently apply unconfirmed field edits.
                runCatching{store.saveRule(r.copy(enabled=false))}
                    .onSuccess{d.dismiss();ruleChanged();toast("Rule turned off")}
                    .onFailure{issue.text="Couldn't turn off this rule."}
                return@setOnClickListener
            }
            val mode=modes[spin.selectedItemPosition].first
            val n=number.text.toString().toIntOrNull()
            if(mode=="LIMIT" && (n==null || n !in 1..1440)){number.error="Enter 1 to 1440 minutes";return@setOnClickListener}
            if(mode=="DELAY" && (n==null || n !in 1..3600)){number.error="Enter 1 to 3600 seconds";return@setOnClickListener}
            if(custom.isChecked&&start==end){issue.text="Use different start and end times, or turn off the window for all-day coverage.";scroll.post{scroll.fullScroll(View.FOCUS_DOWN)};return@setOnClickListener}
            if(mode in ContentRules.fields && !consent.isChecked){
                consent.error="Review this opt-in first";consent.requestFocus();return@setOnClickListener
            }
            val updated=Rule(id=r?.id?:0L,packageName=pkg,label=name.take(250),mode=mode,minutes=if(mode=="LIMIT")n!! else r?.minutes?:30,delaySeconds=if(mode=="DELAY")n!! else r?.delaySeconds?:10,startMinute=if(custom.isChecked)start else 0,endMinute=if(custom.isChecked)end else 0,daysMask=days,enabled=ruleEnabled.isChecked,duringFocus=focus.isChecked,target=if(mode in ContentRules.fields)targets.text.toString().trim() else "")
            if(mode in ContentRules.fields&&!ContentRules.valid(updated)){
                targets.error="Use comma-separated domains or @handles as shown, up to 20 entries.";targets.requestFocus();return@setOnClickListener
            }
            runCatching{store.saveRule(updated)}.onSuccess{d.dismiss();ruleChanged();toast("Rule saved")}.onFailure{issue.text=it.message?.take(120)?:"Couldn't save this rule.";scroll.post{scroll.fullScroll(View.FOCUS_DOWN)}}
        }
    }
    private fun ruleChanged(){Platform.updateSurfaces(this);refresh()}
    private fun notice(title:String,text:String){AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK",null).show()}
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private fun setPrefs(block:SharedPreferences.Editor.()->Unit){store.prefs.edit().apply(block).apply();Platform.updateSurfaces(this)}
    private fun disclosure(){
        AlertDialog.Builder(this).setTitle("Allow app protection?").setMessage("If you opt in, Android Accessibility lets Student Focus detect which app is open and show a pause on apps you select. Optional video rules check visible controls. Site and creator rules require separate opt-in to compare the visible address bar or creator handle. Viewed addresses, messages and handles are never logged.\n\nRules and stop counts stay on this device. You can pause protection here or turn off the service at any time in Android Settings. The timer does not need this permission.").setNegativeButton("Not now",null).setPositiveButton("Agree & continue"){_,_->
            setPrefs{putBoolean("consented",true);putBoolean("protection_enabled",true);putLong("pause_until_wall",0L)}
            if(!Platform.openAccessibilitySettings(this))notice("Open Android Settings","Open Accessibility → installed apps/services → Student Focus. You can also leave it off and use the timer.")
            refresh()
        }.show()
    }
    private fun appearanceChanged(style:String=ui.style,dark:Boolean=ui.dark){
        val id=UiKit.validateStyle(style)
        if(id==ui.style&&dark==ui.dark)return
        store.prefs.edit().putString(UiKit.THEME_KEY,id).putBoolean("dark",dark).apply()
        Platform.updateSurfaces(this)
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
            row.setOnClickListener{d.dismiss();appearanceChanged(id,ui.dark)}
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

    private fun settingsPage():View{
        val c=ui.body();title(c,"Your space","Settings.")
        val themePanel=ui.horizontal();ui.material(themePanel,if(ui.dark)ui.soft else ui.peach,18,specular=.72f,grain=.50f);ui.pad(themePanel,12,8)
        val themeInk=if(ui.dark)ui.ink else ui.deep
        themePanel.addView(ui.symbol("moon",ui.peach,ui.deep,38),LinearLayout.LayoutParams(ui.dp(38),ui.dp(38)))
        val themeWords=ui.column();ui.pad(themeWords,9,0,5,0);themeWords.addView(ui.text(ui.skinName,17,themeInk,700));ui.gap(themeWords,1);themeWords.addView(ui.text(if(ui.dark)"Midnight" else "Daylight",13,themeInk));themePanel.addView(themeWords,LinearLayout.LayoutParams(0,-2,1f))
        val toggle=Switch(this);toggle.isChecked=ui.dark;toggle.minWidth=ui.dp(48);toggle.minHeight=ui.dp(48);toggle.contentDescription="Midnight theme";toggle.setOnCheckedChangeListener{_,on->appearanceChanged(dark=on)};themePanel.addView(toggle)
        c.addView(themePanel);ui.gap(c,7)
        ui.lineItem(c,"Choose a visual theme",ui.skinName+" · 6 distinct styles",{themePicker()})
        fun option(label:String,detail:String,key:String){
            val row=ui.horizontal();ui.pad(row,10,10);ui.material(row,ui.surface,ui.skinRound,ui.line)
            val words=ui.column();words.addView(ui.text(label,16,ui.ink,670));ui.gap(words,4)
            words.addView(ui.text(detail,13,ui.muted));row.addView(words,LinearLayout.LayoutParams(0,-2,1f))
            val toggle=Switch(this);toggle.contentDescription=label;toggle.minimumHeight=ui.dp(48)
            toggle.isChecked=store.prefs.getBoolean(key,false)
            toggle.setOnCheckedChangeListener{_,on->
                store.prefs.edit().putBoolean(key,on).apply()
                if(key=="economy"){SceneCache.trim();recreate()}
            }
            row.addView(toggle);c.addView(row);ui.gap(c,7)
        }
        option("Light rendering","Smaller illustrations and less motion. Also automatic on low-RAM devices and when opened in Battery Saver.","economy")
        option("Pause before stopping","Take ten seconds to reconsider pausing or ending a timer. You can always stop immediately.","reflect")
        option("Strict focus","During active study, pausing or ending a study timer, or pausing app protection, adds a ten-second reflection. Home, immediate stop and Android recovery stay available.","strict_focus")
        ui.lineItem(c,"Quiet notifications",NotificationFocus.settingsSummary(this),{
            NotificationFocus.showControls(this) { refresh() }
        })
        val h=health();ui.section(c,"App protection")
        ui.lineItem(c,"Protection · "+h.first,h.second)
        if(!consented())c.addView(ui.action("Set up app protection"){disclosure()}) else{
            ui.lineItem(c,if(enabled())"Turn protection off" else "Turn protection on",if(enabled())"Stop enforcing all rules. This does not revoke Android access." else "Enable your saved rules when the Android service is connected.",{
                setPrefs{putBoolean("protection_enabled",!enabled());putLong("pause_until_wall",0L)};refresh()
            })
            if(enabled()&&Platform.isAccessibilityEnabled(this)){
                val paused=pauseUntil()>System.currentTimeMillis()
                ui.lineItem(c,if(paused)"Resume now" else "Pause for 15 minutes",if(paused)"Continue enforcing enabled rules." else "Temporarily suspend all interventions.",{
                    setPrefs{putLong("pause_until_wall",if(paused)0L else System.currentTimeMillis()+15*60*1000L)};refresh()
                })
            }
            ui.lineItem(c,"Accessibility settings",if(Platform.isAccessibilityEnabled(this))"Permission enabled in Android. You can revoke it here." else "Permission not enabled in Android.",{if(!Platform.openAccessibilitySettings(this))notice("Settings unavailable","Open Android Settings → Accessibility → installed apps/services.")})
        }
        val usage=UsageReader.hasAccess(this)
        ui.lineItem(c,"Usage Access · "+(if(usage)"On" else "Off"),"Optional for daily budgets and app-use insights. Android's totals are estimates.",{
            AlertDialog.Builder(this).setTitle("View Android usage totals?").setMessage("Student Focus uses Android's app usage history to calculate daily limits and show app totals locally. You can decline or revoke this without losing the timer.").setNegativeButton("Cancel",null).setPositiveButton("Open settings"){_,_->if(!Platform.openUsageSettings(this))notice("Settings unavailable","Open Android Settings → Special app access → Usage access.")}.show()
        })
        ui.section(c,"Uninstall protection")
        val admin=Platform.isAdmin(this)
        ui.lineItem(c,"Device Admin · "+if(admin)"On" else "Off",if(admin)"Remove admin access here or in Android settings before uninstalling." else "Adds an extra Android confirmation step before uninstalling. It doesn't keep Accessibility on or change your launcher.",{
            AlertDialog.Builder(this).setTitle(if(admin)"Remove admin access?" else "Optional Device Admin")
                .setMessage(if(admin)"App rules and local data stay as they are. When Android finishes deactivation, you can uninstall this app normally." else "Android will ask you to activate Student Focus as an administrator. This adds uninstall friction, not an unbreakable lock. We do not use admin to wipe data, lock the screen or change your home screen. You can deactivate it in Settings.")
                .setNegativeButton("Cancel",null).setPositiveButton(if(admin)"Deactivate" else "Continue to Android"){_,_->
                    val ok=if(admin)Platform.removeAdmin(this) else Platform.setupAdmin(this)
                    if(!ok)toast("Couldn't open this admin action. Use Android's Device admin apps screen.")
                    refresh();if(admin&&ok){toast("Deactivation requested");main.postDelayed(repaint,650)}
                }.show()
        })
        ui.section(c,"Make it yours")
        ui.lineItem(c,"Timer shortcuts","Add the Focus timer widget from your launcher, or its tile from the Quick Settings editor. Both open the timer without starting a session.")
        if(!packageName.endsWith(".lab")){
        ui.section(c,"Updates")
        val updateRow=ui.horizontal();ui.material(updateRow,ui.surface,ui.skinRound,ui.line);ui.pad(updateRow,11,8)
        val updateText=ui.column();updateText.addView(ui.text("Check on app open",16,ui.ink,650));ui.gap(updateText,3)
        updateText.addView(ui.text("Optional GitHub request, at most once a day. No background polling or automatic installs.",13,ui.muted))
        updateRow.addView(updateText,LinearLayout.LayoutParams(0,-2,1f))
        val updateToggle=Switch(this);updateToggle.isChecked=store.prefs.getBoolean(UpdateChecker.OPT_IN,false);updateToggle.minWidth=ui.dp(48);updateToggle.minHeight=ui.dp(48);updateToggle.contentDescription="Automatic update checks"
        updateToggle.setOnCheckedChangeListener{_,on->
            if(on){AlertDialog.Builder(this).setTitle("Enable optional update checks?").setMessage("Student Focus will request the public release information from GitHub when you open the app, at most once per day. GitHub receives a normal internet request. No study data is uploaded and nothing installs automatically.").setNegativeButton("Cancel"){_,_->updateToggle.isChecked=false}.setPositiveButton("Enable"){_,_->store.prefs.edit().putBoolean(UpdateChecker.OPT_IN,true).apply()}.setOnCancelListener{updateToggle.isChecked=false}.show()}
            else store.prefs.edit().putBoolean(UpdateChecker.OPT_IN,false).apply()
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
    private fun resetDialog(){
        AlertDialog.Builder(this).setTitle("Erase your local data?").setMessage("All rules, timer sessions, plans, stops and local settings will be deleted. This can't be undone. Android's usage records and permission grants are separate. Protection will be switched off. Export your study records from Insights first if needed.")
            .setNegativeButton("Keep data",null).setPositiveButton("Erase local data"){_,_->
                runCatching{
                    val quietStopped=NotificationFocus.stopForReset(this)
                    setPrefs{putBoolean("consented",false);putBoolean("protection_enabled",false);putLong("pause_until_wall",0L)}
                    SessionStore.clearAll(this);store.clearRules();store.clearInterventions()
                    store.prefs.edit().clear().putBoolean("consented",false).putBoolean("protection_enabled",false).apply()
                    GuardService.refresh();Platform.updateSurfaces(this)
                    toast(if(quietStopped)"Local data erased. Android permissions can be revoked in Settings." else "Local study data erased. Check Android Modes to stop any remaining Student Focus Quiet rule.");recreate()
                }.onFailure{notice("Reset incomplete","Some local data could not be removed. Check your rules and history, then try again.")}
            }.show()
    }
}
