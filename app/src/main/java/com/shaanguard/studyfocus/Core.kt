package com.shaanguard.studyfocus

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** A rule's overnight end belongs to its starting weekday. Mon = bit 0, Sun = bit 6. */
data class Rule(
    val id: Long = 0, val packageName: String, val label: String = "", val mode: String = "BLOCK",
    val minutes: Int = 30, val delaySeconds: Int = 10, val startMinute: Int = 0,
    val endMinute: Int = 0, val daysMask: Int = 127, val enabled: Boolean = true,
    val duringFocus: Boolean = false, val target: String = ""
)

object Rules {
    val modes = setOf("BLOCK", "LIMIT", "DELAY", "SHORTS", "CHANNEL", "DOMAIN")
    private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*")
    private val essential = setOf(
        "android", "com.android.systemui", "com.android.settings", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "com.android.phone", "com.android.dialer",
        "com.google.android.dialer", "com.android.incallui", "com.samsung.android.incallui",
        "com.samsung.android.dialer", "com.android.emergency", "com.google.android.apps.safetyhub",
        "com.android.server.telecom", "com.android.launcher", "com.android.launcher2",
        "com.android.launcher3", "com.google.android.apps.nexuslauncher", "com.miui.home",
        "com.sec.android.app.launcher", "com.android.intentresolver", "com.google.android.documentsui",
        "com.android.documentsui", "com.google.android.setupwizard", "com.google.android.gms",
        "com.android.vending", "com.android.providers.settings", "com.miui.securitycenter",
        "com.android.managedprovisioning", "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin", "com.samsung.android.honeyboard"
    )
    /** Static floor only; the Android integration also protects current system role holders. */
    fun isEssential(packageName: String, ownPackage: String = "com.shaanguard.studyfocus"): Boolean =
        packageName.isBlank() || packageName == ownPackage || packageName in essential ||
            packageName.startsWith("com.android.settings.") || packageName.startsWith("com.android.systemui.")

    fun validate(rule: Rule, ownPackage: String = "com.shaanguard.studyfocus") {
        require(rule.id >= 0) { "Invalid rule ID" }
        require(rule.packageName.length <= 255 && packagePattern.matches(rule.packageName)) { "Select an app" }
        require(!isEssential(rule.packageName, ownPackage)) { "This app must stay accessible" }
        require(rule.mode in modes) { "Unknown rule type" }
        require(rule.label.length <= 250 && rule.target.length <= 512) { "Rule text is too long" }
        require(rule.minutes in 1..1440) { "Daily limit must be 1–1440 minutes" }
        require(rule.delaySeconds in 1..3600) { "Delay must be 1–3600 seconds" }
        require(rule.startMinute in 0..1439 && rule.endMinute in 0..1439) { "Invalid start or end time" }
        require(rule.daysMask in 1..127) { "Select at least one day" }
        require(rule.mode !in setOf("DOMAIN", "CHANNEL") || rule.target.isNotBlank()) { "A target is required" }
    }
    private fun selected(mask: Int, day: LocalDate): Boolean = mask and (1 shl (day.dayOfWeek.value - 1)) != 0

    fun active(rule: Rule, now: ZonedDateTime, focusActive: Boolean): Boolean {
        if (!rule.enabled || rule.mode !in modes || rule.daysMask !in 1..127 ||
            rule.startMinute !in 0..1439 || rule.endMinute !in 0..1439 ||
            (rule.duringFocus && !focusActive) || isEssential(rule.packageName)) return false
        val date = now.toLocalDate()
        val minute = now.hour * 60 + now.minute
        return when {
            rule.startMinute == rule.endMinute -> selected(rule.daysMask, date)
            rule.startMinute < rule.endMinute -> selected(rule.daysMask, date) && minute in rule.startMinute until rule.endMinute
            else -> (minute >= rule.startMinute && selected(rule.daysMask, date)) ||
                (minute < rule.endMinute && selected(rule.daysMask, date.minusDays(1)))
        }
    }

    /** Next actual change in the wall-clock schedule, independent of the focus gate.
     * DST can skip a start time or repeat it twice. Try both offsets and zone transitions. */
    fun nextBoundary(rule: Rule, now: ZonedDateTime): ZonedDateTime? {
        if (!rule.enabled || rule.mode !in modes || rule.daysMask !in 1..127 ||
            rule.startMinute !in 0..1439 || rule.endMinute !in 0..1439 || isEssential(rule.packageName)) return null
        if (rule.startMinute == rule.endMinute && rule.daysMask == 127) return null
        val zone = now.zone
        val candidates = sortedSetOf<Instant>()
        val clockMinutes = if (rule.startMinute == rule.endMinute) setOf(0) else setOf(rule.startMinute, rule.endMinute)
        for (d in 0L..8L) {
            val day = now.toLocalDate().plusDays(d)
            for (minute in clockMinutes) {
                val local = day.atTime(LocalTime.of(minute / 60, minute % 60))
                for (offset in zone.rules.getValidOffsets(local)) candidates.add(local.toInstant(offset))
            }
        }
        val limit = now.plusDays(9).toInstant()
        var transition = zone.rules.nextTransition(now.toInstant())
        while (transition != null && transition.instant.isBefore(limit)) {
            candidates.add(transition.instant)
            transition = zone.rules.nextTransition(transition.instant)
        }
        return candidates.asSequence().filter { it > now.toInstant() }.firstOrNull {
            active(rule, it.minusNanos(1).atZone(zone), true) != active(rule, it.atZone(zone), true)
        }?.atZone(zone)
    }
}

/** Single-pass reducer for Android UsageEvents; only package names & accumulated durations escape.
 * Counts the union of each package's visible-resumed intervals, not screen time summed over apps. */
internal class UsageAccumulator(private val start: Long, private val end: Long) {
    private class State {
        val active = mutableSetOf<String>()
        var from: Long? = null
        var total = 0L
    }
    private val states = mutableMapOf<String, State>()
    private var interactive = true
    private var unlocked = true
    private var last = Long.MIN_VALUE
    private fun roll(s: State, at: Long) {
        s.from?.let { s.total += (at - it).coerceAtLeast(0) }
        s.from = if (s.active.isNotEmpty() && interactive && unlocked) at else null
    }
    fun step(ms: Long, type: Int, pkg: String?, cls: String?) {
        // Remote or disordered timestamps must not create negative/double intervals.
        if (ms < last || ms > end) return
        last = ms
        val at = ms.coerceAtLeast(start)
        when (type) {
            1, 2, 23 -> {
                if (pkg.isNullOrBlank()) return
                val s = if (type == 1) states.getOrPut(pkg) { State() } else states[pkg] ?: return
                val key = cls.orEmpty()
                if (type == 1) s.active.add(key) else if (cls == null) s.active.clear() else s.active.remove(key)
                roll(s, at)
            }
            15, 16, 17, 18, 26, 27 -> {
                when (type) {
                    15 -> interactive = true
                    16 -> interactive = false
                    17 -> unlocked = false
                    18 -> unlocked = true
                    // Public UsageEvents DEVICE_SHUTDOWN/STARTUP: do not bridge a reboot gap.
                    26, 27 -> {
                        states.values.forEach { if (type == 27) it.from = null; it.active.clear() }
                        interactive = true; unlocked = true
                    }
                }
                states.values.forEach { roll(it, at) }
            }
        }
    }
    fun finish(): Map<String, Long> = states.mapValues { (_, s) ->
        (s.total + (s.from?.let { (end - it).coerceAtLeast(0) } ?: 0L)).coerceIn(0L, (end - start).coerceAtLeast(0))
    }.filterValues { it > 0L }
}


/** Writer and invalidation share the owning store's lock. Capture may be lock-free. */
internal class InterventionEpoch {
    @Volatile var current = 0L
        private set
    fun invalidate() { current += 1L }
    fun accepts(generation: Long, consented: Boolean, enabled: Boolean): Boolean =
        generation == current && consented && enabled
}
