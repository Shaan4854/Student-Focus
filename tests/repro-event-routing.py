#!/usr/bin/env python3
"""Execute exact GuardService discover(), enter(), onAccessibilityEvent() in host fixture.

Android event constants and active-root/window-proof inputs are deterministic stubs.
The actual production proof method is not run or simulated as an Android compositor;
the proposal MUST leave its source byte-identical. The stub models individual explicit
proof failures so routing cannot show from event identity alone. No device/accounts.
"""
import argparse
from pathlib import Path
import subprocess,tempfile

def extract(source,marker):
    a=source.index(marker);i=source.index("{",a);n=0
    for j in range(i,len(source)):
        if source[j]=="{":n+=1
        elif source[j]=="}":
            n-=1
            if not n:return source[a:j+1]
    raise ValueError(marker)

def code(source):
    pieces=[extract(source,x) for x in ["    private fun discover(","    private fun enter(","    override fun onAccessibilityEvent("]]
    return """
import java.util.ArrayDeque
class Event(val eventType:Int,val packageName:CharSequence?,val windowChanges:Int=0) {
    companion object {
      const val TYPE_VIEW_SELECTED=4
      const val TYPE_WINDOW_STATE_CHANGED=32
      const val TYPE_WINDOWS_CHANGED=4194304
      const val WINDOWS_CHANGE_ADDED=1
      const val WINDOWS_CHANGE_REMOVED=2
      const val WINDOWS_CHANGE_ACTIVE=32
      const val WINDOWS_CHANGE_FOCUSED=64
      const val WINDOWS_CHANGE_TITLE=4
      const val WINDOWS_CHANGE_BOUNDS=8
      const val WINDOWS_CHANGE_PIP=1024
    }
}
object Build { object VERSION { const val SDK_INT=35 } }
class PowerManager(val isPowerSaveMode:Boolean=false)
class Node(val packageName:CharSequence?) { fun recycle(){} }
class Queue { var delayed=0;fun postDelayed(r:Runnable,ms:Long):Boolean{delayed++;return true} }
open class Base { open fun onAccessibilityEvent(event:Event?) {} }
const val TARGET="com.example.distraction"
const val OTHER="com.example.second"
const val HOME="com.example.launcher"
const val SYSTEM="com.android.systemui"
const val SETTINGS="com.android.settings"
const val IME="com.example.keyboard"
enum class GuardProbeReason { INELIGIBLE }
object GuardDiagnosticProbe { fun record(reason:GuardProbeReason,capture:Boolean=true){} }
object SystemClock { fun elapsedRealtime()=0L }
class Harness:Base() {
    private val CONTENT=2048
    val packageName="com.shaanguard.studyfocus.hardened.lab"
    val byPkg=mapOf(TARGET to listOf(1),OTHER to listOf(2))
    var observed:String?=null
    var shown:String?=null
    var activeRoot:String?=null
    var focused:String?=null
    var appCount=1
    var pip=false
    var keyboard=false
    var systemSurface=false
    var foreignOverlay=false
    var boundsValid=true
    var rootProofAvailable=true
    var allowedNow=true
    var interactiveNow=true
    var excluded=emptySet<String>()
    var evaluates=0
    var validUsageSignal=false
    var rootReads=0
    var clears=0
    var granularListening=false
    var examinerPending=false
    var recoveryTarget:String?=null
    var recoverySignalDeadline=0L
    val main=Queue()
    val inspect=Runnable {}
    val rootInActiveWindow:Node? get(){rootReads++;return activeRoot?.let { Node(it) }}
    fun allowed()=allowedNow
    fun interactive()=interactiveNow
    fun eligible(pkg:String)=pkg in byPkg && pkg !in excluded
    fun getSystemService(k:Class<PowerManager>)=PowerManager()
    fun forget(){ observed=null;shown=null;clears++ }
    // Production evaluate() is NOT executed here. Model only whether its existing
    // proof/eligibility gates succeed, and never trust the event's package.
    fun evaluate(allowRecovery:Boolean=true, probeEntry:Boolean=false, targetSignal:Boolean=false, usageSignal:Boolean=false){
       evaluates++
       val target=observed
       validUsageSignal=false
       if(!allowed()||!interactive()||target==null||!eligible(target)||
          focused!=target||appCount!=1||pip||keyboard||systemSurface||foreignOverlay||
          !boundsValid||!rootProofAvailable) forget()
       else {shown=target;validUsageSignal=probeEntry||usageSignal}
    }
    fun state(pkg:String?)=onAccessibilityEvent(Event(Event.TYPE_WINDOW_STATE_CHANGED,pkg))
    fun window(pkg:String?)=onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,pkg,0))
    fun content(pkg:String?)=onAccessibilityEvent(Event(CONTENT,pkg))
    fun current(pkg:String){activeRoot=pkg;focused=pkg}
"""+ "\n".join(pieces)+ """
}
fun main(){
    var n=0;var fail=0
    fun t(label:String,b:Boolean){n++;if(!b)fail++;println((if(b)"PASS " else "FAIL ")+label)}
    fun live()=Harness().apply { current(TARGET);state(TARGET);check(shown==TARGET) }
    var h=live();h.state(SYSTEM)
    t("System event with still-proven app must not clear its overlay",h.shown==TARGET)
    h=live();h.state(null)
    t("Null package event with still-proven app must not dismiss",h.shown==TARGET)
    h=Harness();h.current(TARGET);h.state(HOME)
    t("Only launcher-tagged event on target launch must discover actual proven root",h.shown==TARGET)
    h=Harness();h.current(TARGET);h.state(null)
    t("Only null-package state event on target launch must discover actual proven root",h.shown==TARGET)
    h=live();h.current(OTHER);h.state(SYSTEM)
    t("System-tagged switch to a second configured target must re-prove actual new target",h.shown==OTHER)
    h=live();val queries=h.rootReads;val proofs=h.evaluates
    repeat(20){h.state(SYSTEM)}
    t("Repeated system state events preserve valid target with one proof per event",h.shown==TARGET&&h.evaluates-proofs==20)
    t("Still-proven target does not require redundant root discovery on each event",h.rootReads==queries)
    h=live();h.current(HOME);h.state(SYSTEM)
    t("Return to stock launcher immediately clears target",h.shown==null&&h.observed==null)
    h=live();h.current(SETTINGS);h.state(SETTINGS)
    t("Settings stays available",h.shown==null&&h.observed==null)
    h=live();h.keyboard=true;h.state(IME)
    t("Keyboard/IME window always fails open",h.shown==null)
    h=live();h.pip=true;h.state(SYSTEM)
    t("Picture-in-picture always fails open",h.shown==null)
    h=live();h.appCount=2;h.state(SYSTEM)
    t("Multiple application windows always fail open",h.shown==null)
    h=live();h.systemSurface=true;h.state(SYSTEM)
    t("Focused system/notification surface always fails open",h.shown==null)
    h=live();h.foreignOverlay=true;h.state(SYSTEM)
    t("Uncertain foreign accessibility overlay fails open",h.shown==null)
    h=Harness();h.current(TARGET);h.excluded=setOf(TARGET);h.state(SYSTEM)
    t("Active-root discovery cannot override protected role",h.shown==null)
    h=Harness();h.current(TARGET);h.boundsValid=false;h.state(SYSTEM)
    t("Unsafe bounds never acquire an overlay",h.shown==null)
    h=Harness();h.current(TARGET);h.rootProofAvailable=false;h.state(SYSTEM)
    t("Missing window root proof never acquires an overlay",h.shown==null)
    h=live();h.allowedNow=false;h.state(SYSTEM)
    t("Revoked consent/disabled guard clears immediately",h.shown==null)
    h=live();h.interactiveNow=false;h.state(SYSTEM)
    t("Screen locked clears immediately",h.shown==null)
    h=live();h.state(h.packageName)
    t("Own overlay event still uses normal proof",h.shown==TARGET)
    h=Harness();h.current(SETTINGS);h.state(TARGET)
    t("Event package alone never blocks unrelated foreground",h.shown==null)
    h=Harness();h.current(TARGET);h.window(null)
    t("Windows-changed discovery remains functional",h.shown==TARGET)
    h=live();h.onAccessibilityEvent(null)
    t("Missing event object clears immediately",h.shown==null)
    h=Harness();h.current(TARGET);val r=h.rootReads;val e=h.evaluates
    repeat(1_000){h.content(SYSTEM)}
    t("Unsubscribed content storm does not scan/window poll",h.rootReads==r&&h.evaluates==e&&h.main.delayed==0)
    h=live();val before=h.evaluates;val root=h.rootReads
    repeat(1_000){h.content(SYSTEM)}
    t("Whole-app target ignores unrelated content storm",h.shown==TARGET&&h.evaluates==before&&h.rootReads==root&&h.main.delayed==0)
    h=live();h.granularListening=true
    repeat(50){h.content(TARGET)}
    t("Existing granular event coalescing retained",h.main.delayed==1)
    h=live();h.pip=true;h.window(SYSTEM)
    t("A PiP screen itself must still clear the overlay",h.observed==null&&h.shown==null)
    h.pip=false;h.current(TARGET)
    h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,SYSTEM,Event.WINDOWS_CHANGE_PIP))
    t("Lone PiP-exit change must rediscover the now-proven full target",h.observed==TARGET&&h.shown==TARGET)
    h=Harness().apply{current(TARGET);pip=true}
    h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,SYSTEM,Event.WINDOWS_CHANGE_PIP))
    t("Lone PiP-enter change must NOT establish an overlay",h.shown==null)
    h=Harness().apply{current(SETTINGS)}
    h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,TARGET,Event.WINDOWS_CHANGE_PIP))
    t("PiP event target tag cannot establish proof on Settings",h.shown==null)
    h=live();h.granularListening=true
    h.onAccessibilityEvent(Event(Event.TYPE_VIEW_SELECTED,TARGET))
    t("A selected-item-only change in a watched app must schedule re-evaluation",h.main.delayed==1)
    h=live();h.granularListening=true
    val reads=h.rootReads;val evals=h.evaluates
    repeat(500){h.onAccessibilityEvent(Event(Event.TYPE_VIEW_SELECTED,SYSTEM))}
    t("Foreign selection changes must not fetch nodes or schedule work",h.main.delayed==0&&h.rootReads==reads&&h.evaluates==evals)
    h=live();h.granularListening=true
    repeat(500){h.content(TARGET);h.onAccessibilityEvent(Event(Event.TYPE_VIEW_SELECTED,TARGET))}
    t("Selection and content signals share one bounded queue slot",h.main.delayed==1)
    h=live();h.onAccessibilityEvent(Event(Event.TYPE_VIEW_SELECTED,TARGET))
    t("Whole-app rule does not subscribe to selection changes",h.main.delayed==0)
    h=live();h.state(TARGET)
    t("Target window entry has the relevant quota signal",h.validUsageSignal)
    h=live();h.state(SETTINGS)
    t("Foreign state event does not request quota retry despite retained proof",!h.validUsageSignal && h.shown==TARGET)
    h=live();h.state(h.packageName)
    t("Own overlay state event does not cause quota retry",!h.validUsageSignal)
    h=live();h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,null,Event.WINDOWS_CHANGE_FOCUSED))
    t("Focused-window change permits the event-driven quota retry",h.validUsageSignal&&h.shown==TARGET)
    h=live();h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,null,Event.WINDOWS_CHANGE_TITLE))
    t("Title-only window churn does not spend quota retry",!h.validUsageSignal&&h.shown==TARGET)
    h=live();h.current(SETTINGS);h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,TARGET,Event.WINDOWS_CHANGE_FOCUSED))
    t("No valid proof means no quota retry from a misleading target event",!h.validUsageSignal&&h.shown==null)
    println("SUMMARY: ${n-fail}/$n host routing/proof-gate fixtures; failures=$fail")
    check(fail==0){"$fail fixture failures"}
}
"""

def main():
    p=argparse.ArgumentParser()
    p.add_argument("guard",type=Path)
    p.add_argument("--kotlin",required=True,type=Path)
    a=p.parse_args()
    with tempfile.TemporaryDirectory() as td:
        u=Path(td)/"Route.kt";u.write_text(code(a.guard.read_text()))
        out=Path(td)/"route.jar";lib=next(a.kotlin.glob("kotlin-stdlib-[0-9]*.jar"))
        subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx400m","-cp",str(a.kotlin/"*"),
            "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-reflect","-no-stdlib","-jvm-target","1.8",
            "-classpath",str(lib),"-d",str(out),str(u)],check=True)
        return subprocess.run(["java","-cp",f"{out}:{lib}","RouteKt"]).returncode
if __name__=="__main__": raise SystemExit(main())
