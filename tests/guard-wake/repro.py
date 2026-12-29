#!/usr/bin/env python3
"""Actual production ordinary event, proof-decision, deadline, power gate and broadcast filter
snippets with deterministic clocks, registered broadcast dispatch and synthetic proof results.
Whole evaluator body reused (only wall-clock source replaced). NOT Android device QA."""
import argparse, importlib.util, pathlib, re, subprocess, tempfile

def extract(s,key):
 a=s.index(key);i=s.index("{",a);depth=0
 for j in range(i,len(s)):
  if s[j]=="{":depth+=1
  elif s[j]=="}":
   depth-=1
   if depth==0:return s[a:j+1]
 raise ValueError(key)

def code(source,harness):
 spec=importlib.util.spec_from_file_location("orig",harness)
 m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
 raw=(source/"GuardService.kt").read_text()
 s=m.code(raw)
 # Preserve original production routing and recovery snippets; replace only their
 # previous simplified evaluator and OS stubs with this scenario's deterministic versions.
 s=s[:s.index("fun main(){")]
 s=s.replace("package com.shaanguard.studyfocus","package com.shaanguard.studyfocus\nimport java.time.ZonedDateTime\nimport java.time.LocalDate")
 s=s.replace('class PowerManager(val isPowerSaveMode:Boolean)','''
class PowerManager(private val h:Harness){
 val isPowerSaveMode:Boolean get(){if(h.modeFault)throw IllegalStateException("power mode");return h.powerSave}
 val isInteractive:Boolean get(){if(h.powerReadFault)throw IllegalStateException("power read");return h.interactiveNow}
}
class KeyguardManager(private val h:Harness){
 val isKeyguardLocked:Boolean get(){if(h.keyReadFault)throw IllegalStateException("key read");return h.locked}
}
class Prefs(private val h:Harness){
 val data=mutableMapOf<String,Any>()
 var writes=0
 fun edit()=Edit(this)
 class Edit(val p:Prefs){
  val changes=mutableMapOf<String,Any>()
  fun putLong(k:String,v:Long)=apply{changes[k]=v}
  fun putString(k:String,v:String)=apply{changes[k]=v}
  fun apply(){p.data.putAll(changes);p.writes++}
 }
 fun getString(k:String,d:String?):String?=data[k]?.let{it as String}?:d
 fun unregisterOnSharedPreferenceChangeListener(o:Any){if(h.unregisterFault)throw IllegalStateException("unregister")}

 fun getBoolean(k:String,d:Boolean):Boolean{if(h.prefsFault)throw IllegalStateException("prefs");return data[k] as? Boolean ?: when(k){"consented","protection_enabled"->h.allowedNow;else->d}}
 fun getLong(k:String,d:Long):Long{if(h.prefsFault)throw IllegalStateException("prefs");return data[k]?.let{it as Long}?:d}
}
class Store(val prefs:Prefs)
object TestClock {var base=ZonedDateTime.parse("2026-12-28T12:00:30Z");fun now()=base.plusNanos(SystemClock.now*1_000_000L)}
class Intent(val action:String?){
 companion object{
  const val ACTION_SCREEN_OFF="screen_off";const val ACTION_SCREEN_ON="screen_on"
  const val ACTION_USER_PRESENT="user_present";const val ACTION_DATE_CHANGED="date"
  const val ACTION_TIME_CHANGED="time";const val ACTION_TIMEZONE_CHANGED="zone"
 }
}
class IntentFilter{val actions=mutableSetOf<String>();fun addAction(a:String){actions.add(a)}}
class Context
open class BroadcastReceiver{open fun onReceive(context:Context?,intent:Intent?){}}
object ProtectionRuntime{var signals=0;var disconnects=0;fun signal(){signals++};fun disconnect(t:Long){disconnects++}}
class AppOpsManager{fun stopWatchingMode(o:Any){}}

class Rect
object GranularClassifier {const val YOUTUBE="com.google.android.youtube";data class Match(val clip:Boolean=false,val home:Boolean=false,val rule:Long?=null)}
class Phase(val rest:Boolean=false,val remaining:Long=20_000L,val round:Int=1)
class Focus(val paused:Boolean=false,val phase:Phase=Phase(),val startWall:Long=100L)
object SessionStore{fun snapshot(h:Harness):Focus?=h.focus}
''')
 s=s.replace('var jobs=mutableListOf<Job>();var serial=0','var jobs=mutableListOf<Job>();var serial=0;var reject=false')
 s=s.replace('fun postDelayed(r:Runnable,ms:Long):Boolean {jobs.add','fun postDelayed(r:Runnable,ms:Long):Boolean {if(reject)return false;jobs.add')
 s=s.replace('fun removeCallbacks(r:Runnable){jobs.removeAll{it.runnable===r}}','fun removeCallbacks(r:Runnable){jobs.removeAll{it.runnable===r}};fun removeCallbacksAndMessages(o:Any?){jobs.clear()}')
 s=s.replace('const val TARGET="fixture.youtube"','const val TARGET="com.google.android.youtube"')
 s=s.replace('var byPkg=mapOf(TARGET to listOf(1),OTHER to listOf(2))','var byPkg=mapOf(TARGET to listOf(Rule(id=1,packageName=TARGET)),OTHER to listOf(Rule(id=2,packageName=OTHER)))')
 s=s.replace('var allowedNow=true;var interactiveNow=true;var powerSave=false;var eligibility=true','''
 var allowedNow=true;var interactiveNow=true;var powerSave=false;var eligibility=true
 var connected=true;var locked=false;var powerLookupFault=false;var keyLookupFault=false
 var healthFault=false;var unregisterFault=false;var receiverRegistered=true;var watchingOps=true;var protectionToken=1L
 val opsListener=Any()
 fun healthChanged(){if(healthFault)throw IllegalStateException("health write")}
 fun unregisterReceiver(r:BroadcastReceiver){}
 var powerReadFault=false;var keyReadFault=false;var prefsFault=false;var modeFault=false
 var usageInvalidations=0;var usageValue:Long?=null;var proofDelay=0L;var scheduledProof=false
 var focus:Focus?=null
 val store=Store(Prefs(this))
 fun prefs()=store.prefs.data
 var selectedRule:Long?=null
''')
 s=s.replace('val check=Runnable{}','val check=Runnable{evaluate()}')
 gates=raw[raw.index("    private fun allowed("):raw.index("    private fun reload(")].strip()
 s=s.replace("    fun allowed()=allowedNow\n    fun interactive()=interactiveNow",gates)
 s=s.replace('fun getSystemService(k:Class<PowerManager>)=PowerManager(powerSave)','''
 @Suppress("UNCHECKED_CAST") fun<T>getSystemService(k:Class<T>):T=when(k){
  PowerManager::class.java->{if(powerLookupFault)throw IllegalStateException("power lookup");PowerManager(this) as T}
  KeyguardManager::class.java->{if(keyLookupFault)throw IllegalStateException("key lookup");KeyguardManager(this) as T}
  AppOpsManager::class.java->AppOpsManager() as T
  else->error("unexpected service")
 }
''')
 s=s.replace('fun invalidateUsage(){}','fun invalidateUsage(){usageInvalidations++}')
 s=s.replace('fun dismiss(){shown=false}','fun dismiss(){shown=false;selectedRule=null}')
 start=s.index("    // Only the explicit conditional")
 end=s.index("    fun state(",start)
 evaluate=extract(raw,"    private fun evaluate(")
 assert 'val now = ZonedDateTime.now()' in evaluate
 evaluate=evaluate.replace('val now = ZonedDateTime.now()','val now = TestClock.now()')
 receiver=extract(raw,"    private val receiver: BroadcastReceiver" if "    private val receiver:" in raw else "    private val receiver = object : BroadcastReceiver()")
 filter=extract(raw,"val f = IntentFilter().apply")
 stop=extract(raw,"    private fun stopInternal(")
 s=s[:start]+'''
    private data class WindowProof(val rect:Rect,val content:GranularClassifier.Match,val structureIncomplete:Boolean=false)
    private fun proof(pkg:String,checks:List<Rule>,probeEntry:Boolean):WindowProof?{
        proofs++;SystemClock.now+=proofDelay
        return if(proofAvailable&&focused==pkg)WindowProof(Rect(),GranularClassifier.Match(clip=dedicated,home=dedicated))
        else {GuardDiagnosticProbe.record(if(focused!=pkg)GuardProbeReason.PACKAGE_MISMATCH else GuardProbeReason.ROOT_UNAVAILABLE,probeEntry);null}
    }
    private fun show(pkg:String,r:Rule,rect:Rect,strictWork:StrictFocus.Work?){
        shown=true;selectedRule=r.id
    }
    private fun usage(pkg:String,date:LocalDate,now:Long,midnight:Long,retryUnknown:Boolean)=usageValue
    fun tick()=evaluate()
''' + evaluate + "\n"+receiver+"\n"+stop+'''
    fun actions():Set<String>{
''' + filter + '''
        return f.actions
    }
    fun broadcast(action:String) {if(action in actions())receiver.onReceive(null,Intent(action))}
    fun deliverStale(action:String) {receiver.onReceive(null,Intent(action))}
    fun stopNow()=stopInternal()
''' + s[end:]
 s += "\n"+extract((source/"GranularClassifier.kt").read_text(),"internal object GuardEdges")
 if (source/"GuardPause.kt").is_file():
  adapter=(source/"GuardPause.kt").read_text().split("internal object GuardPause",1)[1]
  # Android context/prefs are represented by the existing host ports. The duration,
  # decision, metadata and migration code are not changed.
  s+= "\nobject LocalRetention {var key=\"boot:41\";fun boot(c:Harness)=key}\ninternal object GuardPause"+adapter.replace(": Context",": Harness").replace(": SharedPreferences",": Prefs")
 return s+'''
fun main(){
 var passed=0;var failed=0
 fun t(label:String,body:()->Boolean){val r=runCatching{body()};if(r.getOrDefault(false))passed++ else{failed++;println("FAIL "+label+(r.exceptionOrNull()?.let{" ("+it.javaClass.simpleName+")"}?:""))}}
 fun fresh(rule:Rule=Rule(id=1,packageName=TARGET)):Harness{
   SystemClock.now=0;ProtectionRuntime.signals=0;ProtectionRuntime.disconnects=0;TestClock.base=ZonedDateTime.parse("2026-12-28T12:00:30Z")
   val h=Harness();h.byPkg=mapOf(TARGET to listOf(rule),OTHER to listOf(Rule(id=2,packageName=OTHER)))
   return h
 }
 fun live(rule:Rule=Rule(id=1,packageName=TARGET)):Harness {val h=fresh(rule);h.state(TARGET);check(h.shown);return h}
 fun scheduled()=Rule(id=1,packageName=TARGET,startMinute=12*60+1,endMinute=12*60+2,daysMask=1)
 fun off(h:Harness){h.interactiveNow=false;h.broadcast(Intent.ACTION_SCREEN_OFF)}
 run{
  val h=live();off(h)
  t("screen off immediately cancels proven observation and deadlines",{!h.shown&&h.observed==null&&h.main.jobs.isEmpty()})
  h.interactiveNow=true
  t("registered interactive wake cue alone rediscovers due target",{h.broadcast(Intent.ACTION_SCREEN_ON);h.shown&&h.observed==TARGET})
 }
 run{
  val h=live();off(h);h.interactiveNow=true;h.locked=true
  h.broadcast(Intent.ACTION_SCREEN_ON)
  t("screen on while keyguard locked never enforces",{!h.shown&&h.observed==null})
  h.locked=false;h.broadcast(Intent.ACTION_USER_PRESENT)
  t("normal user-present unlock still recovers",{h.shown})
 }
 run{
  val h=live();off(h);h.interactiveNow=true;h.allowedNow=false
  h.broadcast(Intent.ACTION_SCREEN_ON)
  t("screen-on can't restore revoked opt-in",{!h.shown&&h.observed==null&&h.main.jobs.isEmpty()})
 }
 run{
  val h=live();off(h);h.interactiveNow=true;h.foreground(SETTINGS)
  h.broadcast(Intent.ACTION_SCREEN_ON)
  t("screen on in stock settings safe",{!h.shown&&h.observed==null})
 }
 run{
  val h=live();off(h);h.interactiveNow=true;h.activeRoot=null
  h.broadcast(Intent.ACTION_SCREEN_ON)
  t("unknown active root on wake remains unblocked without polling",{!h.shown&&h.main.jobs.isEmpty()})
 }
 run{
  val h=fresh(scheduled());h.state(TARGET)
  t("inactive upcoming schedule installs exactly one real deadline",{!h.shown&&h.main.jobs.size==1&&h.main.jobs.single().at==30_000L})
  h.main.advance(30_000L)
  t("ordinary timed rule starts without a new accessibility event",{h.shown&&h.main.jobs.size==1})
  h.main.advance(60_000L)
  t("ordinary timed rule ends without a new accessibility event",{!h.shown})
 }
 run{
  val h=fresh(scheduled());h.state(TARGET);val old=h.main.jobs.single().runnable
  TestClock.base=ZonedDateTime.parse("2026-12-28T12:01:10Z")
  h.broadcast(Intent.ACTION_TIME_CHANGED)
  t("time change invalidates cached schedule and re-arms proper end",{h.shown&&h.main.jobs.size==1&&h.main.jobs.single().at==50_000L})
  TestClock.base=TestClock.base.plusDays(1);h.broadcast(Intent.ACTION_DATE_CHANGED)
  t("date change removes expired weekday block",{!h.shown&&h.main.jobs.size==1})
  TestClock.base=ZonedDateTime.parse("2026-12-28T12:01:10+05:30[Asia/Kolkata]")
  h.broadcast(Intent.ACTION_TIMEZONE_CHANGED)
  t("zone change re-evaluates local schedule rather than old deadline",{h.shown&&h.main.jobs.size==1&&h.main.jobs.single().at==50_000L})
  TestClock.base=TestClock.base.withZoneSameInstant(java.time.ZoneId.of("UTC"))
  h.broadcast(Intent.ACTION_TIMEZONE_CHANGED)
  t("same instant different local time clears block",{!h.shown})
 }
 run{
  val h=live();val signalCount=ProtectionRuntime.signals;val readCount=h.rootReads
  h.current=null;h.connected=false
  h.deliverStale(Intent.ACTION_TIME_CHANGED)
  t("stale receiver from disconnected generation does no work or signal",{ProtectionRuntime.signals==signalCount&&h.rootReads==readCount})
 }
 run{
  val h=live();h.healthFault=true
  t("service unbind still releases overlay when health preference write fails",{h.stopNow();!h.shown&&h.observed==null&&!h.connected&&h.main.jobs.isEmpty()&&ProtectionRuntime.disconnects==1})
 }
 run{
  val h=live();h.unregisterFault=true
  t("service unbind still releases overlay when preference unregister fails",{h.stopNow();!h.shown&&h.observed==null&&!h.connected&&h.main.jobs.isEmpty()&&ProtectionRuntime.disconnects==1})
 }
 run{
  val h=live();val signalCount=ProtectionRuntime.signals
  val replacement=fresh();replacement.state(TARGET);h.current=replacement;h.connected=true
  h.deliverStale(Intent.ACTION_SCREEN_ON)
  t("retired receiver with newer connected owner cannot trigger work",{ProtectionRuntime.signals==signalCount&&replacement.shown})
 }
 run{
  val h=live();off(h);h.interactiveNow=true;h.activeRoot=TARGET;h.focused=SETTINGS
  h.broadcast(Intent.ACTION_SCREEN_ON)
  t("screen-on stale active-root package is not positive foreground proof",{!h.shown})
  h.main.advance(240)
  t("one bounded retry with mismatched foreground still cannot block Settings",{!h.shown})
 }
 run{
  val h=live();h.allowedNow=false;h.foreground(SETTINGS);h.state(SETTINGS)
  t("revoked opt-in plus stock Settings event immediately releases old overlay",{!h.shown&&h.observed==null&&h.main.jobs.isEmpty()})
 }
 run{
  val h=live();h.powerLookupFault=true
  t("PowerManager lookup failure on base event releases overlay without crash",{h.state(TARGET);!h.shown&&h.observed==null&&h.main.jobs.isEmpty()})
 }
 run{
  val h=live();h.powerReadFault=true
  t("power interactive read failure during evaluation releases stale overlay",{h.tick();!h.shown&&h.observed==null})
 }
 run{
  val h=live();h.keyReadFault=true
  t("keyguard state failure does not leave stale block attached",{h.state(TARGET);!h.shown&&h.observed==null})
 }
 run{
  val h=live();h.prefsFault=true
  t("consent read failure at deadline/event fails open",{h.tick();!h.shown&&h.observed==null})
 }
 run{
  val h=fresh(Rule(id=1,packageName=TARGET,mode="SHORTS"));h.dedicated=true;h.state(TARGET);check(h.shown)
  h.modeFault=true
  t("foreign content signal never queries failing power service",{h.signal(OTHER);h.shown&&!h.examinerPending})
  t("target content signal power-mode error clears pending and overlay",{h.signal(TARGET);!h.shown&&!h.examinerPending&&h.main.jobs.isEmpty()})
 }
 run{
  val h=fresh(Rule(id=1,packageName=TARGET,mode="SHORTS"));h.dedicated=true;h.state(TARGET);check(h.shown)
  h.main.reject=true
  t("failed target inspect enqueue cannot retain stale proof/overlay",{h.signal(TARGET);!h.shown&&!h.examinerPending&&h.main.jobs.isEmpty()})
 }
 run{
  val h=fresh(scheduled());TestClock.base=ZonedDateTime.parse("2026-12-28T12:01:10Z");h.main.reject=true
  t("rejected required end-boundary enqueue must fail open immediately",{h.state(TARGET);!h.shown&&h.observed==null&&h.main.jobs.isEmpty()})
 }
 run{
  val h=fresh(scheduled());TestClock.base=ZonedDateTime.parse("2026-12-28T12:01:59.990Z");h.proofDelay=20;h.main.reject=true
  t("deadline crossing during proof with rejected immediate recheck drops observation",{h.state(TARGET);!h.shown&&h.observed==null})
 }
 run{
  val h=fresh();h.main.reject=true
  t("unconditional proven block has no required deadline and remains valid",{h.state(TARGET);h.shown&&h.main.jobs.isEmpty()})
 }
 run{
  val h=live(Rule(id=1,packageName=TARGET,mode="DELAY",delaySeconds=1))
  t("delay block uses one ordinary deadline",{h.main.jobs.size==1&&h.shown})
  h.main.advance(1000)
  t("delay expiry while continuously proven dismisses",{!h.shown&&h.main.jobs.isEmpty()})
 }
 run{
  val h=fresh(scheduled());TestClock.base=ZonedDateTime.parse("2026-12-28T12:01:30Z");h.state(TARGET)
  check(h.shown);off(h);h.main.advance(40_000);h.interactiveNow=true
  h.broadcast(Intent.ACTION_SCREEN_ON)
  t("wake after schedule ended never resurrects previous overlay",{!h.shown})
 }
 println("Production event/receiver/state gates and full evaluate deadline fixtures: $passed/${passed+failed}, failures=$failed")
 check(failed==0)
}
'''

if __name__=="__main__":
 p=argparse.ArgumentParser();p.add_argument("source",type=pathlib.Path);p.add_argument("--kotlin",type=pathlib.Path,required=True);a=p.parse_args()
 src=a.source/"app/src/main/java/com/shaanguard/studyfocus"
 # Inherited router harness is a source fixture generator only; actual method text comes from requested source.
 harness=pathlib.Path(__file__).resolve().parents[1]/"repro-selective-recovery.py"
 with tempfile.TemporaryDirectory() as d:
  d=pathlib.Path(d);kt=d/"Wake.kt";kt.write_text(code(src,harness));jar=d/"wake.jar";lib=next(a.kotlin.glob("kotlin-stdlib-[0-9]*.jar"))
  subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx500m","-cp",str(a.kotlin/"*"),"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-nowarn","-no-reflect","-no-stdlib","-jvm-target","1.8","-classpath",str(lib),"-d",str(jar),str(kt),str(src/"Core.kt"),str(src/"StrictFocus.kt"),str(src/"GuardDiagnosticProbe.kt")],check=True)
  raise SystemExit(subprocess.call(["java","-cp",f"{jar}:{lib}","com.shaanguard.studyfocus.WakeKt"]))
