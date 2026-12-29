package com.shaanguard.studyfocus

import android.content.Context
import java.util.TimeZone

/** Runs unchanged against both the archived baseline and candidate. */
fun main(){
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    val c=Context()
    val store=FocusStore.get(c)
    store.prefs.edit().putBoolean("consented",true).putBoolean("protection_enabled",true).apply()
    check(SessionStore.start(c,"Countdown","Maths",1))
    FixtureClock.advance(60_000L)
    check(SessionStore.snapshot(c)==null)
    check(SessionStore.entries(c).size==1)
    store.recordIntervention("com.example.fixture","BLOCK")
    check(store.interventionCountToday()==1)
    val correctWall=FixtureClock.wall
    // A large manual device-date error without elapsed time is not evidence for expiry.
    FixtureClock.wall+=400L*24*60*60_000L
    val saved=SessionStore.entries(c)
    store.recordIntervention("com.example.fixture","BLOCK")
    FixtureClock.wall=correctWall
    val count=store.interventionCountToday()
    val failed=mutableListOf<String>()
    if(saved.size!=1||SessionStore.entries(c).size!=1)failed+="manual future date erased study journal"
    if(count!=1)failed+="manual future date erased prior intervention day"
    if(failed.isNotEmpty())error(failed.joinToString("; "))
    println("LEGACY PUBLIC ENTRY CLOCK-JUMP REGRESSION PASS: 2/2")
}
