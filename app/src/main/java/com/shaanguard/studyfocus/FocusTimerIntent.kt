package com.shaanguard.studyfocus

/** A modal stop request belongs to the exact visible timer state. An expired timer,
 * replacement session or intervening pause/resume invalidates it. */
internal object FocusTimerIntent {
    fun matches(expectedStartWall:Long,expectedSequence:Long,
        currentStartWall:Long?,currentSequence:Long):Boolean =
        currentStartWall==expectedStartWall && currentSequence==expectedSequence
    fun matchesId(expectedId:String,expectedSequence:Long,currentId:String?,currentSequence:Long):Boolean =
        expectedId.isNotBlank() && expectedId==currentId && currentSequence==expectedSequence
}
