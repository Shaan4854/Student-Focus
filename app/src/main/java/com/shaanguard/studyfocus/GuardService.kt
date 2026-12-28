package com.shaanguard.studyfocus

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent as Event
import android.view.accessibility.AccessibilityWindowInfo as Win
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Local and revocable. No injected actions, foreground-service loop, text events,
 * activity launch in the background, or storage of accessibility data. A guard is only drawn if
 * the visible application window still belongs to the selected app. On uncertainty, fail open.
 */
class GuardService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    companion object {
        @Volatile var connected = false
            private set
        @Volatile private var current: GuardService? = null
        @JvmStatic fun refresh() { current?.let { s -> s.main.post { if (current === s) s.reload() } } }
        private const val BASE = Event.TYPE_WINDOW_STATE_CHANGED or Event.TYPE_WINDOWS_CHANGED
        private const val CONTENT = Event.TYPE_WINDOW_CONTENT_CHANGED
    }
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val store by lazy { FocusStore.get(this) }
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var byPkg = emptyMap<String,List<Rule>>()
    private var observed: String? = null
    private var epoch = 0L
    private var loadId = 0L
    private var usageDay: LocalDate? = null
    private var usageAttempt = false
    private var usageMs: Long? = null
    private var sampledAt = 0L
    private var nextScheduleAt: Long? = null
    private val delayStarts = mutableMapOf<Long,Long>()
    private var view: View? = null
    private var showing: String? = null
    private var viewRect = Rect()
    private var granularListening = false
    private var examinerPending = false
    private var receiverRegistered = false
    private var watchingOps = false
    private val check = Runnable { evaluate() }
    private val inspect = Runnable { examinerPending = false; evaluate() }
    private val opsListener = AppOpsManager.OnOpChangedListener { _, pkg ->
        if (pkg == packageName) main.post { if (current === this) { invalidateUsage(); evaluate() } }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) forget()
            else { invalidateUsage(); nextScheduleAt = null; if (observed == null) discover() else evaluate() }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = this; connected = true
        healthChanged()
        store.prefs.registerOnSharedPreferenceChangeListener(this)
        if (!receiverRegistered) {
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_DATE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            receiverRegistered = runCatching {
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED)
                else @Suppress("DEPRECATION") registerReceiver(receiver,f)
            }.isSuccess
        }
        if (!watchingOps) watchingOps = runCatching {
            getSystemService(AppOpsManager::class.java).startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS,packageName,opsListener)
        }.isSuccess
        reload()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (current !== this) return
        when (key) {
            null, "rules_revision" -> reload()
            "consented","protection_enabled","pause_until_wall","session_seq" -> {
                if (!allowed()) forget() else if (observed != null) evaluate() else discover()
            }
        }
    }

    private fun allowed() = connected && current === this &&
        store.prefs.getBoolean("consented",false) && store.prefs.getBoolean("protection_enabled",false)
    private fun interactive() = getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun reload() {
        val serial = ++loadId
        forget(); byPkg = emptyMap()
        if (worker.isShutdown) return
        worker.execute {
            val next = runCatching { store.rules().filter { it.enabled && (it.mode in setOf("BLOCK","LIMIT","DELAY","SHORTS") || (it.mode in ContentRules.types && ContentRules.valid(it))) }
                .groupBy { it.packageName } }.getOrDefault(emptyMap())
            main.post { if (current === this && loadId == serial) { byPkg = next; discover() } }
        }
    }

    /** Root package metadata only; no node contents are read here. */
    private fun discover() {
        if (!allowed() || byPkg.isEmpty() || !interactive()) { forget(); return }
        val pkg = runCatching {
            val n = rootInActiveWindow ?: return@runCatching null
            try { n.packageName?.toString() } finally { @Suppress("DEPRECATION") n.recycle() }
        }.getOrNull()
        enter(pkg)
    }

    private fun enter(pkg: String?) {
        if (pkg == null || byPkg[pkg].isNullOrEmpty()) { forget(); return }
        if (observed != pkg) {
            forget()
            if (!eligible(pkg)) return
            observed = pkg
        }
        evaluate()
    }

    private fun eligible(pkg: String): Boolean = try {
        val excluded = GuardEligibility.protectedRoles(this)
        GuardEligibility.allowed(packageManager.getApplicationInfo(pkg,0),packageName,excluded)
    } catch (_: Exception) { false }

    override fun onAccessibilityEvent(event: Event?) {
        if (byPkg.isEmpty()) return
        if (!allowed() || !interactive()) { forget(); return }
        val e = event ?: run { forget(); return }
        val pkg = e.packageName?.toString()
        when (e.eventType) {
            Event.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg == packageName && observed != null) evaluate()
                else enter(pkg)
            }
            Event.TYPE_WINDOWS_CHANGED -> if (observed != null) evaluate() else if (pkg in byPkg) enter(pkg)
                else if (Build.VERSION.SDK_INT < 28 || e.windowChanges == 0 || e.windowChanges and
                    (Event.WINDOWS_CHANGE_ADDED or Event.WINDOWS_CHANGE_REMOVED or Event.WINDOWS_CHANGE_ACTIVE or
                     Event.WINDOWS_CHANGE_FOCUSED) != 0) discover()
            CONTENT -> if (granularListening && observed != null && pkg == observed && !examinerPending) {
                examinerPending = true; main.postDelayed(inspect,if(getSystemService(PowerManager::class.java).isPowerSaveMode) 450L else 200L)
            }
        }
    }

    private fun listenGranular(enable: Boolean) {
        if (granularListening == enable) return
        granularListening = enable
        if (!enable) { main.removeCallbacks(inspect); examinerPending = false }
        val info = serviceInfo ?: return
        val types = BASE or (if (enable) CONTENT else 0)
        if (info.eventTypes != types) runCatching { info.eventTypes = types; serviceInfo = info }
    }

    private fun invalidateUsage() {
        epoch++; usageDay = null; usageAttempt = false; usageMs = null; sampledAt = 0L
    }
    private fun forget() {
        observed = null
        invalidateUsage(); nextScheduleAt = null; delayStarts.clear(); main.removeCallbacks(check); listenGranular(false); dismiss()
    }

    private data class WindowProof(val rect: Rect, val content: GranularClassifier.Match)

    /** Accessibility overlays are not app windows. Do not paint on keyboards, dialogs, other
     * apps, split-screen or PiP. Bound the surface to the app rect, keeping system controls free. */
    private fun proof(pkg: String, checks: List<Rule>): WindowProof? {
        val ws = windows ?: return null
        try {
            if (ws.size > 18) return null
            if (ws.any { w ->
                    if (w.type != Win.TYPE_ACCESSIBILITY_OVERLAY || (!w.isActive && !w.isFocused)) false else {
                        val n = w.root
                        if (n == null) true else try { n.packageName?.toString() != packageName }
                        finally { @Suppress("DEPRECATION") n.recycle() }
                    }
                }) return null
            if (ws.any { it.type == Win.TYPE_INPUT_METHOD || (it.type != Win.TYPE_APPLICATION &&
                    it.type != Win.TYPE_ACCESSIBILITY_OVERLAY && (it.isActive || it.isFocused)) }) return null
            val apps = ws.filter { it.type == Win.TYPE_APPLICATION }
            if (apps.size != 1) return null
            val w = apps.single()
            if (!GuardEdges.candidate(apps.size,w.isFocused,w.isInPictureInPictureMode)) return null
            val root = w.root ?: return null
            try {
                if (!GuardEdges.sameWindow(root.packageName?.toString(),pkg)) return null
                val r = Rect(); w.getBoundsInScreen(r)
                val rr = Rect(); root.getBoundsInScreen(rr)
                if (!r.intersect(rr) || r.width() < dp(160) || r.height() < dp(180)) return null
                val content = if(checks.isEmpty()) GranularClassifier.Match() else GranularClassifier.classify(root,r,pkg,checks)
                // Edge-to-edge apps can report a rect under system bars. Never place our window
                // over shade, nav or back-gesture edges, even when those bars are immersive.
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
                var left = dp(14); var right = dp(14); var top = dp(32); var bottom = dp(48)
                if (Build.VERSION.SDK_INT >= 30) {
                    val inset = runCatching { wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                        android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()
                    ) }.getOrNull()
                    if (inset != null) {
                        left=maxOf(left,inset.left); right=maxOf(right,inset.right)
                        top=maxOf(top,inset.top); bottom=maxOf(bottom,inset.bottom)
                    }
                } else if (dm.widthPixels > dm.heightPixels) { left = dp(48); right = dp(48) }
                if (!r.intersect(left,top,dm.widthPixels-right,dm.heightPixels-bottom) ||
                    r.width() < dp(160) || r.height() < dp(180)) return null
                return WindowProof(r,content)
            } finally { @Suppress("DEPRECATION") root.recycle() }
        } finally { @Suppress("DEPRECATION") ws.forEach { it.recycle() } }
    }

    private fun evaluate() {
        main.removeCallbacks(check)
        val pkg = observed ?: return
        if (!allowed() || !interactive()) { forget(); return }
        try {
            val all = byPkg[pkg].orEmpty()
            val now = ZonedDateTime.now()
            val wall = now.toInstant().toEpochMilli()
            val nowMono = SystemClock.elapsedRealtime()
            val paused = GuardEdges.pauseLeft(store.prefs.getLong("pause_until_wall",0L),wall)
            if (paused > 0) {
                dismiss(); listenGranular(false); delayStarts.clear()
                main.postDelayed(check,paused.coerceAtMost(86_400_000L)); return
            }
            val focusScoped = all.any { it.duringFocus }
            // One coherent sample for work/break eligibility AND its deadline.
            val focus = if (focusScoped) SessionStore.snapshot(this) else null
            val focusActive = focus != null && !focus.paused && !focus.phase.rest
            val active = all.filter { Rules.active(it,now,focusActive) }
            // A whole-app block needs no content lookup. No per-rule traversal.
            val shorts = pkg == GranularClassifier.YOUTUBE && active.any { it.mode == "SHORTS" }
            val checks = if(active.any{it.mode=="BLOCK"})emptyList() else active.filter {
                (shorts && it.mode=="SHORTS") || it.mode in ContentRules.types
            }
            val granular=checks.isNotEmpty()
            val window = proof(pkg,checks)
            if (window == null) { forget(); return }
            listenGranular(granular)
            var next = Long.MAX_VALUE
            fun boundary(delta: Long) { if (delta > 0) next = minOf(next,delta) }
            if (nextScheduleAt == null || nextScheduleAt!! <= wall) {
                nextScheduleAt = all.mapNotNull { Rules.nextBoundary(it,now)?.toInstant()?.toEpochMilli() }.minOrNull() ?: Long.MAX_VALUE
            }
            if (nextScheduleAt != Long.MAX_VALUE) boundary(nextScheduleAt!! - wall)
            if (focus != null && !focus.paused) boundary(focus.phase.remaining.coerceAtLeast(1L))
            val delayIds = active.filter { it.mode == "DELAY" }.map { it.id }.toSet()
            delayStarts.keys.retainAll(delayIds)
            val used = if (active.any { it.mode == "LIMIT" }) {
                boundary(now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli() - wall)
                usage(pkg,now.toLocalDate(), nowMono)
            } else null
            var selected: Rule? = null
            for (rule in active.sortedBy { when (it.mode) { "BLOCK" -> 0; "LIMIT" -> 1; "DELAY" -> 3; else -> 2 } }) {
                val shouldShow = when (rule.mode) {
                    "BLOCK" -> true
                    "LIMIT" -> GuardEdges.limitLeft(rule.minutes,used)?.let { left -> boundary(left); left <= 0 } ?: false
                    "SHORTS","CLIPS" -> granular && window.content.clip
                    "YT_HOME" -> window.content.home
                    in ContentRules.fields -> rule.id == window.content.rule
                    "DELAY" -> {
                        val start = delayStarts.getOrPut(rule.id) { nowMono }
                        val left = GuardEdges.delayLeft(rule.delaySeconds,start,nowMono); boundary(left); left > 0
                    }
                    else -> false
                }
                if (shouldShow && selected == null) selected = rule
            }
            val spent = (SystemClock.elapsedRealtime() - nowMono).coerceAtLeast(0L)
            if (next != Long.MAX_VALUE && spent >= next) {
                // The phase/schedule/limit changed while proving the window: never paint stale policy.
                dismiss(); main.postDelayed(check,1L); return
            }
            if (selected == null) dismiss() else show(pkg,selected,window.rect)
            if (next != Long.MAX_VALUE) main.postDelayed(check,
                (next - (SystemClock.elapsedRealtime() - nowMono)).coerceAtLeast(1L))
        } catch (_: Exception) { forget() }
    }

    private fun usage(pkg: String, date: LocalDate, now: Long): Long? {
        if (usageDay != date) { invalidateUsage(); usageDay = date }
        if (!usageAttempt) {
            usageAttempt = true
            val serial = epoch
            worker.execute {
                val at = SystemClock.elapsedRealtime()
                val v = runCatching { UsageReader.usedTodayMs(this,pkg) }.getOrNull()
                main.post {
                    if (current === this && observed == pkg && epoch == serial) {
                        sampledAt = at; usageMs = v; evaluate()
                    }
                }
            }
        }
        // Only extrapolate while every observed window change still proves a single focused app.
        return usageMs?.let { it + (now - sampledAt).coerceAtLeast(0L) }
    }

    private fun dp(n:Int): Int = (n * resources.displayMetrics.density + .5f).toInt()
    private fun bg(color:Int,r:Int):GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun show(pkg: String, rule: Rule, rect: Rect) {
        val id = "$pkg:${rule.id}:${rule.mode}"
        if (showing == id && rect == viewRect && view?.isAttachedToWindow == true) return
        dismiss()
        val palette = UiKit(this, store.prefs.getBoolean("dark", false))
        val ink = palette.ink; val paper = palette.paper
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(28),dp(28),dp(28),dp(28))
        }
        fun label(s:String,size:Float,bold:Boolean) {
            panel.addView(TextView(this).apply {
                text=s; textSize=size; setTextColor(ink)
                if (bold) setTypeface(Typeface.DEFAULT,Typeface.BOLD)
                setPadding(0,0,0,dp(if (size > 25f) 10 else 14))
            })
        }
        fun button(title:String,primary:Boolean,act:()->Unit) {
            panel.addView(Button(this).apply {
                text = title; isAllCaps=false; textSize=16f; minHeight=dp(52)
                // Every skin uses the same recovery controls. Pick a readable foreground for
                // saturated accents, including yellow/lime in either appearance.
                val fill = if (primary) palette.skinAction else palette.soft
                val preferred = if (primary) palette.skinActionInk else ink
                fun ratio(fg: Int): Double {
                    val a = Color.luminance(fill).toDouble()
                    val b = Color.luminance(fg).toDouble()
                    return (maxOf(a,b)+0.05)/(minOf(a,b)+0.05)
                }
                val fg = if (ratio(preferred) >= 4.5) preferred
                    else if (ratio(Color.WHITE) >= ratio(Color.BLACK)) Color.WHITE else Color.BLACK
                setTextColor(fg)
                background=bg(fill,palette.skinRound.coerceIn(10,24))
                stateListAnimator=null
                setOnClickListener { act() }
            },LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
        }
        label("${palette.skinName.uppercase(Locale.ROOT)}  /  INTENTIONAL PAUSE",13f,true)
        label(when(rule.mode) {
            "LIMIT" -> "Your daily limit is up."; "SHORTS" -> "Pause before the next Short."
            "DELAY" -> "Take a breath."; else -> "You've set this time aside."
        },32f,true)
        val name = rule.label.ifBlank { "This app" }.take(90)
        label(when(rule.mode) {
            "DELAY" -> "$name will be available after your ${rule.delaySeconds}-second opening pause."
            "LIMIT" -> "$name has reached the ${rule.minutes}-minute limit you chose."
            "CLIPS" -> "Your short-video rule is on for $name."
            "YT_HOME" -> "Your YouTube Home rule is on."
            in ContentRules.websites -> "Your website rule is on for $name."
            in ContentRules.creators -> "Your YouTube creator rule is on."
            "SHORTS" -> "Your experimental Shorts rule is on. Other YouTube screens are not targeted by this rule."
            else -> "$name is on your focus list. You are always in control."
        },16f,false)
        button("Return to my home screen",true) {
            // Explicit button only. Use the standard home intent, never synthesize system input.
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(home); forget() } catch (_: Exception) { pause() }
        }
        button("Pause protection for 5 min",false) { pause() }
        val scroller=ScrollView(this).apply { isFillViewport=true; setBackgroundColor(paper); addView(panel) }
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val p=WindowManager.LayoutParams(rect.width(),rect.height(),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,PixelFormat.OPAQUE).apply {
            gravity=Gravity.TOP or Gravity.LEFT; x=rect.left; y=rect.top
            title="Study focus · voluntary pause"
        }
        wm.addView(scroller,p); view=scroller; showing=id; viewRect=Rect(rect)
        val recordGeneration = store.interventionGeneration()
        worker.execute { runCatching { store.recordIntervention(pkg,rule.mode,recordGeneration) } }
    }
    private fun pause() {
        store.prefs.edit().putLong("pause_until_wall",System.currentTimeMillis()+300_000L).apply()
        invalidateUsage(); dismiss(); evaluate()
    }
    private fun dismiss() {
        val old = view; view=null; showing=null; viewRect.setEmpty()
        if (old != null) {
            // Even if WM is traversing and synchronous detachment fails, immediately release touch.
            old.visibility = View.GONE
            if (runCatching { wm.removeViewImmediate(old) }.isFailure && old.isAttachedToWindow) {
                runCatching {
                    val p = old.layoutParams as WindowManager.LayoutParams
                    p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    wm.updateViewLayout(old,p)
                }
                // Only this old view; cannot detach a replacement panel.
                main.post { runCatching { if (old.isAttachedToWindow) wm.removeView(old) } }
            }
        }
    }
    override fun onInterrupt() { forget() }
    override fun onUnbind(intent: Intent?):Boolean { stopInternal(); return super.onUnbind(intent) }
    private fun stopInternal() {
        if (current === this) { current=null; connected=false; healthChanged() }
        store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        if(receiverRegistered) { runCatching { unregisterReceiver(receiver) }; receiverRegistered=false }
        if(watchingOps) { runCatching { getSystemService(AppOpsManager::class.java).stopWatchingMode(opsListener) }; watchingOps=false }
        forget(); main.removeCallbacksAndMessages(null)
    }
    private fun healthChanged() {
        store.prefs.edit().putLong("guard_health_changed",SystemClock.elapsedRealtimeNanos()).apply()
    }
    override fun onDestroy() { stopInternal(); worker.shutdownNow(); super.onDestroy() }
}

/** Shared picker/service safety floor. Resolve device roles once per picker snapshot and again
 * when enforcing a new app entry. Missing PackageManager evidence must fail open. */
object GuardEligibility {
    private val consumerSystem = setOf("com.google.android.youtube","com.android.chrome","com.google.android.apps.youtube.music")
    fun protectedRoles(c: Context): Set<String>? = try {
        val roles = mutableSetOf<String>()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        c.packageManager.queryIntentActivities(home,PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNullTo(roles) { it.activityInfo?.packageName }
        c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(roles::add)
        android.provider.Telephony.Sms.getDefaultSmsPackage(c)?.let(roles::add)
        Settings.Secure.getString(c.contentResolver,Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')?.let(roles::add)
        roles
    } catch (_: Exception) { null }
    fun allowed(ai: ApplicationInfo, own: String, excluded: Set<String>?): Boolean {
        val pkg = ai.packageName ?: return false
        if (excluded == null || Rules.isEssential(pkg,own) || pkg in excluded) return false
        val system = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        return ai.enabled && ai.uid % 100000 >= 10000 && (!system || pkg in consumerSystem)
    }
}
