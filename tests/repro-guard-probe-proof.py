#!/usr/bin/env python3
"""Run exact candidate proof() and GuardEdges predicates with bounded synthetic window inputs.
These are host stubs, not Android compositor calls. No live OEM/package evidence."""
from pathlib import Path
import argparse,re,tempfile,subprocess
p=argparse.ArgumentParser();p.add_argument("--kotlin",type=Path,required=True);p.add_argument("--source",type=Path,default=Path(__file__).resolve().parents[1]);a=p.parse_args()
root=a.source/"app/src/main/java/com/shaanguard/studyfocus"
s=(root/"GuardService.kt").read_text()
fn=s[s.index("    private data class WindowProof"):s.index("    private fun evaluate(")]
edge=(root/"GranularClassifier.kt").read_text()
start=edge.index("    fun candidate(")
edge=edge[start:edge.index("\n",edge.index("    fun sameWindow(",start))]
source=r'''
package com.shaanguard.studyfocus
class Rect(var left:Int=0,var top:Int=0,var right:Int=0,var bottom:Int=0) {
    fun width()=right-left
    fun height()=bottom-top
    fun assign(r:Rect){left=r.left;top=r.top;right=r.right;bottom=r.bottom}
    fun intersect(r:Rect)=intersect(r.left,r.top,r.right,r.bottom)
    fun intersect(l:Int,t:Int,r:Int,b:Int):Boolean {
        if(l>=right || r<=left || t>=bottom || b<=top) return false
        left=maxOf(left,l);top=maxOf(top,t);right=minOf(right,r);bottom=minOf(bottom,b);return true
    }
}
const val TARGET="fixture.target"
const val OWN="fixture.own"
class Node(val packageName:String?,val bounds:Rect=Rect(0,0,900,1600),val windowId:Int=1){
    var recycles=0
    fun recycle(){recycles++}
    fun getBoundsInScreen(r:Rect){r.assign(bounds)}
}
class Win(
    val type:Int=TYPE_APPLICATION,val isFocused:Boolean=true,val isActive:Boolean=true,
    val isInPictureInPictureMode:Boolean=false,val root:Node?=Node(TARGET),
    val bounds:Rect=Rect(0,0,900,1600),val id:Int=1
){
    companion object {const val TYPE_APPLICATION=1;const val TYPE_INPUT_METHOD=2;const val TYPE_ACCESSIBILITY_OVERLAY=4}
    var recycles=0
    fun recycle(){recycles++}
    fun getBoundsInScreen(r:Rect){r.assign(bounds)}
}
object Build{object VERSION{const val SDK_INT=35}}
class Display{fun getRealMetrics(dm:android.util.DisplayMetrics){dm.widthPixels=900;dm.heightPixels=1600}}
class Metrics {val windowInsets=android.view.WindowInsets()}
class Manager {val defaultDisplay=Display();val maximumWindowMetrics=Metrics()}
class Rule
object GranularClassifier{
    data class Match(val clip:Boolean=false)
    var calls=0
    fun classify(root:Node,r:Rect,pkg:String,checks:List<Rule>):Match {calls++;return Match()}
}
object GuardEdges {
''' + edge + r'''
}
class Harness {
    val packageName=OWN
    val wm=Manager()
    var windows:List<Win>?=null
    fun dp(n:Int)=n
''' + fn + r'''
    fun prove(capture:Boolean,selective:Boolean=false):Boolean = proof(TARGET,if(selective) listOf(Rule()) else emptyList(),capture)!=null
}
fun main(){
    var count=0
    fun e(b:Boolean){check(b);count++}
    fun t(windows:List<Win>?,success:Boolean,reason:GuardProbeReason?){
        val h=Harness();h.windows=windows
        GuardDiagnosticProbe.begin()
        e(h.prove(true)==success)
        e(GuardDiagnosticProbe.latest==(reason?:GuardProbeReason.WAITING))
        windows?.forEach { e(it.recycles==1) }
        // Probe disabled cannot influence the decision or collect anything.
        GuardDiagnosticProbe.clear()
        e(h.prove(true)==success);e(GuardDiagnosticProbe.latest==null)
        // Prior-target proof for departure is not an entry sample.
        GuardDiagnosticProbe.begin()
        GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)
        e(h.prove(false)==success);e(GuardDiagnosticProbe.latest==GuardProbeReason.OVERLAY_ATTACHED)
    }
    t(null,false,GuardProbeReason.NO_WINDOWS)
    t(emptyList(),false,GuardProbeReason.WINDOW_COUNT)
    t(List(19){Win()},false,GuardProbeReason.WINDOW_COUNT)
    t(listOf(Win(),Win()),false,GuardProbeReason.WINDOW_COUNT)
    t(listOf(Win(),Win(type=Win.TYPE_ACCESSIBILITY_OVERLAY,root=Node("fixture.other"))),false,GuardProbeReason.FOREIGN_OVERLAY)
    t(listOf(Win(),Win(type=Win.TYPE_ACCESSIBILITY_OVERLAY,root=null)),false,GuardProbeReason.FOREIGN_OVERLAY)
    t(listOf(Win(),Win(type=Win.TYPE_INPUT_METHOD)),false,GuardProbeReason.SYSTEM_OR_KEYBOARD)
    t(listOf(Win(),Win(type=3)),false,GuardProbeReason.SYSTEM_OR_KEYBOARD)
    t(listOf(Win(isFocused=false)),false,GuardProbeReason.NOT_FOCUSED)
    t(listOf(Win(isInPictureInPictureMode=true)),false,GuardProbeReason.NOT_FOCUSED)
    t(listOf(Win(root=null)),false,GuardProbeReason.ROOT_UNAVAILABLE)
    t(listOf(Win(root=Node("fixture.other"))),false,GuardProbeReason.PACKAGE_MISMATCH)
    t(listOf(Win(bounds=Rect(0,0,6,12))),false,GuardProbeReason.UNSAFE_BOUNDS)
    t(listOf(Win(root=Node(TARGET,Rect(0,0,169,189)))),false,GuardProbeReason.UNSAFE_BOUNDS)
    t(listOf(Win()),true,null)
    t(listOf(Win(),Win(type=Win.TYPE_ACCESSIBILITY_OVERLAY,root=Node(OWN))),true,null)
    t(listOf(Win(),Win(type=Win.TYPE_ACCESSIBILITY_OVERLAY,isFocused=false,isActive=false,root=Node("fixture.other"))),true,null)
    println("Exact production proof routing with synthetic windows: 17 cases, $count assertions passed (not device QA)")
    var originPassed=0;var originFailed=0
    fun origin(rootId:Int,wId:Int,selective:Boolean,shouldProve:Boolean) {
        val node=Node(TARGET,windowId=rootId);val w=Win(root=node,id=wId)
        val h=Harness();h.windows=listOf(w);GranularClassifier.calls=0
        GuardDiagnosticProbe.begin()
        val result=h.prove(true,selective)
        val reason=GuardDiagnosticProbe.latest?.name
        val calls=if(shouldProve&&selective)1 else 0
        val ok=result==shouldProve&&reason==(if(shouldProve)"WAITING" else "WINDOW_ID_MISMATCH")&&
            GranularClassifier.calls==calls&&node.recycles==1&&w.recycles==1
        if(ok)originPassed++ else originFailed++
        println("${if(ok)"PASS" else "FAIL"} root/window origin root=$rootId window=$wId selective=$selective proved=$result reason=$reason classifierCalls=${GranularClassifier.calls}")
    }
    for(selective in listOf(false,true)){
        origin(31,31,selective,true)
        origin(32,31,selective,false)
        origin(-1,31,selective,false)
    }
    println("ROOT WINDOW ORIGIN: pass=$originPassed fail=$originFailed; exact production proof, synthetic window inputs")
    check(originFailed==0)
}
'''
with tempfile.TemporaryDirectory() as d:
    out=Path(d)
    (out/"Main.kt").write_text(source)
    (out/"Display.kt").write_text("package android.util\nclass DisplayMetrics {var widthPixels=0;var heightPixels=0}")
    (out/"Insets.kt").write_text("""package android.view
class WindowInsets {
    object Type{fun systemBars()=1;fun displayCutout()=2}
    fun getInsetsIgnoringVisibility(mask:Int)=Insets()
}
class Insets(val left:Int=14,val right:Int=14,val top:Int=32,val bottom:Int=48)
""")
    lib=next(a.kotlin.glob("kotlin-stdlib-[0-9]*.jar"))
    jar=out/"probe.jar"
    subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx450m","-cp",str(a.kotlin/"*"),
                    "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-reflect","-no-stdlib","-jvm-target","1.8",
                    "-classpath",str(lib),"-d",str(jar),str(root/"GuardDiagnosticProbe.kt"),
                    *map(str,out.glob("*.kt"))],check=True)
    subprocess.run(["java","-cp",f"{jar}:{lib}","com.shaanguard.studyfocus.MainKt"],check=True)
