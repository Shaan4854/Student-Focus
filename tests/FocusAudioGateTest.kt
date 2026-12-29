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
    println("FOCUS AUDIO PLAYER POLICY PASS: $passes assertions")
}
