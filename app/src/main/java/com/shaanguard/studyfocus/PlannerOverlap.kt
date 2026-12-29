package com.shaanguard.studyfocus

/** Detect an overlapping weekly intent without changing the saved schedule or timer.
 * Study slots are local plans (no automatic alarm). Half-open intervals repeat weekly. */
internal object PlannerOverlap {
    private const val DAY=1440
    private const val WEEK=7*DAY
    fun overlaps(day:Int,minute:Int,length:Int,otherDay:Int,otherMinute:Int,otherLength:Int):Boolean {
        require(day in 1..7 && otherDay in 1..7 && minute in 0 until DAY && otherMinute in 0 until DAY &&
            length in 1..180 && otherLength in 1..180)
        val a=(day-1)*DAY+minute
        val b=(otherDay-1)*DAY+otherMinute
        return listOf(-WEEK,0,WEEK).any{offset->a < b+offset+otherLength && b+offset < a+length}
    }
}
