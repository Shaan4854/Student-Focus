package com.shaanguard.studyfocus

import java.time.LocalDate

/** Process-local usage sample accepted only during one proven foreground interval.
 * Unknown permissions, a new day or an unproven interval discard the cached evidence.
 * No new persistence, observers or polling. */
internal class GuardUsageState {
    private var epoch = 0L
    private var day: LocalDate? = null
    private var dayStart = 0L
    private var attempted = false
    private var completed = false
    private var retried = false
    private var usage: Long? = null
    private var at = 0L

    fun invalidate() {
        epoch++
        day = null
        dayStart = 0L
        attempted = false
        completed = false
        retried = false
        usage = null
        at = 0L
    }

    /** Return a generation for one on-demand query, only when access is confirmed.
     * A temporarily unavailable reply may be retried once on a later proven foreground
     * signal (not a timer or a worker callback). The age gate avoids a second query in
     * the same dense event burst. A new local midnight/zone or lost permission
     * discards evidence rather than extending a different day's quota. */
    fun request(date: LocalDate, access: Boolean, midnight: Long = 0L,
                retryUnknown: Boolean = false, now: Long = 0L): Long? {
        if (!access) {
            if (day != null) invalidate()
            return null
        }
        if (day != date || dayStart != midnight) {
            invalidate()
            day = date
            dayStart = midnight
        }
        if (attempted) {
            if (!retryUnknown || retried || !completed || usage != null ||
                at < 0L || now < at || now - at < 500L) return null
            // A second distinct generation cannot be overwritten by the first reply.
            retried = true
            epoch++
            completed = false
            return epoch
        }
        attempted = true
        return epoch
    }

    fun accept(generation: Long, sampledAt: Long, value: Long?): Boolean {
        if (generation != epoch || !attempted || completed || day == null) return false
        completed = true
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
