package com.shaanguard.studyfocus

import java.time.LocalDate

/** Process-local usage sample accepted only during one proven foreground interval.
 * Unknown permissions, a new day or an unproven interval discard the cached evidence.
 * No new persistence, observers or polling. */
internal class GuardUsageState {
    private var epoch = 0L
    private var day: LocalDate? = null
    private var attempted = false
    private var usage: Long? = null
    private var at = 0L

    fun invalidate() {
        epoch++
        day = null
        attempted = false
        usage = null
        at = 0L
    }

    /** Return a generation for one on-demand query, only when access is confirmed.
     * Also clears any prior sample when current access cannot be confirmed. */
    fun request(date: LocalDate, access: Boolean): Long? {
        if (!access) {
            if (day != null) invalidate()
            return null
        }
        if (day != date) {
            invalidate()
            day = date
        }
        if (attempted) return null
        attempted = true
        return epoch
    }

    fun accept(generation: Long, sampledAt: Long, value: Long?): Boolean {
        if (generation != epoch || !attempted || day == null) return false
        at = sampledAt
        usage = value?.takeIf { it >= 0L && sampledAt >= 0L }
        return true
    }

    fun estimate(now: Long): Long? {
        val sample = usage ?: return null
        if (now < at || now < 0L) return null
        return sample + (now - at).coerceAtMost(Long.MAX_VALUE - sample)
    }
}
