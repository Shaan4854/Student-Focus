package com.shaanguard.studyfocus

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Distinct, deterministic oracle for several simultaneous rules around boundaries.
 * Compiles the actual Core.kt; not Android alarms/Handler runtime evidence.
 */
fun main() {
    val base=Rule(packageName="com.example.fixture")
    fun t(s:String)=ZonedDateTime.parse(s)
    var n=0
    fun eq(a:Any?,b:Any?,label:String){n++;check(a==b){"$label: actual=$a expected=$b"}}
    val a=base.copy(id=1,startMinute=22*60,endMinute=2*60,daysMask=1)
    val b=base.copy(id=2,mode="LIMIT",startMinute=23*60,endMinute=60,daysMask=1)
    val c=base.copy(id=3,mode="DELAY",startMinute=0,endMinute=0,daysMask=2)
    val d=base.copy(id=4,duringFocus=true,startMinute=30,endMinute=90,daysMask=2)
    val rules=listOf(a,b,c,d)
    // Independent description: rule masks specify Monday/Tuesday; overnight continuations are Monday.
    val composite=listOf(
        Triple("2026-12-28T21:59Z","2026-12-28T22:00Z",emptySet<Long>()),
        Triple("2026-12-28T22:00Z","2026-12-28T23:00Z",setOf(1L)),
        Triple("2026-12-28T23:00Z","2026-12-29T00:00Z",setOf(1L,2L)),
        Triple("2026-12-29T00:00Z","2026-12-29T00:30Z",setOf(1L,2L,3L)),
        Triple("2026-12-29T00:30Z","2026-12-29T01:00Z",setOf(1L,2L,3L,4L)),
        Triple("2026-12-29T01:00Z","2026-12-29T01:30Z",setOf(1L,3L,4L)),
        Triple("2026-12-29T01:30Z","2026-12-29T02:00Z",setOf(1L,3L)),
        Triple("2026-12-29T02:00Z","2026-12-30T00:00Z",setOf(3L)),
        Triple("2026-12-30T00:00Z","2027-01-04T22:00Z",emptySet<Long>())
    )
    for((time,next,active) in composite){
        val now=t(time)
        eq(rules.filter{Rules.active(it,now,true)}.map{it.id}.toSet(),active,"$time all active modes")
        eq(rules.mapNotNull{Rules.nextBoundary(it,now)}.minOrNull()?.toInstant(),t(next).toInstant(),"$time earliest deadline")
        eq(rules.filter{Rules.active(it,now,false)}.map{it.id}.toSet(),active.minus(4L),"$time break/paused gate")
    }
    val apia=base.copy(startMinute=600,endMinute=720,daysMask=16)
    eq(Rules.nextBoundary(apia,t("2011-12-29T10:00-10:00[Pacific/Apia]"))?.toInstant(),
        t("2012-01-06T10:00+14:00[Pacific/Apia]").toInstant(),"Entire skipped civil day doesn't fire")
    // Check modern DST transitions (including a non-hour shift and non-integral timezones)
    // with an independent weekday/hour predicate and elapsed-time oracle.
    fun expected(rule:Rule,now:ZonedDateTime):Boolean {
        val m=now.hour*60+now.minute
        val day=now.dayOfWeek.value-1
        fun has(d:Int)=rule.daysMask and (1 shl (d+7)%7)!=0
        if(rule.startMinute==rule.endMinute)return has(day)
        if(rule.startMinute<rule.endMinute)return has(day)&&m>=rule.startMinute&&m<rule.endMinute
        return (has(day)&&m>=rule.startMinute)||(has(day-1)&&m<rule.endMinute)
    }
    val zones=listOf("Australia/Lord_Howe","Pacific/Chatham","America/St_Johns","Africa/Casablanca","America/Santiago","Europe/Dublin")
    for(name in zones){
      val z=ZoneId.of(name)
      val jan=ZonedDateTime.of(2027,1,1,0,0,0,0,z).toInstant()
      var query=jan
      for(idx in 0 until 2){
       val tr=z.rules.nextTransition(query) ?: break
       query=tr.instant.plusSeconds(1)
       val anchor=tr.instant.atZone(z).minusMinutes(60)
       val minute=tr.dateTimeBefore.hour*60+tr.dateTimeBefore.minute
       val masks=setOf(127,1 shl (anchor.dayOfWeek.value-1))
       for(mask in masks)for(s in listOf((minute+1410)%1440,minute,(minute+30)%1440))for(e in listOf(s,(s+20)%1440,(s+720)%1440)){
          val r=base.copy(mode="LIMIT",startMinute=s,endMinute=e,daysMask=mask)
          val before=expected(r,anchor)
          eq(Rules.active(r,anchor,true),before,"$name independent active")
          var cursor=anchor.truncatedTo(ChronoUnit.MINUTES)
          var found:ZonedDateTime?=null
          repeat(8*24*60+180){
            if(found==null){
              cursor=cursor.plusMinutes(1)
              if(expected(r,cursor)!=before)found=cursor
            }
          }
          eq(Rules.nextBoundary(r,anchor)?.toInstant(),found?.toInstant(),"$name $anchor mode LIMIT rule=$r")
       }
      }
    }
    println("PASS $n composite-schedule/DST/date-line assertions (host; not actual Handler)")
}
