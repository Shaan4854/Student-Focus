package com.shaanguard.studyfocus
fun main() {
    var passes=0
    fun expect(value:Boolean,message:String){
        check(value){message}
        passes++
    }
    val gate=FocusAudioGate()
    expect(gate.phase==FocusAudioGate.Phase.IDLE,"No autoplay")
    expect(gate.begin(false)==null,"Hidden page cannot start")
    val t1=gate.begin(true) ?: error("Visible click must get a token")
    expect(gate.phase==FocusAudioGate.Phase.PREPARING,"Async prepare state")
    expect(gate.current(t1),"Own generation")
    expect(gate.begin(true)==null,"Only one active player")
    expect(!gate.ready(t1,false),"Cannot start while hidden")
    gate.stop()
    expect(gate.phase==FocusAudioGate.Phase.IDLE,"Release after hiding")
    expect(!gate.current(t1),"Cancel invalidates callback")
    expect(!gate.ready(t1,true),"Late prepared callback may not autoplay")
    val t2=gate.begin(true) ?: error("Later explicit play")
    expect(t2!=t1,"Generation never reused")
    expect(!gate.current(t1),"Late focus-loss event cannot stop newer player")
    expect(!gate.ready(t1,true),"Stale readiness denied")
    expect(gate.ready(t2,true),"Current visible callback may start")
    expect(gate.phase==FocusAudioGate.Phase.PLAYING,"Actual playing phase")
    expect(!gate.ready(t2,true),"Duplicate prepare rejected")
    expect(gate.begin(true)==null,"Repeated clicks cannot open second player")
    gate.stop()
    gate.stop()
    expect(gate.phase==FocusAudioGate.Phase.IDLE,"Idempotent cancellation")
    expect(!gate.current(t2),"Stale prepared/focus callback invalidated")
    expect(!gate.ready(t2,true),"Gain or return will not resume")
    expect(FocusAudioGate.volume(Int.MIN_VALUE)==0f,"Clamp corrupt low pref")
    expect(FocusAudioGate.volume(Int.MAX_VALUE)==1f,"Clamp corrupt high pref")
    expect(FocusAudioGate.volume(0)==0f,"Silence")
    expect(FocusAudioGate.volume(FocusAudioGate.DEFAULT_VOLUME)==.6f,"Quiet default")
    expect(FocusAudioGate.volume(100)==1f,"Max never amplifies")
    for(v in 0..99)expect(FocusAudioGate.volume(v)<=FocusAudioGate.volume(v+1),"Monotonic slider")
    repeat(1000){
        val ticket=gate.begin(true)?:error("Explicit restart")
        expect(gate.current(ticket),"Fresh ticket on repeated play")
        gate.stop()
        expect(!gate.ready(ticket,true),"Prepared cancellation under repeated use")
    }
    // Reproduce the defect: system hides/detaches during a slider drag without
    // delivering onStopTrackingTouch. The last actual level must still survive.
    val volume=FocusVolumeDraft(60)
    volume.beginTouch()
    for(v in 59 downTo 17)expect(volume.change(v)==null,"Drag must not write per movement")
    expect(volume.finishTouch()==17,"Interrupted drag flushes its latest value on hide")
    expect(volume.finishTouch()==null,"Hidden then detached must not write twice")
    expect(volume.finishTouch(17)==null,"Late end-of-gesture callback does not duplicate write")
    expect(volume.finishTouch(89)==null,"Late stale bar value after hiding must not overwrite the committed level")
    expect(volume.change(35)==35,"Keyboard/TalkBack changes commit without touch start")
    expect(volume.change(35)==null,"Unchanged level does not write")
    volume.beginTouch()
    expect(volume.change(70)==null,"Next drag still coalesces")
    expect(volume.finishTouch(72)==72,"Normal release saves final native bar value")
    expect(volume.finishTouch()==null,"No idle disk write")
    expect(volume.change(-20)==0,"Clamp low corrupted level")
    expect(volume.change(200)==100,"Clamp high corrupted level")

    // A pending pause/end dialog must never act on a timer which finished, was
    // replaced, changed pause state, or was reset in the meantime.
    expect(FocusTimerIntent.matches(100L,7L,100L,7L),"Same visible timer may commit")
    expect(!FocusTimerIntent.matches(100L,7L,null,8L),"Natural completion invalidates dialog")
    expect(!FocusTimerIntent.matches(100L,7L,101L,9L),"Replacement timer protected")
    expect(!FocusTimerIntent.matches(100L,7L,100L,8L),"Pause/resume or same-wall sequence invalidates dialog")
    expect(!FocusTimerIntent.matches(100L,7L,101L,7L),"Different identity protected even if sequence equals")
    expect(!FocusTimerIntent.matches(100L,7L,null,7L),"Missing timer is never acted upon")
    expect(!FocusTimerIntent.matches(100L,7L,100L,0L),"Reset sequence invalidates old control")
    println("FOCUS AUDIO AND TIMER INTENT POLICY PASS: $passes assertions")
}
