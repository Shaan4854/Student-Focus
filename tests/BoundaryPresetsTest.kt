package com.shaanguard.studyfocus
import java.time.ZoneId
import java.time.ZonedDateTime

fun main(){
    var checks=0
    fun checkCase(name:String,good:Boolean){check(good){name};checks++}
    val base=Rule(id=8,packageName="example.app",label="Example",mode="LIMIT",minutes=30,enabled=true)
    val study=BoundaryPresets.duringStudy.draft
    val morning=BoundaryPresets.morning.draft
    val bedtime=BoundaryPresets.bedtime.draft
    checkCase("three template drafts",BoundaryPresets.templates.size==3)
    checkCase("all defaults are valid",BoundaryPresets.templates.all{it.draft.valid})
    checkCase("during-study draft",study.focusOnly&&!study.window)
    checkCase("morning explicit 6–9",morning.window&&morning.start==360&&morning.end==540)
    checkCase("bedtime explicit overnight",bedtime.overnight&&bedtime.start==1320&&bedtime.end==420)
    checkCase("templates are all-days only editable choice",BoundaryPresets.templates.all{it.draft.days==127})
    val saved=study.apply(base)
    checkCase("no unrelated rule mutation",saved==base.copy(duringFocus=true,startMinute=0,endMinute=0,daysMask=127))
    checkCase("source draft immutable and independent",morning.copy(start=480).start==480&&morning.start==360)
    checkCase("editing existing saved fields",BoundaryPresets.fromRule(base.copy(duringFocus=true,startMinute=720,endMinute=800,daysMask=31))==BoundaryPresets.Draft(true,true,720,800,31))
    checkCase("all day normalized when custom off",bedtime.copy(window=false).apply(base).let{it.startMinute==0&&it.endMinute==0})
    checkCase("reject empty weekday",!bedtime.copy(days=0).valid)
    checkCase("reject malformed mask",!morning.copy(days=128).valid)
    checkCase("reject same endpoints when custom",!morning.copy(end=morning.start).valid)
    checkCase("reject invalid minutes",!morning.copy(start=-1).valid&&!morning.copy(end=1440).valid)
    checkCase("invalid draft can't apply",runCatching{morning.copy(days=0).apply(base)}.isFailure)
    checkCase("human overnight preview",bedtime.summary("Every day",Int::toString)=="Every day · 1320–420 (+1 day)")
    checkCase("during study preview",study.summary("Mon–Fri",Int::toString)=="Mon–Fri · all day · during active study")
    val monday=ZonedDateTime.parse("2027-01-04T23:00:00+05:30[Asia/Kolkata]")
    val oneNight=bedtime.copy(days=1).apply(base)
    checkCase("bedtime due Monday night",Rules.active(oneNight,monday,true))
    checkCase("overnight still due Tuesday 6 AM",Rules.active(oneNight,monday.plusHours(7),true))
    checkCase("exclusive boundary Tuesday 7 AM",!Rules.active(oneNight,monday.plusHours(8),true))
    checkCase("Tuesday night not selected",!Rules.active(oneNight,monday.plusDays(1),true))
    checkCase("study work only",Rules.active(saved,monday,true)&&!Rules.active(saved,monday,false))
    checkCase("morning excludes overnight",!Rules.active(morning.apply(base),monday,true))
    val threeTypes=BoundaryPresets.templates.map{it.draft.apply(base)}
    checkCase("all template application preserves existing id, target, enabled and behavior",threeTypes.all{it.id==base.id&&it.packageName==base.packageName&&it.mode==base.mode&&it.minutes==base.minutes&&it.enabled==base.enabled})
    checkCase("same day overlapping",PlannerOverlap.overlaps(1,600,40,1,630,25))
    checkCase("same day touching endpoints allowed",!PlannerOverlap.overlaps(1,600,30,1,630,25))
    checkCase("next day overnight overlapping",PlannerOverlap.overlaps(1,1380,120,2,0,25))
    checkCase("Sunday to Monday cyclical overlap",PlannerOverlap.overlaps(7,1380,120,1,0,25))
    checkCase("Monday to Sunday symmetry",PlannerOverlap.overlaps(1,0,25,7,1380,120))
    checkCase("week boundary touching endpoints",!PlannerOverlap.overlaps(7,1380,60,1,0,25))
    checkCase("reject invalid slot",runCatching{PlannerOverlap.overlaps(1,0,0,2,0,30)}.isFailure)
    println("PASS $checks boundary preset and planner overlap contracts")
}
