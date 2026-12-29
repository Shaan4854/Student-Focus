// This test body is appended to the unchanged production evaluator by repro-pause.py.
fun main(){
 var pass=0;var fail=0
 val M=60_000L;val CLOCK="guard_pause_clock_v1";val WALL="pause_until_wall"
 fun t(label:String,fn:()->Boolean){val r=runCatching(fn);if(r.getOrDefault(false))pass++ else{fail++;println("FAIL $label "+(r.exceptionOrNull()?.message?:""))}}
 fun wall()=TestClock.now().toInstant().toEpochMilli()
 fun live():Harness {SystemClock.now=60*M;LocalRetention.key="boot:41";TestClock.base=ZonedDateTime.parse("2026-12-28T12:00:30Z")
  return Harness().apply{byPkg=mapOf(TARGET to listOf(Rule(id=1,packageName=TARGET)));state(TARGET);check(shown)}}
 fun remain(d:Long)=(d-wall()).coerceAtLeast(0)
 fun check(label:String,h:Harness,expected:Long) {
  t("$label service / exact scheduled delay"){h.tick();(h.shown==(expected==0L)) && if(expected>0L)h.main.jobs.singleOrNull{it.runnable===h.check}?.at==SystemClock.now+expected else true}
  t("$label settings and diagnostics agree"){remain(h.uiDeadline())==expected&&remain(h.statusDeadline())==expected}
 }
 fun start(h:Harness,duration:Long){if(duration==5*M)h.overlayPause()else h.settingsTap(false);h.tick()}
 for(d in listOf(5*M,15*M)) {
  for(hours in listOf(0L,3L,-3L)) {
   val h=live();start(h,d);check("$d start",h,d);SystemClock.now+=M;TestClock.base=TestClock.base.plusHours(hours)
   h.broadcast(Intent.ACTION_TIME_CHANGED);check("$d clock delta $hours",h,d-M)
   SystemClock.now+=d-M-1;check("$d before expiry",h,1L);SystemClock.now++;check("$d nominal exact expiry",h,0L)
   TestClock.base=TestClock.base.minusDays(1);check("$d no expired-break resurrection",h,0L)
  }
  val h=live();start(h,d);TestClock.base=TestClock.base.minusHours(9);h.settingsTap(true);check("$d immediate explicit resume after shift",h,0L)
  val old=live();start(old,d);SystemClock.now+=M;val copy=old.prefs().toMap()
  fun reopen(values:Map<String,Any>)=Harness().apply{byPkg=mapOf(TARGET to listOf(Rule(id=1,packageName=TARGET)));prefs().putAll(values);state(TARGET)}
  TestClock.base=TestClock.base.plusDays(3);check("$d same-boot process restoration",reopen(copy),d-M)
  LocalRetention.key="boot:42";SystemClock.now=M/2
  val booted=reopen(copy);check("$d reboot upper bound independent of wall",booted,d-M/2)
  SystemClock.now=d;check("$d reboot bound expires",booted,0)
  LocalRetention.key="boot:43";SystemClock.now=3000;check("$d settled break stays expired on further boot",reopen(booted.prefs()),0)
 }
 run{val h=live();start(h,5*M);LocalRetention.key="boot:42";SystemClock.now=M;check("first observed reboot keeps at most four minutes",h,4*M)
  LocalRetention.key="boot:43";SystemClock.now=M;check("next observed reboot only carries the remaining bound",h,3*M)}
 for(raw in listOf(null,"invalid","%END%|0|-10|boot:41","%END%|0|99999999|boot:41","%END%|0|100000|not-a-boot","999|0|123|boot:41",1L)){
  val h=live();val until=wall()+12345;h.prefs()[WALL]=until
  if(raw!=null)h.prefs()[CLOCK]=if(raw is String)raw.replace("%END%",until.toString())else raw
  check("legacy/corrupt fallback $raw",h,12345);SystemClock.now+=2345;TestClock.base=TestClock.base.plusDays(12)
  check("adopted remaining duration survives new wall $raw",h,10000)
 }
 run{val h=live();h.prefs()[WALL]=wall()-1;check("expired legacy not restarted",h,0L)}
 run{val h=live();h.prefs()[WALL]="bad";check("unreadable main marker bounded recovery",h,15*M);h.settingsTap(true);check("explicit recovery for corrupt marker",h,0L)}
 run{val h=live();h.prefs()[WALL]=wall()+30*24*60*M;check("implausible legacy capped",h,15*M);SystemClock.now+=15*M;check("legacy recovery bounded",h,0)}
 for(reboot in listOf(false,true)){
  val h=live();LocalRetention.key="process:00000000-0000-4000-8000-000000000001";start(h,5*M)
  LocalRetention.key="process:00000000-0000-4000-8000-000000000002";SystemClock.now=if(reboot)M else 61*M
  TestClock.base=TestClock.base.plusDays(7);check("unknown boot process $reboot",h,4*M)
 }
 run{val h=live();start(h,5*M);val writes=h.store.prefs.writes
  repeat(100){h.uiDeadline();h.statusDeadline();h.tick()}
  t("100 repeated checks do not write / no additional scheduled job"){h.store.prefs.writes==writes && h.main.jobs.size==1}
 }
 println("Pause coverage: $pass/${pass+fail}, failed=$fail (production expressions, host fixtures)")
 kotlin.check(fail==0)
}
