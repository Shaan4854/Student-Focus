package com.shaanguard.studyfocus

import com.shaanguard.studyfocus.PlannedStudyMinutes.Slot
import com.shaanguard.studyfocus.PlannedStudyMinutes.Summary
import java.time.LocalDate
import kotlin.random.Random

fun main(){
    var cases=0
    fun verify(label:String,ok:Boolean){cases++;check(ok){label}}
    fun eq(day:Int,slots:List<Slot>,expected:Summary?) =
        verify("$day: $slots expected $expected",PlannedStudyMinutes.forDay(slots,day)==expected)
    eq(1,emptyList(),Summary(0,0,0))
    eq(1,listOf(Slot(1,600,45)),Summary(45,0,1))
    eq(1,listOf(Slot(1,600,45),Slot(1,630,45)),Summary(75,15,2))
    eq(1,listOf(Slot(1,600,45),Slot(1,645,45)),Summary(90,0,2))
    eq(1,listOf(Slot(1,600,180),Slot(1,620,15),Slot(1,640,15)),Summary(180,30,3))
    eq(1,listOf(Slot(1,600,45),Slot(1,600,45)),Summary(45,45,2))
    eq(1,listOf(Slot(1,1000,45),Slot(1,600,45)),Summary(90,0,2))
    eq(2,listOf(Slot(1,1380,60)),Summary(0,0,1))
    eq(2,listOf(Slot(1,1380,90)),Summary(30,0,1))
    eq(7,listOf(Slot(7,1439,180)),Summary(1,0,1))
    eq(1,listOf(Slot(7,1439,180)),Summary(179,0,1))
    eq(1,listOf(Slot(7,1380,100),Slot(1,0,100)),Summary(100,40,2))
    eq(1,listOf(Slot(1,1430,60),Slot(6,1380,180)),Summary(10,0,2))
    eq(4,List(8){Slot(4,it*180,180)},Summary(1440,0,8))
    eq(1,listOf(Slot(2,600,30)),Summary(0,0,1))
    eq(0,emptyList(),null)
    eq(8,emptyList(),null)
    eq(1,listOf(Slot(8,600,25)),null)
    eq(1,listOf(Slot(1,-1,25)),null)
    eq(1,listOf(Slot(1,1440,25)),null)
    eq(1,listOf(Slot(1,600,0)),null)
    eq(1,listOf(Slot(1,600,181)),null)
    eq(1,List(51){Slot(1,600,25)},null)
    val random=Random(20261229)
    // Independent brute-force nominal weekly occupancy oracle. Each overlapping
    // assignment, including a midnight wrap, is counted once in the union.
    repeat(300){
        val slots=List(random.nextInt(51)){Slot(random.nextInt(1,8),random.nextInt(1440),random.nextInt(1,181))}
        val occupancy=IntArray(10080)
        for(slot in slots){
            val start=(slot.weekday-1)*1440+slot.start
            repeat(slot.length){occupancy[(start+it)%10080]++}
        }
        for(day in 1..7){
            val bucket=occupancy.copyOfRange((day-1)*1440,day*1440)
            val union=bucket.count{it>0}
            eq(day,slots,Summary(union,bucket.sum()-union,slots.size))
        }
    }
    // On days where civil-time and elapsed duration differ, today's *plan*
    // retains its nominal minutes. The helper has no timezone or timer input.
    for(day in listOf(LocalDate.parse("2026-03-08"),LocalDate.parse("2026-11-01"))){
        val weekday=day.dayOfWeek.value
        eq(weekday,listOf(Slot(weekday,90,120)),Summary(120,0,1))
    }
    println("PASS $cases checks; 2,100 independent nominal-week occupancy comparisons, explicit collisions/overnight/limits/DST nominal cases.")
}
