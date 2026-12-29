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
    fun hasAccess(c:Any)=granted
    fun usedTodayMs(c:Any,pkg:String):Long? {
        SystemClock.tick+=readDelay
        return if (granted) sample else null
    }
}
class Queue {
    val work=ArrayDeque<()->Unit>()
    fun execute(f:()->Unit){ work.addLast(f) }
    fun post(f:()->Unit){ work.addLast(f) }
    fun postDelayed(f:()->Unit,ms:Long) { /* Fixture does not need the delayed resume callback. */ }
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
    fun listenGranular(enable:Boolean){}
    fun evaluate(){}
"""
    tests = """
    fun use(day:LocalDate,now:Long)=usage(observed,day,now)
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
