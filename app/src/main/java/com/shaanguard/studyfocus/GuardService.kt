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
        /** Never turn a cached or background snapshot into a live-enforcement claim. */
        internal fun attachedInterventionRuleId(): Long? {
            if (Looper.myLooper() != Looper.getMainLooper() || !connected) return null
            val service = current ?: return null
            val overlay = service.view ?: return null
            return service.interventionRuleId?.takeIf { overlay.isAttachedToWindow &&
                overlay.visibility == View.VISIBLE && service.allowed() && service.interactive() && service.observed != null }
        }
        private const val BASE = Event.TYPE_WINDOW_STATE_CHANGED or Event.TYPE_WINDOWS_CHANGED
        private const val CONTENT = Event.TYPE_WINDOW_CONTENT_CHANGED
    }
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val store by lazy { FocusStore.get(this) }
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var byPkg = emptyMap<String,List<Rule>>()
    private var observed: String? = null
    private var loadId = 0L
    private var protectionToken = 0L
    private var interventionRuleId: Long? = null
    private val usageState = GuardUsageState()
    private var nextScheduleAt: Long? = null
    private val delayStarts = mutableMapOf<Long,Long>()
    private var view: View? = null
    private var pendingFirstDrawAt: Long? = null
    private var showing: String? = null
    private var showingStrictWork: StrictFocus.Work? = null
    private var reflectionUpdate: Runnable? = null
    private var viewRect = Rect()
    private var granularListening = false
    private var subscriptionKnown = false
    private var examinerPending = false
    // Voluntary grace for the YouTube Home surface only (including duplicate schedules).
    // All other modes remain active. Never an app-wide or persisted exception.
    private var youtubeHomeGraceUntil = 0L
    private var recovery: Runnable? = null
    private var recoveryTarget: String? = null
    private var recoverySignalDeadline = 0L
    private var recoveryExpiry: Runnable? = null
    private var receiverRegistered = false
    private var watchingOps = false
    private val check = Runnable { evaluate() }
    private val inspect = Runnable { examinerPending = false; evaluate(targetSignal = true) }
    private val opsListener = AppOpsManager.OnOpChangedListener { _, pkg ->
        if (pkg == packageName) main.post { if (current === this) { GuardDiagnosticProbe.clear(); invalidateUsage(); evaluate(); ProtectionRuntime.signal() } }
    }
    private val receiver: BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // A retired receiver may have been queued before unbind; it owns no new work.
            if (!connected || current?.receiver !== this) return
            if (intent?.action == Intent.ACTION_SCREEN_OFF) forget()
            else { invalidateUsage(); nextScheduleAt = null; if (observed == null) discover() else evaluate() }
            ProtectionRuntime.signal()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = this; connected = true
        GuardDiagnosticProbe.clear()
        protectionToken = ProtectionRuntime.connect()
        healthChanged()
        store.prefs.registerOnSharedPreferenceChangeListener(this)
        if (!receiverRegistered) {
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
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
            "consented","protection_enabled","pause_until_wall","session_seq",StrictFocus.PREF -> {
                if (key == "consented" || key == "protection_enabled") GuardDiagnosticProbe.clear()
                if (!allowed()) forget() else if (observed != null) evaluate() else discover()
                ProtectionRuntime.signal()
            }
        }
    }

    private fun allowed() = try {
        // These gates run before evaluation's main try block, including on wake
        // and events. Missing or failed Android/local evidence must clear, not crash.
        connected && current === this &&
            store.prefs.getBoolean("consented",false) && store.prefs.getBoolean("protection_enabled",false)
    } catch (_: RuntimeException) { false }
    private fun interactive() = try {
        getSystemService(PowerManager::class.java)?.isInteractive == true &&
            getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
    } catch (_: RuntimeException) { false }

    private fun reload() {
        GuardDiagnosticProbe.clear()
        val serial = ++loadId
        val revision = store.prefs.getLong(FocusStore.RULES_REVISION,0L)
        forget(); byPkg = emptyMap()
        ProtectionRuntime.loading(protectionToken,revision)
        if (worker.isShutdown) {
            ProtectionRuntime.loaded(protectionToken,revision,false)
            return
        }
        worker.execute {
            val next = runCatching { store.rules().filter { it.enabled && (it.mode in setOf("BLOCK","LIMIT","DELAY","SHORTS") || (it.mode in ContentRules.types && ContentRules.valid(it))) }
                .groupBy { it.packageName } }
            main.post { if (current === this && loadId == serial) {
                byPkg = next.getOrDefault(emptyMap())
                ProtectionRuntime.loaded(protectionToken,revision,next.isSuccess)
                discover()
            } }
        }
    }

    /** Root package metadata only; no node contents are read here. */
    private fun discover(allowRecovery: Boolean = true, skipPkg: String? = null,
                         preserveUnknownLease: Boolean = false): String? {
        if (!allowed() || byPkg.isEmpty() || !interactive()) { forget(); return null }
        val pkg = runCatching {
            val n = rootInActiveWindow ?: return@runCatching null
            try { n.packageName?.toString() } finally { @Suppress("DEPRECATION") n.recycle() }
        }.getOrNull()
        if (skipPkg != null && (pkg == null || pkg == skipPkg)) return null
        // An unrelated base window cue can arrive before the active root settles.
        // A null root does not prove departure: retain only the existing unexpired
        // one-shot lease, with the same callback/deadline and no further proof attempt.
        if (preserveUnknownLease && pkg == null && observed == null && granularListening &&
            recoveryTarget?.let { it in byPkg } == true &&
            SystemClock.elapsedRealtime() < recoverySignalDeadline) return null
        enter(pkg, allowRecovery)
        return pkg
    }

    private fun enter(pkg: String?, allowRecovery: Boolean = true, signalRetry: Boolean = false) {
        if (pkg == null || byPkg[pkg].isNullOrEmpty()) { forget(); return }
        if (observed != pkg) {
            forget()
            if (!eligible(pkg)) { GuardDiagnosticProbe.record(GuardProbeReason.INELIGIBLE,!signalRetry); return }
            observed = pkg
        }
        // Diagnose only configured entries/discovery, not the prior target when leaving it.
        if (signalRetry) evaluate(allowRecovery = false, targetSignal = true)
        else evaluate(allowRecovery, probeEntry = true)
    }

    private fun eligible(pkg: String): Boolean = try {
        val excluded = GuardEligibility.protectedRoles(this)
        GuardEligibility.allowed(packageManager.getApplicationInfo(pkg,0),packageName,excluded)
    } catch (_: Exception) { false }

    override fun onAccessibilityEvent(event: Event?) {
        if (byPkg.isEmpty()) return
        val e = event ?: run { forget(); return }
        val pkg = e.packageName?.toString()
        // Content/selected-item signals are globally delivered only while a granular target is watched.
        // Never read event text/source; ignore unrelated/burst events before
        // inspecting windows or consulting power/keyguard services. The queued evaluation
        // rechecks consent, lock state, package, rules and the currently focused window.
        if (e.eventType == CONTENT || e.eventType == Event.TYPE_VIEW_SELECTED) {
            // A prior, proven selective target may briefly lose window proof during
            // navigation. One exact-package event can re-try proof within a short
            // recovery lease. Consume the lease even if proof fails or is too late.
            if (granularListening && observed == null && pkg != null && pkg == recoveryTarget) {
                val timely = SystemClock.elapsedRealtime() < recoverySignalDeadline
                forget()
                if (timely && allowed() && interactive()) enter(pkg, allowRecovery = false, signalRetry = true)
                return
            }
            if (granularListening && observed != null && pkg == observed && !examinerPending) {
                val powerSave = runCatching { getSystemService(PowerManager::class.java)?.isPowerSaveMode }.getOrNull()
                if (powerSave == null) { forget(); return }
                examinerPending = true
                // If the Handler rejects the one queued inspection, we cannot confirm
                // the current selective screen. Release old evidence and touch now.
                if (!runCatching { main.postDelayed(inspect, if (powerSave) 450L else 200L) }.getOrDefault(false)) forget()
            }
            return
        }
        if (!allowed() || !interactive()) { forget(); return }
        when (e.eventType) {
            Event.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg == packageName && observed != null) evaluate()
                else if (pkg != null && pkg in byPkg) enter(pkg)
                else {
                    // The event's package is not necessarily the focused application. A
                    // system/launcher/other window event must not erase a still-proven target.
                    // Reuse the exact existing focused-window proof and only discover once
                    // from the current active root if the old observation is no longer valid.
                    val prior = observed
                    if (prior != null) evaluate()
                    if (observed == null) discover(skipPkg = prior, preserveUnknownLease = true)
                }
            }
            Event.TYPE_WINDOWS_CHANGED -> {
                val prior = observed
                if (prior != null) evaluate(usageSignal = Build.VERSION.SDK_INT < 28 ||
                    e.windowChanges == 0 || e.windowChanges and
                    (Event.WINDOWS_CHANGE_ADDED or Event.WINDOWS_CHANGE_REMOVED or Event.WINDOWS_CHANGE_ACTIVE or
                     Event.WINDOWS_CHANGE_FOCUSED or Event.WINDOWS_CHANGE_BOUNDS or Event.WINDOWS_CHANGE_PIP) != 0)
                if (observed == null && (Build.VERSION.SDK_INT < 28 || e.windowChanges == 0 || e.windowChanges and
                    (Event.WINDOWS_CHANGE_ADDED or Event.WINDOWS_CHANGE_REMOVED or Event.WINDOWS_CHANGE_ACTIVE or
                     Event.WINDOWS_CHANGE_FOCUSED or Event.WINDOWS_CHANGE_BOUNDS or Event.WINDOWS_CHANGE_PIP) != 0)) {
                    // A switch can consist of just this event. If old proof failed, inspect the
                    // newly active package, not the old target twice. Never trust event package alone.
                    discover(skipPkg = prior, preserveUnknownLease = true)
                }
            }
        }
    }

    private fun listenGranular(enable: Boolean): Boolean {
        if (subscriptionKnown && granularListening == enable) return true
        if (!enable) { main.removeCallbacks(inspect); examinerPending = false }
        // Some pagers announce selection without a content or window-state change. Both
        // signal types share one pending timer. Avoid broad scroll/text/touch subscriptions.
        val types = BASE or (if (enable) (CONTENT or Event.TYPE_VIEW_SELECTED) else 0)
        val applied = runCatching {
            val info = serviceInfo ?: return@runCatching false
            if (info.eventTypes != types) { info.eventTypes = types; serviceInfo = info }
            true
        }.getOrDefault(false)
        // Do not paint using a transient content decision if we cannot observe its exit.
        // A later BASE event retries enabling. Off-target content is always ignored.
        subscriptionKnown = applied
        granularListening = enable && applied
        return applied
    }

    /** One delayed discovery, as before. A failed in-app selective recheck may also
     * admit exactly one same-package content/selection cue in the remaining part of
     * its original 240+800ms elapsed window. Handler delays never extend that window.
     * The lease expiry neither discovers nor queries anything. */
    private fun retryWindowOnce(pkg: String, awaitSignal: Boolean = false) {
        recovery?.let { main.removeCallbacks(it) }
        val deadline = SystemClock.elapsedRealtime() + 1_040L
        lateinit var task: Runnable
        task = Runnable {
            if (recovery !== task) return@Runnable
            recovery = null
            // Keep the baseline ordinary recovery path. An overdue temporary selective
            // recovery owes neither a fresh discovery nor a fresh monitoring window.
            if (awaitSignal && SystemClock.elapsedRealtime() >= deadline) return@Runnable
            if (current === this && observed == null && allowed() && interactive() && pkg in byPkg) {
                val activeRootPkg = discover(allowRecovery = false)
                // No lease after a known departure, successful recovery, changed
                // consent, lock or failed eligibility. Null root is inconclusive.
                if (awaitSignal && observed == null && (activeRootPkg == null || activeRootPkg == pkg) &&
                    SystemClock.elapsedRealtime() < deadline &&
                    allowed() && interactive() && pkg in byPkg && eligible(pkg)) awaitTargetSignalOnce(pkg, deadline)
            }
        }
        recovery = task
        if (!main.postDelayed(task, 240L) && recovery === task) recovery = null
    }

    private fun awaitTargetSignalOnce(pkg: String, deadline: Long) {
        if (SystemClock.elapsedRealtime() >= deadline || !listenGranular(true)) { forget(); return }
        val remaining = deadline - SystemClock.elapsedRealtime()
        if (remaining <= 0) { forget(); return }
        recoveryTarget = pkg
        recoverySignalDeadline = deadline
        lateinit var expiry: Runnable
        expiry = Runnable {
            if (recoveryExpiry !== expiry) return@Runnable
            recoveryExpiry = null
            if (observed == null && recoveryTarget == pkg) forget()
        }
        recoveryExpiry = expiry
        if (!main.postDelayed(expiry,remaining)) forget()
    }

    private fun invalidateUsage() { usageState.invalidate() }
    private fun forget() {
        recovery?.let { main.removeCallbacks(it) }; recovery = null
        recoveryExpiry?.let { main.removeCallbacks(it) }; recoveryExpiry = null
        recoveryTarget = null; recoverySignalDeadline = 0L
        youtubeHomeGraceUntil = 0L
        observed = null
        invalidateUsage(); nextScheduleAt = null; delayStarts.clear(); main.removeCallbacks(check); listenGranular(false); dismiss()
    }

    private data class WindowProof(val rect: Rect, val content: GranularClassifier.Match, val structureIncomplete: Boolean)

    /** Accessibility overlays are not app windows. Do not paint on keyboards, dialogs, other
     * apps, split-screen or PiP. Bound the surface to the app rect, keeping system controls free. */
    private fun proof(pkg: String, checks: List<Rule>, probeEntry: Boolean): WindowProof? {
        fun reject(reason: GuardProbeReason): WindowProof? { GuardDiagnosticProbe.record(reason,probeEntry); return null }
        val ws = windows ?: return reject(GuardProbeReason.NO_WINDOWS)
        try {
            if (ws.size > 18) return reject(GuardProbeReason.WINDOW_COUNT)
            if (ws.any { w ->
                    if (w.type != Win.TYPE_ACCESSIBILITY_OVERLAY || (!w.isActive && !w.isFocused)) false else {
                        val n = w.root
                        if (n == null) true else try { n.packageName?.toString() != packageName }
                        finally { @Suppress("DEPRECATION") n.recycle() }
                    }
                }) return reject(GuardProbeReason.FOREIGN_OVERLAY)
            if (ws.any { it.type == Win.TYPE_INPUT_METHOD || (it.type != Win.TYPE_APPLICATION &&
                    it.type != Win.TYPE_ACCESSIBILITY_OVERLAY && (it.isActive || it.isFocused)) }) return reject(GuardProbeReason.SYSTEM_OR_KEYBOARD)
            val apps = ws.filter { it.type == Win.TYPE_APPLICATION }
            if (apps.size != 1) return reject(GuardProbeReason.WINDOW_COUNT)
            val w = apps.single()
            if (!GuardEdges.candidate(apps.size,w.isFocused,w.isInPictureInPictureMode)) return reject(GuardProbeReason.NOT_FOCUSED)
            val root = w.root ?: return reject(GuardProbeReason.ROOT_UNAVAILABLE)
            try {
                if (!GuardEdges.sameWindow(root.packageName?.toString(),pkg)) return reject(GuardProbeReason.PACKAGE_MISMATCH)
                // Same package alone cannot establish that this root belongs to
                // the selected focused window. Stale window-node mismatch fails open.
                if (root.windowId != w.id) return reject(GuardProbeReason.WINDOW_ID_MISMATCH)
                val r = Rect(); w.getBoundsInScreen(r)
                val rr = Rect(); root.getBoundsInScreen(rr)
                if (!r.intersect(rr) || r.width() < dp(160) || r.height() < dp(180)) return reject(GuardProbeReason.UNSAFE_BOUNDS)
                val content = if(checks.isEmpty()) GranularClassifier.Match() else GranularClassifier.inspect(root,r,pkg,checks)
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
                    r.width() < dp(160) || r.height() < dp(180)) return reject(GuardProbeReason.UNSAFE_BOUNDS)
                return WindowProof(r,content ?: GranularClassifier.Match(),content == null)
            } finally { @Suppress("DEPRECATION") root.recycle() }
        } finally { @Suppress("DEPRECATION") ws.forEach { it.recycle() } }
    }

    private fun evaluate(allowRecovery: Boolean = true, probeEntry: Boolean = false, targetSignal: Boolean = false,
                         usageSignal: Boolean = false) {
        main.removeCallbacks(check)
        val pkg = observed ?: return
        if (!allowed() || !interactive()) { forget(); return }
        var provingOverlay = false
        try {
            val all = byPkg[pkg].orEmpty()
            val now = ZonedDateTime.now()
            val wall = now.toInstant().toEpochMilli()
            val nowMono = SystemClock.elapsedRealtime()
            val paused = GuardEdges.pauseLeft(GuardPause.until(this,store.prefs,wall,nowMono),wall)
            if (paused > 0) {
                GuardDiagnosticProbe.record(GuardProbeReason.PAUSED,probeEntry)
                // While globally paused, window proof is intentionally skipped. Cached
                // foreground extrapolation cannot bridge this unobserved interval.
                invalidateUsage()
                dismiss(); listenGranular(false); delayStarts.clear()
                if (!main.postDelayed(check,paused.coerceAtMost(86_400_000L))) forget()
                return
            }
            val focusScoped = all.any { it.duringFocus }
            val strictRequested = store.prefs.getBoolean(StrictFocus.PREF, false)
            // One coherent sample for work/break eligibility, strict mode AND their deadline.
            val focus = if (focusScoped || strictRequested) SessionStore.snapshot(this) else null
            val focusActive = focus != null && !focus.paused && !focus.phase.rest
            val strictWork = focus?.let {
                StrictFocus.work(strictRequested, true, it.paused, it.phase.rest, it.startWall,
                    it.phase.round, store.prefs.getLong("session_seq", 0L))
            }
            val active = all.filter { Rules.active(it,now,focusActive) }
            // A whole-app block needs no content lookup. No per-rule traversal.
            val shorts = pkg == GranularClassifier.YOUTUBE && active.any { it.mode == "SHORTS" }
            val checks = if(active.any{it.mode=="BLOCK"})emptyList() else active.filter {
                (shorts && it.mode=="SHORTS") || it.mode in ContentRules.types
            }
            val granular = if (checks.isNotEmpty()) listenGranular(true)
                else { listenGranular(false); false }
            val window = proof(pkg, if (granular) checks else emptyList(), probeEntry)
            if (window == null) {
                // A queued same-target signal without current proof is inconclusive,
                // not a matched/not-matched classification or a proven departure.
                if (targetSignal) GuardDiagnosticProbe.inconclusiveSelectiveRecheck()
                forget()
                if (allowRecovery) retryWindowOnce(pkg, awaitSignal = targetSignal && granular)
                return
            }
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
                usage(pkg,now.toLocalDate(), nowMono, now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli(),
                    retryUnknown = probeEntry || targetSignal || usageSignal)
            } else null
            var selected: Rule? = null
            for (rule in active.sortedBy { when (it.mode) { "BLOCK" -> 0; "LIMIT" -> 1; "DELAY" -> 3; else -> 2 } }) {
                val shouldShow = when (rule.mode) {
                    "BLOCK" -> true
                    "LIMIT" -> GuardEdges.limitLeft(rule.minutes,used)?.let { left -> boundary(left); left <= 0 } ?: false
                    "SHORTS","CLIPS" -> granular && window.content.clip
                    "YT_HOME" -> {
                        val grace = GuardEdges.homeGraceLeft(pkg, youtubeHomeGraceUntil, nowMono)
                        boundary(grace)
                        window.content.home && grace == 0L
                    }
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
                GuardDiagnosticProbe.record(GuardProbeReason.POLICY_CHANGED,probeEntry)
                dismiss(); if (!main.postDelayed(check,1L)) forget(); return
            }
            if (selected == null) {
                // Only update the optional test for an entry, or an in-app navigation signal
                // *after* proof established the same configured full-screen app. A delayed
                // evaluation on departure must not replace the prior result with a mismatch.
                val reason = when {
                    active.isEmpty() -> GuardProbeReason.INACTIVE_RULE
                    checks.isNotEmpty() && !granular -> GuardProbeReason.CONTENT_EVENTS_UNAVAILABLE
                    checks.isNotEmpty() && window.structureIncomplete -> GuardProbeReason.SELECTIVE_STRUCTURE_INCOMPLETE
                    checks.isNotEmpty() -> GuardProbeReason.SCREEN_NOT_MATCHED
                    else -> GuardProbeReason.RULE_NOT_MATCHED
                }
                GuardDiagnosticProbe.record(reason,probeEntry || targetSignal)
                dismiss()
            } else { provingOverlay = true; show(pkg,selected,window.rect,strictWork) }
            // A rejected deadline cannot safely retain a currently displayed timed
            // interruption: its end condition would not be rechecked.
            if (next != Long.MAX_VALUE && !main.postDelayed(check,
                (next - (SystemClock.elapsedRealtime() - nowMono)).coerceAtLeast(1L))) forget()
        } catch (_: Exception) {
            GuardDiagnosticProbe.record(if (provingOverlay) GuardProbeReason.OVERLAY_FAILED else GuardProbeReason.EVALUATION_FAILED, probeEntry || provingOverlay)
            forget()
        }
    }

    private fun usage(pkg: String, date: LocalDate, now: Long, midnight: Long, retryUnknown: Boolean): Long? {
        // Never enforce an old sample if Android denies Usage Access now. The
        // AppOps change callback may be late or unavailable on a particular device.
        val serial = usageState.request(date, UsageReader.hasAccess(this), midnight, retryUnknown, now)
        if (serial != null) {
            worker.execute {
                val v = runCatching { UsageReader.usedTodayMs(this,pkg) }.getOrNull()
                // The query itself takes time; count from its completion, not
                // before its historical sample was gathered.
                val at = SystemClock.elapsedRealtime()
                main.post {
                    if (current === this && observed == pkg && usageState.accept(serial,at,v)) evaluate()
                }
            }
        }
        // Only extrapolate while every observed window change still proves a single focused app.
        return usageState.estimate(now)
    }

    private fun dp(n:Int): Int = (n * resources.displayMetrics.density + .5f).toInt()
    private fun bg(color:Int,r:Int):GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun show(pkg: String, rule: Rule, rect: Rect, strictWork: StrictFocus.Work?) {
        val id = "$pkg:${rule.id}:${rule.mode}"
        val prior = view
        // A second normal window notification can arrive after WM accepted addView but
        // before traversal. Replacing an identical pending panel restarts its first draw.
        // Coalesce only within the existing 240ms window-settlement horizon; a later real
        // event can retry a lost request. No wakeup, new query or attachment claim.
        if (prior != null && showing == id && showingStrictWork == strictWork && rect == viewRect &&
            !prior.isAttachedToWindow && prior.visibility == View.VISIBLE &&
            pendingFirstDrawAt?.let { SystemClock.elapsedRealtime() - it in 0L until 240L } == true) {
            GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_PENDING)
            return
        }
        val sameIntervention = showing == id && prior?.isAttachedToWindow == true
        if (sameIntervention && showingStrictWork == strictWork) {
            if (rect == viewRect) { GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED); return }
            // Resizing an existing intervention is not a second interruption.
            val moved = runCatching {
                val p = prior.layoutParams as WindowManager.LayoutParams
                p.x = rect.left; p.y = rect.top; p.width = rect.width(); p.height = rect.height()
                wm.updateViewLayout(prior, p); viewRect = Rect(rect)
            }.isSuccess
            if (!moved) { GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_FAILED); dismiss() }
            else GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)
            return
        }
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
        // Bind controls to this particular view; an earlier panel can never pause a
        // later session after its removal, cancellation, screen-off or foreground change.
        val scroller=ScrollView(this).apply { isFillViewport=true; setBackgroundColor(paper); addView(panel) }
        fun button(title:String,primary:Boolean,act:()->Unit): Button {
            val control = Button(this).apply {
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
                setOnClickListener { if (view === scroller && scroller.isAttachedToWindow) act() }
            }
            panel.addView(control, LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
            return control
        }
        label("${palette.skinName.uppercase(Locale.ROOT)}  /  ${if (strictWork != null) "STRICT FOCUS" else "INTENTIONAL PAUSE"}",13f,true)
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
        if (strictWork != null) button("Emergency pause now · 5 min",false) { pause() }
        if (rule.mode == "YT_HOME") button("Let me reach search · 20s",false) {
            // Let the user navigate independently. Other rules still apply; no injected input.
            youtubeHomeGraceUntil = SystemClock.elapsedRealtime() + 20_000L
            dismiss(); evaluate()
        }
        if (strictWork == null) {
            button("Pause all protection for 5 min",false) { pause() }
        } else {
            label("You chose Strict focus for active study. Reconsider pausing for 10 seconds, then decide. Home and immediate emergency pause stay available.",14f,false)
            val reflection = StrictFocus.Reflection()
            lateinit var confirm: Button
            lateinit var cancel: Button
            fun reset() {
                reflectionUpdate?.let { main.removeCallbacks(it) }; reflectionUpdate = null
                reflection.cancel(); confirm.isEnabled = true; confirm.text = "Reconsider pause · 10s"
                cancel.visibility = View.GONE
            }
            confirm = button("Reconsider pause · 10s",false) {
                val now = SystemClock.elapsedRealtime()
                if (reflection.confirm(now)) {
                    pause()
                } else if (reflection.begin(now)) {
                    confirm.text = "Reflect for 10 seconds…"; confirm.isEnabled = false
                    cancel.visibility = View.VISIBLE
                    // A single bounded visible UI callback, not a background tick/scan loop.
                    val ready = Runnable {
                        reflectionUpdate = null
                        if (view === scroller && showingStrictWork == strictWork) {
                            if (reflection.timeLeft(SystemClock.elapsedRealtime()) == 0L) {
                                confirm.text = "Pause all protection for 5 min"; confirm.isEnabled = true
                            } else reset()
                        }
                    }
                    reflectionUpdate = ready
                    main.postDelayed(ready, StrictFocus.REFLECTION_MS)
                }
            }
            cancel = button("Keep studying",false) { reset() }
            cancel.visibility = View.GONE
        }
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val p=WindowManager.LayoutParams(rect.width(),rect.height(),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,PixelFormat.OPAQUE).apply {
            gravity=Gravity.TOP or Gravity.LEFT; x=rect.left; y=rect.top
            title="Study focus · voluntary pause"
        }
        // Verify actual attachment, not merely the attempted addView call. A changed/detached
        // panel cannot publish proof for another rule. No extra accessibility query or scan.
        // Acceptance by WindowManager need not coincide with this view's first attachment.
        // Do not count pending/cancelled/superseded requests in Insights. Capture the
        // existing erasure epoch before addView, and consume this panel's count only once.
        val recordGeneration = store.interventionGeneration()
        var countOnAttach = !sameIntervention
        fun confirmAttachment() {
            if (current !== this || view !== scroller || !scroller.isAttachedToWindow ||
                scroller.visibility != View.VISIBLE) return
            pendingFirstDrawAt = null
            ProtectionRuntime.attached(protectionToken,rule.id,System.currentTimeMillis())
            GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)
            if (countOnAttach) {
                countOnAttach = false
                worker.execute { runCatching { store.recordIntervention(pkg,rule.mode,recordGeneration) } }
            }
        }
        scroller.addOnAttachStateChangeListener(object: View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { confirmAttachment() }
            override fun onViewDetachedFromWindow(v: View) {
                if (view === v) ProtectionRuntime.detached(protectionToken,rule.id)
            }
        })
        val requestAt = SystemClock.elapsedRealtime()
        wm.addView(scroller,p); pendingFirstDrawAt = requestAt; view=scroller; showing=id; showingStrictWork=strictWork; viewRect=Rect(rect)
        interventionRuleId = rule.id
        if (scroller.isAttachedToWindow) { confirmAttachment() }
        else GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_PENDING)
    }
    private fun pause() {
        GuardPause.start(this,store.prefs,300_000L)
        invalidateUsage(); dismiss(); evaluate()
    }
    private fun dismiss() {
        reflectionUpdate?.let { main.removeCallbacks(it) }; reflectionUpdate = null
        val old = view; view=null; pendingFirstDrawAt = null; showing=null; showingStrictWork=null; viewRect.setEmpty()
        interventionRuleId = null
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
        // Notify diagnostics only after the prior overlay has released touch.
        ProtectionRuntime.detached(protectionToken)
    }
    override fun onInterrupt() { if (current === this) GuardDiagnosticProbe.clear(); forget() }
    override fun onUnbind(intent: Intent?):Boolean { stopInternal(); return super.onUnbind(intent) }
    private fun stopInternal() {
        val wasCurrent = current === this
        if (wasCurrent) { GuardDiagnosticProbe.clear(); current=null; connected=false }
        // Release the old intervention and every queued deadline before optional
        // preference/reporting cleanup, especially during system permission revocation.
        forget(); main.removeCallbacksAndMessages(null)
        if (wasCurrent) {
            ProtectionRuntime.disconnect(protectionToken)
            runCatching { healthChanged() }
        }
        runCatching { store.prefs.unregisterOnSharedPreferenceChangeListener(this) }
        if(receiverRegistered) { runCatching { unregisterReceiver(receiver) }; receiverRegistered=false }
        if(watchingOps) { runCatching { getSystemService(AppOpsManager::class.java).stopWatchingMode(opsListener) }; watchingOps=false }
    }
    private fun healthChanged() {
        store.prefs.edit().putLong("guard_health_changed",SystemClock.elapsedRealtimeNanos()).apply()
    }
    override fun onDestroy() { stopInternal(); worker.shutdownNow(); super.onDestroy() }
}

/** Shared picker/service safety floor. Resolve device roles once per picker snapshot and again
 * when enforcing a new app entry. Missing PackageManager evidence must fail open. */
object GuardEligibility {
    // Some vendors preload ordinary user-facing apps. Keep this an EXACT, deliberately
    // reviewed allowlist, not a name prefix, wildcard, or blanket system-app exception.
    // A low UID, unknown/protected role, disabled package, or essential app still fails open.
    private val consumerSystem = setOf("com.google.android.youtube", "com.google.android.apps.youtube.music",
        "com.android.chrome", "com.microsoft.emmx", "org.mozilla.firefox",
        "com.instagram.android", "com.facebook.katana", "com.snapchat.android")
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
