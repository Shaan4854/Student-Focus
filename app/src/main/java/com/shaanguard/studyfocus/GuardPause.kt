package com.shaanguard.studyfocus

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock

/** A user-granted break is a duration, not a civil-time appointment. The original
 * wall key stays compatible with previous versions. All writers and readers run on
 * the main thread. The optional evidence record contains no app or activity data. */
internal object GuardPause {
    private const val WALL = "pause_until_wall"
    private const val CLOCK = "guard_pause_clock_v1"
    private const val MAX = 15 * 60_000L
    private fun deadline(wall: Long, left: Long) = if (wall > Long.MAX_VALUE - left) Long.MAX_VALUE else wall + left
    private fun str(end: Long, anchor: Long, duration: Long, boot: String) = "$end|$anchor|$duration|$boot"

    fun start(c: Context, prefs: SharedPreferences, duration: Long,
              wall: Long = System.currentTimeMillis(), elapsed: Long = SystemClock.elapsedRealtime()) {
        require(duration in 1..MAX)
        val end = deadline(wall, duration)
        prefs.edit().putLong(WALL, end).putString(CLOCK, str(end, elapsed, duration, LocalRetention.boot(c))).apply()
    }

    /** Project the remaining duration onto the caller's wall time for existing UI and scheduling.
     * No timers/observers. Only a grant, legacy adoption, boot-identity transition or observed expiry
     * writes. The settled marker does not change the wall key or trigger its listeners. */
    fun until(c: Context, prefs: SharedPreferences, wall: Long = System.currentTimeMillis(),
              elapsed: Long = SystemClock.elapsedRealtime()): Long {
        val end = try { prefs.getLong(WALL, 0L) } catch (_: ClassCastException) {
            // An unreadable positive/negative state must not re-lock immediately. Repair
            // once, with bounded grace and an ordinary, immediately usable Resume button.
            start(c, prefs, MAX, wall, elapsed)
            return deadline(wall, MAX)
        }
        if (end <= 0L) return 0L // explicit Resume/off/revoke always wins over old evidence
        val raw = try { prefs.getString(CLOCK, null) } catch (_: ClassCastException) { null }
        if (raw == "done:$end") return 0L
        val fields = raw?.split('|', limit = 4)
        val a = fields?.getOrNull(1)?.toLongOrNull()
        val d = fields?.getOrNull(2)?.toLongOrNull()
        val boot = fields?.getOrNull(3)
        val validBoot = boot?.let { it.startsWith("boot:") && it.removePrefix("boot:").toIntOrNull()?.let { n -> n >= 0 } == true ||
            it.startsWith("process:") && runCatching { java.util.UUID.fromString(it.removePrefix("process:")).toString() == it.removePrefix("process:") }.getOrDefault(false) } == true
        val left = if (fields?.getOrNull(0)?.toLongOrNull() == end && a != null && a >= 0 &&
                d != null && d in 1..MAX && validBoot) {
            val current = LocalRetention.boot(c)
            // If BOOT_COUNT is unavailable, a changed process token is not proof of a
            // reboot. Use the longer of the feasible same-boot and reboot bounds.
            val samePossible = boot == current || boot!!.startsWith("process:") || current.startsWith("process:")
            val same = if (samePossible && elapsed >= a) (d - (elapsed - a)).coerceAtLeast(0L) else 0L
            val reboot = if (boot != current || elapsed < a) (d - elapsed.coerceAtLeast(0L)).coerceAtLeast(0L) else 0L
            val remaining = maxOf(same, reboot)
            if (remaining > 0L && (boot != current || elapsed < a)) {
                // Carry only the remaining bound into this boot/process. Repeated observed
                // restarts cannot keep reinstating the full original duration.
                prefs.edit().putString(CLOCK, str(end, elapsed, remaining, current)).apply()
            }
            remaining
        } else {
            // A legacy break carries no elapsed anchor. Adopt the remaining displayed
            // interval, not a new 15 minutes, and never create a new break from an
            // expired legacy wall value. Cap implausible remaining time to the maximum grant.
            val rest = if (end <= wall) 0L else (if (wall < 0 && end > Long.MAX_VALUE + wall) MAX else end - wall).coerceAtMost(MAX)
            if (rest > 0L) prefs.edit().putString(CLOCK, str(end, elapsed, rest, LocalRetention.boot(c))).apply()
            rest
        }
        if (left <= 0L) {
            prefs.edit().putString(CLOCK, "done:$end").apply()
            return 0L
        }
        return deadline(wall, left)
    }
}
