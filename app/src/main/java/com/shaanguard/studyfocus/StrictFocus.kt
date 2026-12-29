package com.shaanguard.studyfocus

/** Optional local friction, not an irrevocable lock or extra Android privilege. */
internal object StrictFocus {
    const val PREF = "strict_focus"
    const val REFLECTION_MS = 10_000L

    // One identity per currently running study round, including a pause/resume or restart.
    data class Work(val startWall: Long, val round: Int, val sessionSequence: Long)
    fun work(enabled: Boolean, running: Boolean, paused: Boolean, rest: Boolean,
             startWall: Long, round: Int, sessionSequence: Long): Work? =
        if (enabled && running && !paused && !rest) Work(startWall, round, sessionSequence) else null

    /** A single intervention's ordinary pause intent. No state is persisted. The host
     * must discard this on an intervention/foreground change, cancellation, or a
     * new work identity. Geometry-only relayout of a still-proven target may keep it.
     * Uses elapsed realtime, never wall-clock time. Reaching zero is permission to
     * offer the confirmation, not an instruction to suspend protection automatically. */
    class Reflection {
        private var start: Long? = null
        fun begin(now: Long): Boolean {
            if (now < 0 || start != null) return false
            start = now
            return true
        }
        fun cancel() { start = null }
        fun timeLeft(now: Long): Long? {
            val began = start ?: return null
            if (now < began || now < 0) { cancel(); return null }
            return (REFLECTION_MS - (now - began).coerceAtMost(REFLECTION_MS)).coerceAtLeast(0L)
        }
        fun confirm(now: Long): Boolean {
            if (timeLeft(now) != 0L) return false
            cancel()
            return true
        }
    }
}
