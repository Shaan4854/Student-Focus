package com.shaanguard.studyfocus

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Random

/** Supplemental cross-zone oracle, compiled with the production Core.kt. */
fun main(){
 val zones=listOf("UTC","Asia/Kolkata","Asia/Kathmandu","Pacific/Chatham",
      "America/New_York","America/Santiago","Europe/Berlin","Africa/Casablanca",
      "Australia/Lord_Howe","Pacific/Auckland")
 val rng=Random(12042026L)
 var n=0
 fun checkCase(rule:Rule,now:ZonedDateTime,label:String){
   var boundary:ZonedDateTime?=null
   val before=Rules.active(rule,now,true)
   var cursor=now.truncatedTo(ChronoUnit.MINUTES)
   repeat(8*24*60+180){
       if(boundary==null){
         cursor=cursor.plusMinutes(1)
         if(Rules.active(rule,cursor,true)!=before) boundary=cursor
       }
   }
   val actual=Rules.nextBoundary(rule,now)
   check(actual?.toInstant()==boundary?.toInstant()) {
      "$label: ${now.zone} $now rule=$rule expected=$boundary got=$actual"
   }
   n++
 }
 for(zone in zones){
   // Time windows around modern March/October seasonal transitions and non-hour time zones.
   for(i in 0 until 60){
     val anchor=ZonedDateTime.of(2027,
        if(i%2==0)3 else 10, 6+rng.nextInt(24),12,0,0,0,ZoneId.of(zone))
        .plusMinutes(rng.nextInt(20_000).toLong())
        .plusSeconds(rng.nextInt(60).toLong())
     val start=rng.nextInt(1440)
     val end=if(i%7==0)start else rng.nextInt(1440)
     val rule=Rule(packageName="com.example.fixture",daysMask=1+rng.nextInt(127),
        startMinute=start,endMinute=end,duringFocus=(i%3==0))
     checkCase(rule,anchor,"case $i")
   }
 }
 println("PASS $n additional independent elapsed-minute schedule oracles across ${zones.size} zones")
}
