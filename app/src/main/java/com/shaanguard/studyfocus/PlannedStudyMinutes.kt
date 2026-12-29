package com.shaanguard.studyfocus

/**
 * Compare current weekly intentions with a named civil date's timer total,
 * without inferring a session attended a particular slot. All intervals are
 * half-open nominal local minutes, not elapsed wall-clock durations on DST days.
 */
internal object PlannedStudyMinutes {
    internal data class Slot(val weekday: Int, val start: Int, val length: Int)
    internal data class Summary(val minutes: Int, val overlapMinutes: Int, val weeklySlots: Int)
    private const val DAY = 1440
    private const val SLOT_CAP = 50

    fun forDay(slots: List<Slot>, weekday: Int): Summary? {
        if(weekday !in 1..7 || slots.size > SLOT_CAP) return null
        val yesterday = if(weekday == 1) 7 else weekday - 1
        val intervals = ArrayList<Pair<Int,Int>>(slots.size)
        var assigned = 0
        for(slot in slots) {
            if(slot.weekday !in 1..7 || slot.start !in 0 until DAY || slot.length !in 1..180) return null
            val start = when(slot.weekday) {
                weekday -> slot.start
                yesterday -> slot.start - DAY
                else -> continue
            }
            val left = start.coerceAtLeast(0)
            val right = (start + slot.length).coerceAtMost(DAY)
            if(left < right) {
                intervals.add(left to right)
                assigned += right - left
            }
        }
        var total = 0
        var until = 0
        for((left,right) in intervals.sortedBy { it.first }) {
            if(right > until) {
                total += right - maxOf(left,until)
                until = right
            }
        }
        return Summary(total,assigned-total,slots.size)
    }
}
