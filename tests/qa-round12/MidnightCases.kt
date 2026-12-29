// The harness appends this to the production reader/evaluator with deterministic Android ports.
fun main() {
 val M=60_000L;val anchor=10L*M;var pass=0;var fail=0
 fun t(label:String,f:()->Boolean){val r=runCatching(f);if(r.getOrDefault(false))pass++ else {fail++;println("FAIL $label ${r.exceptionOrNull()?.message?:""}")}}
 fun e(time:Long,k:Int,p:String?=TARGET,c:String?="Player")=UsageEvents.Event(k,time,p,c)
 fun z(s:String)=ZonedDateTime.parse(s)
 fun startTime(day:ZonedDateTime)=day.toInstant().toEpochMilli()
 fun setup(day:ZonedDateTime,offset:Long=0):Harness {
  SystemClock.now=anchor+offset;TestClock.base=day.minusNanos(anchor*1_000_000L)
  return Harness().apply{byPkg=mapOf(TARGET to listOf(Rule(id=111,mode="LIMIT",minutes=1,packageName=TARGET)))}
 }
 fun due(h:Harness)=h.main.jobs.singleOrNull{it.runnable===h.check}?.at
 for(api in listOf(28,30,35)) {
  Build.VERSION.SDK_INT=api
  // Ordinary midnight, non-integer offset, a midnight DST gap, and a skipped calendar date.
  val days=listOf(z("2026-12-30T00:00Z"),z("2026-12-30T00:00+05:30[Asia/Kolkata]"),
    java.time.LocalDate.of(2025,9,7).atStartOfDay(java.time.ZoneId.of("America/Santiago")),
    java.time.LocalDate.of(2011,12,31).atStartOfDay(java.time.ZoneId.of("Pacific/Apia")))
  for(day in days){
   val T=startTime(day);val seq=listOf(e(T-2*M,1))
   val h=setup(day,-5);h.manager.sequence=seq;h.state(TARGET);h.main.advance(0)
   val p="$api ${day.zone}"
   t("$p yesterday is over budget"){h.shown&&due(h)==anchor}
   h.main.advance(5)
   t("$p midnight unlocks yesterday's rule"){!h.shown}
   t("$p reader exposes legitimate 0 for ongoing selected app"){UsageReader.usedTodayMs(h,TARGET)==0L}
   val reads=h.manager.reads
   t("$p next callback is today's quota, not tomorrow"){due(h)==anchor+M}
   h.main.advance(M-1);t("$p before quota stays open"){!h.shown}
   h.main.advance(1);t("$p quota is enforced without a new app interaction"){h.shown&&h.selectedRule==111L}
   t("$p no further provider scan/polling while still proven"){h.manager.reads==reads}
   h.foreground(HOME);h.state(HOME);h.main.advance(0)
   t("$p leaving target clears overlay and quota jobs"){!h.shown&&h.observed==null&&h.main.jobs.isEmpty()}
   // Two seconds AFTER midnight already has a positive interval; no source fallback needed.
   val later=setup(day,2000);later.manager.sequence=seq;later.state(TARGET);later.main.advance(0)
   t("$p ordinary positive baseline schedules the same 1-minute boundary"){!later.shown&&due(later)==anchor+M}
   t("$p normal positive reader"){UsageReader.usedTodayMs(later,TARGET)==2000L}
  }
  // Same instant, civil day changes on a zone switch. Yesterday's exhausted sample must drop.
  run {
   val indian=days[1];val instant=startTime(indian);val h=setup(indian.withZoneSameInstant(java.time.ZoneOffset.UTC))
   h.manager.sequence=listOf(e(instant-2*M,1));h.state(TARGET);h.main.advance(0)
   t("$api UTC sample exhausted before timezone change"){h.shown}
   TestClock.base=TestClock.base.withZoneSameInstant(indian.zone);h.broadcast(Intent.ACTION_TIMEZONE_CHANGED);h.main.advance(0)
   t("$api zone change to exactly midnight gives a fresh quota deadline"){!h.shown && due(h)==anchor+M}
   h.main.advance(M);t("$api shifted-zone budget recognized without extra input"){h.shown}
  }
  // An earlier end to the time window remains authoritative over a later LIMIT.
  run {
   val day=days[0];val h=setup(day);h.byPkg=mapOf(TARGET to listOf(Rule(id=7,mode="LIMIT",minutes=2,
     packageName=TARGET,startMinute=0,endMinute=1)));h.manager.sequence=listOf(e(startTime(day)-M,1))
   h.state(TARGET);h.main.advance(0);t("$api schedule-end earlier than quota remains first"){!h.shown && due(h)==anchor+M}
   h.main.advance(2*M);t("$api no quota intervention outside schedule"){!h.shown}
  }
  val day=days[1];val T=startTime(day)
  fun checkNull(label:String,seq:List<UsageEvents.Event>?,config:(Harness)->Unit={}){
   val h=setup(day);h.manager.sequence=seq;config(h)
   t("$api $label, usage stays unknown"){UsageReader.usedTodayMs(h,TARGET)==null}
   h.state(TARGET);h.main.advance(0);h.main.advance(M)
   t("$api $label, no quota intervention"){!h.shown}
  }
  checkNull("no events",emptyList());checkNull("no provider",null)
  checkNull("other package only",listOf(e(T-M,1,OTHER)))
  checkNull("only closing event",listOf(e(T-3,2)))
  checkNull("paused before day",listOf(e(T-M,1),e(T-1,2)))
  checkNull("stopped before day",listOf(e(T-M,1),e(T-1,23)))
  checkNull("screen off",listOf(e(T-M,1),e(T-1,16,null,null)))
  checkNull("visible keyguard",listOf(e(T-M,1),e(T-1,17,null,null)))
  checkNull("device shutdown/boot",listOf(e(T-M,1),e(T-3,26,null,null),e(T-1,27,null,null)))
  checkNull("class unavailable",listOf(e(T-M,1,TARGET,null)))
  checkNull("outside lookback",listOf(e(T-7*60*M,1)))
  checkNull("usage access denied",listOf(e(T-M,1))){it.ops.allow=false}
  checkNull("user data locked",listOf(e(T-M,1))){it.user.isUserUnlocked=false}
  checkNull("provider exception",listOf(e(T-M,1))){it.manager.error=true}
  val h=setup(day);h.manager.sequence=listOf(e(T-M,1));h.focused=OTHER;h.activeRoot=OTHER;h.state(TARGET);h.main.advance(0)
  t("$api mismatched live window cannot seed or block"){!h.shown&&h.manager.reads==0}
  val stop=setup(day);stop.manager.sequence=listOf(e(T-M,1));stop.state(TARGET);stop.main.advance(0)
  stop.ops.allow=false;stop.main.advance(M);t("$api revoked permission at deadline fails open"){!stop.shown}
  val lock=setup(day);lock.manager.sequence=listOf(e(T-M,1));lock.state(TARGET);lock.main.advance(0)
  lock.interactiveNow=false;lock.broadcast(Intent.ACTION_SCREEN_OFF);lock.main.advance(M)
  t("$api screen-off cancels carry and all outstanding work"){!lock.shown&&lock.observed==null&&lock.main.jobs.isEmpty()}
  val now=setup(day);now.manager.sequence=listOf(e(T-M,1))
  t("$api all-app Insights never invents a zero-row usage chart"){UsageReader.today(now)==null}
 }
 println("Matched midnight accounting: $pass/${pass+fail} assertions, $fail failed (synthetic OS events; real reader/guard code).")
 check(fail==0)
}
