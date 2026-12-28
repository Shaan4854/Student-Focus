package com.shaanguard.studyfocus

fun main(){
    val m=FocusTimeline.MINUTE
    var checks=0
    fun verify(ok:Boolean,label:String){check(ok){label};checks++}
    fun p(t:Long)=FocusTimeline.at("Pomodoro",25*m,5*m,4,t)
    verify(p(0).remaining==25*m,"initial clock")
    verify(!p(25*m-1).rest&&p(25*m-1).remaining==1L,"last work millisecond")
    verify(p(25*m).rest&&p(25*m).remaining==5*m,"rest begins exactly")
    verify(p(30*m-1).study==25*m,"do not count break as work")
    verify(!p(30*m).rest&&p(30*m).round==2&&p(30*m).remaining==25*m,"second work begins exactly")
    verify(!p(115*m-1).completed&&p(115*m-1).round==4,"no final trailing break")
    verify(p(115*m).completed&&p(115*m).study==100*m,"pomodoro completes")
    verify(p(72*60*m).study==100*m,"return after three days never inflates work")
    verify(FocusTimeline.at("Pomodoro",m,m,1,m).completed,"one-round cycle")
    verify(FocusTimeline.at("Countdown",m,m,6,m).study==m,"countdown ignores rounds")
    verify(!FocusTimeline.at("Stopwatch",m,m,4,FocusTimeline.STOP_CAP-1).completed,"stopwatch near cap")
    verify(FocusTimeline.at("Stopwatch",m,m,4,FocusTimeline.STOP_CAP).completed,"stopwatch cap")
    verify(FocusTimeline.elapsed(5,100,120,true,false)==25L,"advance within boot")
    verify(FocusTimeline.elapsed(5,100,120,false,false)==null,"reboot cannot invent time")
    verify(FocusTimeline.elapsed(5,100,90,true,false)==null,"clock reset cannot invent time")
    verify(FocusTimeline.elapsed(5,100,0,false,true)==5L,"paused value stable across reboot")
    for(rounds in 1..8)for(w in listOf(1L,3L,13L))for(b in listOf(1L,2L,7L)){
        var prev=0L;val cap=w*rounds+b*(rounds-1)
        for(e in 0..cap+3){
            val phase=FocusTimeline.at("Pomodoro",w,b,rounds,e)
            val expected=(0 until rounds).sumOf{(e-it*(w+b)).coerceIn(0,w)}
            verify(phase.study==expected&&phase.study>=prev&&phase.study<=w*rounds,"reference accrual")
            verify(phase.completed==(e>=cap),"completion boundary")
            verify(if(phase.completed)phase.remaining==0L else phase.remaining in 1..phase.length,"phase deadline")
            prev=phase.study
        }
    }
    println("FOCUS CLOCK PASS: $checks actual Kotlin checks")
}
