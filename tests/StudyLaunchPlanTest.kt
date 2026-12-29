package com.shaanguard.studyfocus

import java.time.LocalDate

fun main(){
    var n=0
    fun checkThat(condition:Boolean, description:String){check(condition){description};n++}
    val today=LocalDate.of(2026,12,29)
    val modes=listOf("Countdown","Pomodoro","Stopwatch")
    for(m in modes)for(w in listOf(Int.MIN_VALUE,-1,0,1,15,25,45,170,180,181,Int.MAX_VALUE))
        for(b in listOf(-8,1,5,30,31,Int.MAX_VALUE))for(r in listOf(Int.MIN_VALUE,1,4,8,Int.MAX_VALUE)){
            val p=StudyLaunchPlan.normalized(m," Math ",w,b,r)
            checkThat(p.subject=="Math","trim")
            checkThat(p.work in 1..180&&p.rest in 1..30&&p.rounds in 1..8,"bounds")
            checkThat(m!="Pomodoro"||p.work*p.rounds+p.rest*(p.rounds-1)<=1440,"total limit")
            checkThat(p.withDuration(p.work)==p,"idempotent duration")
        }
    val draft=StudyLaunchPlan.draft(mapOf("quick_minutes" to 45))
    checkThat(draft.work==45 && draft.mode=="Countdown","legacy quick duration")
    checkThat(StudyLaunchPlan.draft(mapOf("quick_minutes" to "45","draft_mode" to "bad")).work==25,"bad config fallback")
    checkThat(StudyLaunchPlan.normalized("Stopwatch"," ",25,5,4).subject=="Independent study","blank")
    checkThat(StudyLaunchPlan.normalized("Countdown","x".repeat(80),25,5,4).subject.length==72,"subject bound")
    val sample=mapOf<String,Any>("last_started_id" to "verified-config-1","last_started_mode" to "Pomodoro","last_started_subject" to "Physics", "last_started_work" to 25,"last_started_rest" to 5,"last_started_rounds" to 4)
    val last=StudyLaunchPlan.lastStarted(sample)!!
    checkThat(last.configurationLabel()=="Pomodoro · 25 min work / 5 min rest × 4","truthful description")
    for(key in sample.keys)checkThat(StudyLaunchPlan.lastStarted(sample-key)==null,"incomplete last plan "+key)
    checkThat(StudyLaunchPlan.lastStarted(sample+("last_started_id" to ""))==null,"blank identity")
    checkThat(StudyLaunchPlan.lastStarted(sample+mapOf("last_started_work" to 180,"last_started_rest" to 30,"last_started_rounds" to 8))==null,"reject invalid saved plan")
    checkThat(StudyLaunchPlan.lastStarted(sample+("draft_subject" to "Biology"))==last,"draft not confused with prior launch")
    checkThat(!last.sameSession(last.copy(rest=3))&&!last.sameSession(last.copy(subject="Chemistry")),"real session config changed")
    checkThat(last.copy(mode="Countdown").sameSession(last.copy(mode="Countdown",rest=2,rounds=1)),"off-mode fields irrelevant")
    checkThat(last.copy(mode="Stopwatch").sameSession(last.copy(mode="Stopwatch",work=70,rest=2,rounds=1)),"no fictitious stopwatch plan duration")
    val future=ExplicitExamBlock("Next",today.plusDays(1),40)
    val later=ExplicitExamBlock("Later",today.plusDays(2),20)
    checkThat(explicitUpcomingExam(today,listOf(ExplicitExamBlock("Past",today.minusDays(1),10),later,future))==future,"choose earliest actual future")
    checkThat(explicitUpcomingExam(today,listOf(ExplicitExamBlock("Invalid",today,0),ExplicitExamBlock("",today,45)))==null,"no invented study blocks")
    checkThat(explicitUpcomingExam(today,emptyList())==null,"empty plan")
    checkThat(explicitUpcomingExam(today,listOf(future,ExplicitExamBlock("Current",today,15)))?.subject=="Current","include today")
    checkThat(future.plan().work==40&&future.plan().subject=="Next"&&future.reason(today).contains("40-min"),"use explicit chosen minutes")
    println("Study launch: $n assertions passed")
}
