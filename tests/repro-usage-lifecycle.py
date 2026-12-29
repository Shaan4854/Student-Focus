#!/usr/bin/env python3
"""Execute the exact private usage()/invalidateUsage() and pause branch of the guard
against deterministic synthetic Android permission/worker/clock stubs.

This checks actual extracted production snippets, but is NOT an Android emulator,
retail app, or device-battery test. It intentionally omits unrelated view logic.
"""
import argparse
import os
from pathlib import Path
import re
import subprocess
import tempfile

def brace_block(text, start):
    begin = text.index('{', start)
    depth = 0
    for i in range(begin, len(text)):
        if text[i] == '{':
            depth += 1
        elif text[i] == '}':
            depth -= 1
            if depth == 0:
                return text[start:i+1]
    raise ValueError("unclosed source block")

def fixture(src):
    raw = src.read_text()
    fields = []
    # Capture the exact declared guard evidence fields (old or proposed version).
    for field in ['epoch','usageDay','usageAttempt','usageMs','sampledAt','usageState']:
        m = re.search(r"(?m)^    private (?:var|val) " + field + r"[^\n]*", raw)
        if m:
            fields.append(m.group(0))
    assert fields
    use = brace_block(raw,raw.index('    private fun usage('))
    invalidate = brace_block(raw,raw.index('    private fun invalidateUsage('))
    pause = brace_block(raw,raw.index('            if (paused > 0) {'))
    stubs = """
package com.shaanguard.studyfocus
import java.time.LocalDate
import java.util.ArrayDeque

object SystemClock {
    var tick=1_000L
    fun elapsedRealtime()=tick
}
object UsageReader {
    var granted=true
    var sample:Long?=49_000L
    var readDelay=0L
    var reads=0
    fun hasAccess(c:Any)=granted
    fun usedTodayMs(c:Any,pkg:String):Long? {
        reads++
        SystemClock.tick+=readDelay
        return if (granted) sample else null
    }
}
class Queue {
    val work=ArrayDeque<()->Unit>()
    fun execute(f:()->Unit){ work.addLast(f) }
    fun post(f:()->Unit){ work.addLast(f) }
    fun postDelayed(f:()->Unit,ms:Long):Boolean { /* Fixture does not need the delayed resume callback. */ return true }
    fun drain(){while(work.isNotEmpty()) work.removeFirst().invoke()}
}
class Harness {
    val main=Queue()
    val worker=Queue()
    val current=this
    val observed="com.example.study.fixture"
    val delayStarts=mutableMapOf<Long,Long>()
    val check = { }
    fun dismiss(){}
    fun forget(){invalidateUsage();dismiss()}
    fun listenGranular(enable:Boolean){}
    fun evaluate(){}
"""
    use_args = ",dayStart,retryUnknown" if "retryUnknown" in use else ""
    tests = """
    fun use(day:LocalDate,now:Long,dayStart:Long=0L,retryUnknown:Boolean=false)=usage(observed,day,now""" + use_args + """)
    fun globalPause(probeEntry:Boolean=false) {
        val paused=10_000L
""" + pause + """
    }
}
fun main(){
 val day=LocalDate.of(2026,12,29)
 var fail=0;var n=0
 fun t(name:String,result:Boolean){
   n++;if(!result)fail++
   println((if(result)"PASS " else "FAIL ")+name)
 }
 fun fresh():Harness{
   UsageReader.granted=true
   UsageReader.sample=49_000L
   UsageReader.readDelay=0L
   UsageReader.reads=0
   SystemClock.tick=1_000L
   return Harness()
 }
 val a=fresh()
 a.use(day,1_000);a.worker.drain();a.main.drain()
 t("Known sample reaches quota while continuously observed",a.use(day,12_000)==60_000L)
 UsageReader.granted=false
 t("Access revoked with missing listener must not enforce stale cache",a.use(day,12_001)==null)
 val b=fresh()
 b.use(day,1_000);b.worker.drain();b.main.drain()
 b.globalPause()
 t("Pause without window proof must discard stale sample",b.use(day,311_000)==null)
 val c=fresh()
 c.use(day,1_000);c.worker.drain()
 // Worker result is queued but not yet applied on the main thread.
 UsageReader.granted=false;c.use(day,2_000);c.main.drain()
 t("Late callback after revoke cannot resurrect sample",c.use(day,12_001)==null)
 val d=fresh();UsageReader.readDelay=1_500L
 d.use(day,1_000);d.worker.drain();d.main.drain()
 t("Read processing elapsed time not charged on top of historical sample",d.use(day,2_500)==49_000L)
 val e=fresh()
 e.use(day,1_000);e.worker.drain();e.main.drain()
 t("Midnight requires new sample",e.use(day.plusDays(1),12_000)==null)
 val f=fresh()
 UsageReader.sample=null
 f.use(day,1_000);f.worker.drain();f.main.drain()
 t("Unknown result remains unavailable",f.use(day,1_100)==null)
 UsageReader.sample=60_000L;SystemClock.tick=1_200
 f.use(day,1_200,retryUnknown=true)
 t("Window burst before retry age does not trigger query",f.worker.work.isEmpty())
 f.use(day,2_000)
 t("Ordinary reevaluation/callback does not trigger retry",f.worker.work.isEmpty())
 SystemClock.tick=2_100
 f.use(day,2_100,retryUnknown=true)
 f.use(day,2_101,retryUnknown=true)
 t("Later relevant target event triggers exactly one pending retry",f.worker.work.size==1)
 f.worker.drain();f.main.drain()
 t("Permission-valid recovered sample reaches quota",f.use(day,2_100)==60_000L)
 t("Recovered baseline not repeatedly reread",f.use(day,10_000,retryUnknown=true)==67_900L && UsageReader.reads==2 && f.worker.work.isEmpty())
 val g=fresh();UsageReader.sample=null
 g.use(day,1_000);g.worker.drain();g.main.drain()
 SystemClock.tick=3_000
 g.use(day,3_000,retryUnknown=true);g.worker.drain();g.main.drain()
 repeat(30){g.use(day,4_000L+it*1000L,retryUnknown=true)}
 t("Repeatedly unavailable never polls or creates third request",UsageReader.reads==2 && g.worker.work.isEmpty() && g.use(day,60_000)==null)
 val h=fresh();UsageReader.sample=null
 h.use(day,1_000);h.worker.drain();h.main.drain();SystemClock.tick=3_000
 h.use(day,3_000,retryUnknown=true)
 UsageReader.sample=60_000;h.worker.drain()
 UsageReader.granted=false;h.use(day,3_001);h.main.drain()
 t("Revocation while retry reply queued cannot resurrect evidence",h.use(day,10_000)==null)
 UsageReader.granted=true;SystemClock.tick=12_000
 h.use(day,12_000);h.worker.drain();h.main.drain()
 t("Regaining grant starts fresh sample",h.use(day,12_000)==60_000L)
 val i=fresh();i.use(day,1_000,100L);i.worker.drain();i.main.drain()
 t("Same local date but changed midnight timezone invalidates sampled day",i.use(day,1_200,200L)==null && i.worker.work.size==1)
 val j=fresh();j.use(day,1_000,100L);j.worker.drain()
 j.use(day.plusDays(1),1_200,200L);j.main.drain()
 t("Previous day queued reply rejected while new day query pending",j.use(day.plusDays(1),1_300,200L)==null && j.worker.work.size==1)
 println("Summary: ${n-fail}/$n, failures=$fail")
 check(fail==0){"$fail fixture failures"}
}
"""
    return stubs+"\n".join(fields)+"\n"+use+"\n"+invalidate+"\n"+tests

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("source_root",type=Path,nargs="?",default=Path(__file__).resolve().parents[1])
    ap.add_argument("--kotlin",type=Path,default=Path(os.getenv("KOTLIN_CLI_JARS","")))
    args=ap.parse_args()
    src=args.source_root/"app/src/main/java/com/shaanguard/studyfocus"
    lib=next(args.kotlin.glob("kotlin-stdlib-[0-9]*.jar"),None)
    if lib is None: ap.error("Set KOTLIN_CLI_JARS or --kotlin to the compiler/stdlib directory")
    with tempfile.TemporaryDirectory() as td:
        unit=Path(td)/"Fixture.kt";unit.write_text(fixture(src/"GuardService.kt"))
        out=Path(td)/"fixture.jar"
        files=[unit]+[src/name for name in ("GuardUsageState.kt","GuardDiagnosticProbe.kt") if (src/name).exists()]
        subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx400m","-cp",str(args.kotlin/"*"),
            "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-reflect","-no-stdlib","-jvm-target","1.8",
            "-classpath",str(lib),"-d",str(out),*map(str,files)],check=True)
        return subprocess.run(["java","-cp",f"{out}:{lib}","com.shaanguard.studyfocus.FixtureKt"]).returncode
if __name__=="__main__":
    raise SystemExit(main())
