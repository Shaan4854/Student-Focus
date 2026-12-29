package com.shaanguard.studyfocus

/** A generation belongs to one explicit play action. Stale callbacks must not restart or
 * stop a newer action. Cancel invalidates the generation before releasing Android objects. */
internal class FocusAudioGate {
    enum class Phase { IDLE, PREPARING, PLAYING }
    private var sequence=0L
    private var active:Long?=null
    var phase=Phase.IDLE
        private set

    fun begin(available:Boolean):Long? {
        if(!available || phase!=Phase.IDLE)return null
        val ticket=++sequence
        active=ticket
        phase=Phase.PREPARING
        return ticket
    }
    fun current(ticket:Long)=active==ticket
    fun ready(ticket:Long,available:Boolean):Boolean {
        if(!available||!current(ticket)||phase!=Phase.PREPARING)return false
        phase=Phase.PLAYING
        return true
    }
    fun stop() { active=null;phase=Phase.IDLE }
    companion object {
        const val DEFAULT_VOLUME=60
        fun volume(value:Int)=(value.coerceIn(0,100)/100f)
    }
}

/** SeekBar value is live during a drag, but its local preference is written once on
 * normal release or interrupted by page/window hiding. Accessibility/key steps commit
 * immediately; repeated hidden/detach callbacks do not duplicate writes. */
internal class FocusVolumeDraft(initial:Int) {
    private var saved=initial.coerceIn(0,100)
    private var draft=saved
    private var dragging=false
    fun beginTouch(){dragging=true}
    fun change(value:Int):Int?{
        draft=value.coerceIn(0,100)
        return if(dragging)null else persist()
    }
    fun finishTouch(value:Int?=null):Int?{
        // Ignore a late touch-up after the hidden callback already ended the drag.
        if(dragging&&value!=null)draft=value.coerceIn(0,100)
        dragging=false
        return persist()
    }
    private fun persist():Int?{
        if(saved==draft)return null
        saved=draft
        return saved
    }
}
