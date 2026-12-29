#!/usr/bin/env python3
"""Run exact production event routing, subscription, recovery/forget callbacks and
the null-proof branch with a deterministic Handler and externally supplied proof
outcomes. It is NOT a live Android service or evidence of retail app compatibility."""
import argparse, re, subprocess, tempfile
from pathlib import Path

def extract(source, marker):
    a=source.index(marker)
    i=source.index("{",a); n=0
    for j in range(i,len(source)):
        if source[j]=="{": n+=1
        elif source[j]=="}":
            n-=1
            if not n: return source[a:j+1]
    raise ValueError(marker)

def code(s):
    methods=[extract(s,m) for m in (
        "    private fun discover(", "    private fun enter(",
        "    override fun onAccessibilityEvent(", "    private fun listenGranular(",
        "    private fun retryWindowOnce(", "    private fun forget(")]
    if "    private fun awaitTargetSignalOnce(" in s:
        methods.append(extract(s,"    private fun awaitTargetSignalOnce("))
    nullproof=extract(s,"            if (window == null)")
    inspect=re.search(r"    private val inspect = Runnable \{[^\n]+\}",s).group(0)
    return r'''
package com.shaanguard.studyfocus
class Event(val eventType:Int,val packageName:CharSequence?,val windowChanges:Int=0) {
    companion object {
      const val TYPE_VIEW_SELECTED=4
      const val TYPE_WINDOW_STATE_CHANGED=32
      const val TYPE_WINDOWS_CHANGED=4194304
      const val WINDOWS_CHANGE_ADDED=1
      const val WINDOWS_CHANGE_REMOVED=2
      const val WINDOWS_CHANGE_ACTIVE=32
      const val WINDOWS_CHANGE_FOCUSED=64
      const val WINDOWS_CHANGE_BOUNDS=8
      const val WINDOWS_CHANGE_PIP=1024
    }
}
object Build { object VERSION { const val SDK_INT=35 } }
object SystemClock { var now=0L;fun elapsedRealtime()=now }
class PowerManager(val isPowerSaveMode:Boolean)
class Node(val packageName:CharSequence?) { fun recycle(){} }
class Info(var eventTypes:Int)
class Queue {
    data class Job(val runnable:Runnable,val at:Long,val serial:Int)
    var jobs=mutableListOf<Job>();var serial=0
    fun postDelayed(r:Runnable,ms:Long):Boolean {jobs.add(Job(r,SystemClock.now+ms,serial++));return true}
    fun removeCallbacks(r:Runnable){jobs.removeAll{it.runnable===r}}
    fun advance(ms:Long) {
        val end=SystemClock.now+ms
        while(true){
            val job=jobs.filter{it.at<=end}.minWithOrNull(compareBy<Job>({it.at},{it.serial}))?:break
            jobs.remove(job);SystemClock.now=maxOf(SystemClock.now,job.at);job.runnable.run()
        }
        SystemClock.now=end
    }
}
open class Base { open fun onAccessibilityEvent(event:Event?) {} }
const val TARGET="fixture.youtube"
const val OTHER="fixture.second"
const val HOME="fixture.launcher"
const val SYSTEM="com.android.systemui"
const val SETTINGS="com.android.settings"
class Harness:Base() {
    private val BASE=Event.TYPE_WINDOW_STATE_CHANGED or Event.TYPE_WINDOWS_CHANGED
    private val CONTENT=2048
    val packageName="fixture.own"
    var byPkg=mapOf(TARGET to listOf(1),OTHER to listOf(2))
    var observed:String?=null
    var activeRoot:String?=TARGET
    var focused:String?=TARGET
    var proofAvailable=true;var selective=true;var dedicated=false
    var allowedNow=true;var interactiveNow=true;var powerSave=false;var eligibility=true
    var shown=false;var proofs=0;var rootReads=0;var eligibilityChecks=0
    var granularListening=false;var subscriptionKnown=false;var examinerPending=false
    var serviceInfo:Info?=Info(BASE)
    var current:Harness?=this
    var recovery:Runnable?=null
    var recoveryTarget:String?=null
    var recoverySignalDeadline=0L
    var recoveryExpiry:Runnable?=null
    var youtubeHomeGraceUntil=0L
    var nextScheduleAt:Long?=null
    val delayStarts=mutableMapOf<Long,Long>()
    val main=Queue()
    val check=Runnable{}
''' + inspect + r'''
    val rootInActiveWindow:Node? get(){rootReads++;return activeRoot?.let{Node(it)}}
    fun allowed()=allowedNow
    fun interactive()=interactiveNow
    fun eligible(pkg:String):Boolean {eligibilityChecks++;return eligibility&&pkg in byPkg}
    fun getSystemService(k:Class<PowerManager>)=PowerManager(powerSave)
    fun invalidateUsage(){}
    fun dismiss(){shown=false}
    // Only the explicit conditional for proof failure is extracted from evaluate().
    // The rest stubs policy and supplies ground-truth proof; no Android classifier
    // or real accessibility windows are simulated as tested device behavior.
    fun evaluate(allowRecovery:Boolean=true, probeEntry:Boolean=false, targetSignal:Boolean=false, usageSignal:Boolean=false){
        main.removeCallbacks(check)
        val pkg=observed?:return
        if(!allowed()||!interactive()){forget();return}
        val granular=if(selective)listenGranular(true) else {listenGranular(false);false}
        proofs++
        val window: Boolean?=if(proofAvailable&&focused==pkg) true else null
        if(window==null) GuardDiagnosticProbe.record(
            if(focused!=pkg)GuardProbeReason.PACKAGE_MISMATCH else GuardProbeReason.ROOT_UNAVAILABLE,probeEntry)
''' + nullproof + r'''
        if(dedicated&&granular||!selective){shown=true;GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)}
        else {shown=false;GuardDiagnosticProbe.record(
            if(granular) GuardProbeReason.SCREEN_NOT_MATCHED else GuardProbeReason.CONTENT_EVENTS_UNAVAILABLE,
            probeEntry||targetSignal)}
    }
    fun state(pkg:String?)=onAccessibilityEvent(Event(Event.TYPE_WINDOW_STATE_CHANGED,pkg))
    fun window(pkg:String?)=onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,pkg,0))
    fun signal(pkg:String?,selected:Boolean=false)=onAccessibilityEvent(Event(if(selected)Event.TYPE_VIEW_SELECTED else CONTENT,pkg))
    fun foreground(pkg:String?){activeRoot=pkg;focused=pkg}
    fun clearForLifecycle(){forget()}
''' + "\n".join(methods) + r'''
}
fun main(){
    var pass=0;var fail=0
    fun t(name:String,b:Boolean){if(b)pass++ else fail++;println((if(b)"PASS " else "FAIL ")+name)}
    fun live():Harness{
        SystemClock.now=0;GuardDiagnosticProbe.begin()
        return Harness().apply {state(TARGET);check(observed==TARGET&&granularListening&&!shown)}
    }
    fun lost(rootMissing:Boolean=true,powerSave:Boolean=false):Harness{
        val h=live();h.powerSave=powerSave;h.proofAvailable=false
        h.signal(TARGET,true);h.main.advance(if(powerSave)450L else 200L)
        check(!h.shown&&h.observed==null)
        if(rootMissing) h.activeRoot=null
        h.main.advance(240L)
        return h
    }
    var h=live();h.signal(TARGET);h.dedicated=true;h.main.advance(200)
    t("normal → dedicated on content-only cue",h.shown)
    h=live();h.signal(TARGET,true);h.dedicated=true;h.main.advance(200)
    t("normal → dedicated on selection-only cue",h.shown)
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200)
    h.proofAvailable=true;h.dedicated=true;h.main.advance(240)
    t("existing bounded 240ms recovery still works",h.shown&&h.main.jobs.isEmpty())
    for(rootMissing in listOf(true,false))for(selected in listOf(true,false)) {
        h=lost(rootMissing)
        h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true
        val p=h.proofs;val r=h.rootReads
        h.signal(TARGET,selected)
        t("one exact late cue recovers dedicated; missingRoot=$rootMissing selected=$selected",
          h.shown&&h.proofs==p+1&&h.rootReads==r)
    }
    h=lost()
    t("unconfirmed queued recheck replaces earlier no-match with inconclusive reason",
      GuardDiagnosticProbe.latest?.name=="SELECTIVE_RECHECK_INCONCLUSIVE")
    h=live();h.dedicated=true;h.signal(TARGET);h.main.advance(200)
    check(h.shown);h.proofAvailable=false;h.signal(TARGET);h.main.advance(200)
    h.activeRoot=null;h.main.advance(240)
    t("departure uncertainty does not erase prior attachment",GuardDiagnosticProbe.latest==GuardProbeReason.OVERLAY_ATTACHED)
    h=lost();h.foreground(HOME);h.proofAvailable=true;h.dedicated=true
    val p=h.proofs;h.signal(TARGET,true)
    t("stale target cue during undelivered departure cannot block Home",!h.shown&&h.proofs<=p+1)
    h.foreground(TARGET);val p2=h.proofs;h.signal(TARGET)
    t("consumed failed cue never creates another recovery",!h.shown&&h.proofs==p2&&h.main.jobs.isEmpty())
    h=lost();h.foreground(SETTINGS);h.state(SETTINGS);val p3=h.proofs;h.foreground(TARGET);h.signal(TARGET)
    t("confirmed Settings departure cancels lease",!h.shown&&h.proofs==p3&&!h.granularListening)
    h=lost();h.interactiveNow=false;h.clearForLifecycle();h.foreground(TARGET);val p4=h.proofs;h.signal(TARGET)
    t("screen lock cancels lease",!h.shown&&h.proofs==p4&&h.main.jobs.isEmpty())
    h=lost();h.allowedNow=false;h.clearForLifecycle();h.foreground(TARGET);val p5=h.proofs;h.signal(TARGET)
    t("consent revocation cancels lease",!h.shown&&h.proofs==p5&&h.main.jobs.isEmpty())
    h=lost();h.byPkg=emptyMap();h.clearForLifecycle();h.foreground(TARGET);val p6=h.proofs;h.signal(TARGET)
    t("rules reload/removal cancels lease",!h.shown&&h.proofs==p6&&h.main.jobs.isEmpty())
    h=lost();val p7=h.proofs;val r7=h.rootReads;val j7=h.main.jobs.size;val e7=h.eligibilityChecks
    repeat(1000){h.signal(OTHER,it%2==0);h.signal(SYSTEM,it%2!=0)}
    t("2,000 unrelated cues during lease cause zero proof/root/eligibility scans or timers",
      h.proofs==p7&&h.rootReads==r7&&h.main.jobs.size==j7&&h.eligibilityChecks==e7)
    h.main.advance(800)
    t("idle lease expiration performs no window proof or root discovery",h.proofs==p7&&h.rootReads==r7&&!h.granularListening&&h.main.jobs.isEmpty())
    h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true;h.signal(TARGET)
    t("post-expiry content-only cue ignored",!h.shown&&h.proofs==p7)
    h=lost();h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true
    val p8=h.proofs;SystemClock.now+=801;h.signal(TARGET)
    t("late main-thread cue past monotonic lease deadline ignored even before expiry callback",!h.shown&&h.proofs==p8)
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=HOME;h.focused=HOME;h.main.advance(240)
    t("known different root at first retry never opens lease",h.observed==null&&!h.granularListening)
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=null;h.eligibility=false;h.main.advance(240)
    t("unknown/protected app eligibility never opens lease",h.observed==null&&!h.granularListening)
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=null;h.serviceInfo=null;h.main.advance(240)
    t("subscription failure never opens lease",!h.granularListening&&!h.shown)
    h=lost();h.foreground(TARGET);h.proofAvailable=true;h.dedicated=false;h.signal(TARGET)
    t("ordinary or ambiguous screen after recovery does not block",!h.shown)
    h=live();h.proofAvailable=false;h.state(TARGET);h.activeRoot=null;h.main.advance(240)
    t("ordinary BASE proof failure does not add lease",!h.granularListening&&h.observed==null)
    h=lost(true,true);h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true;h.signal(TARGET,true)
    t("power-saver queued signal uses same bounded recovery",h.shown)
    h=lost();h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true;h.allowedNow=false;val p9=h.proofs;h.signal(TARGET,true)
    t("cue rechecks consent even before cancellation callback",!h.shown&&h.proofs==p9&&!h.granularListening)
    h=lost();h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true;h.interactiveNow=false;val p10=h.proofs;h.signal(TARGET,true)
    t("cue rechecks lock even before cancellation callback",!h.shown&&h.proofs==p10&&!h.granularListening)
    h=lost();GuardDiagnosticProbe.clear();h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true;h.signal(TARGET)
    t("probe opt-out is unchanged",GuardDiagnosticProbe.latest==null)
    println("RESULT $pass PASS, $fail FAIL. Exact extracted control flow, synthetic proof outcomes, not Android device QA.")
    check(fail==0){"$fail fixture failures"}
}
'''
def main():
    p=argparse.ArgumentParser();p.add_argument("source",type=Path)
    p.add_argument("--kotlin",type=Path,required=True);a=p.parse_args()
    src=a.source/"app/src/main/java/com/shaanguard/studyfocus"
    with tempfile.TemporaryDirectory() as td:
        td=Path(td); k=td/"Main.kt";k.write_text(code((src/"GuardService.kt").read_text()))
        out=td/"route.jar";lib=next(a.kotlin.glob("kotlin-stdlib-[0-9]*.jar"))
        subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx450m","-cp",str(a.kotlin/"*"),
            "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-reflect","-no-stdlib","-jvm-target","1.8",
            "-classpath",str(lib),"-d",str(out),str(src/"GuardDiagnosticProbe.kt"),str(k)],check=True)
        return subprocess.run(["java","-cp",f"{out}:{lib}","com.shaanguard.studyfocus.MainKt"]).returncode
if __name__=="__main__":raise SystemExit(main())
