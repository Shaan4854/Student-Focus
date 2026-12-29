#!/usr/bin/env python3
"""Independent lease ordering checks using exact production extracted routing.
Authored Android events, elapsed clock, Handler queue and proof outcomes only.
No third-party app, private data, service connection or physical-device claims.
"""
from pathlib import Path
import argparse,importlib.util,subprocess,tempfile

CASES=r'''
    // Independent test layer. BASE proof must not paint or renew an inconclusive
    // temporary lease. Exact original same-target cue remains the only extra chance.
    for(kind in 0..2){
        h=lost()
        val until=h.recoverySignalDeadline;val oldExpiry=h.recoveryExpiry
        val proofs=h.proofs;val roots=h.rootReads
        check(h.activeRoot==null)
        when(kind) {
          0 -> h.state(SYSTEM)
          1 -> h.window(SYSTEM)
          else -> h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,SYSTEM,Event.WINDOWS_CHANGE_FOCUSED))
        }
        t("inconclusive unrelated BASE kind=$kind keeps original lease without proof/renewal",
          h.recoveryTarget==TARGET&&h.recoverySignalDeadline==until&&h.recoveryExpiry===oldExpiry&&h.proofs==proofs&&h.rootReads==roots+1)
        h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true
        h.signal(TARGET,kind%2==0)
        t("one current dedicated target cue after inconclusive BASE kind=$kind",h.shown&&h.proofs==proofs+1&&h.recoveryTarget==null)
    }
    h=lost();val deadline=h.recoverySignalDeadline;val count=h.proofs
    h.onAccessibilityEvent(Event(Event.TYPE_WINDOWS_CHANGED,SYSTEM,16))
    t("irrelevant title-only BASE does not discover, expire or extend lease",
      h.recoverySignalDeadline==deadline&&h.proofs==count&&h.recoveryTarget==TARGET)
    h.foreground(TARGET);h.proofAvailable=true;h.dedicated=true
    SystemClock.now=deadline;h.signal(TARGET)
    t("exact half-open expiry uses elapsed realtime before queued expiry callback",!h.shown&&h.proofs==count&&h.recoveryTarget==null)
    h=lost();h.foreground(SETTINGS);h.window(SYSTEM)
    val detached=h.proofs;h.foreground(TARGET);h.signal(TARGET)
    t("unrelated geometry BASE with known Settings root clears recovery",!h.shown&&h.proofs==detached&&h.recoveryTarget==null&&!h.granularListening)
    h=lost();h.onAccessibilityEvent(null);val lostCount=h.proofs;h.foreground(TARGET);h.signal(TARGET)
    t("null event object cancels all callbacks and does not reincarnate lease",h.recoveryTarget==null&&h.proofs==lostCount&&h.main.jobs.isEmpty())
    h=lost();val lockCount=h.proofs;h.allowedNow=false;h.state(SYSTEM);h.foreground(TARGET);h.signal(TARGET)
    t("out-of-date opt-in before lifecycle callback cannot preserve lease",!h.shown&&h.proofs==lockCount&&h.recoveryTarget==null)
    h=lost();val oldDeadline=h.recoverySignalDeadline;val oldLease=h.recoveryExpiry
    h.clearForLifecycle();h.foreground(TARGET);h.proofAvailable=true;h.dedicated=false;h.state(TARGET)
    h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=null;h.main.advance(240)
    check(h.recoveryTarget==TARGET)
    val renewed=h.recoverySignalDeadline;val newExpiry=h.recoveryExpiry
    t("normal queue cancels prior exact same-target expiry on reentry",renewed>oldDeadline&&newExpiry!==oldLease&&h.main.jobs.none{it.runnable===oldLease})
    h.main.advance(oldDeadline-SystemClock.now)
    t("old scheduled deadline cannot kill replacement lease through legitimate Handler ordering",h.recoveryTarget==TARGET&&h.recoverySignalDeadline==renewed)
    val beforeInjected=h.proofs
    oldLease!!.run()
    t("injected stale expiry defensive guard does not kill replacement same-package lease",h.recoveryTarget==TARGET&&h.recoveryExpiry===newExpiry&&h.proofs==beforeInjected)
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);val oldRetry=h.recovery!!
    h.clearForLifecycle();h.foreground(TARGET);h.proofAvailable=true;h.state(TARGET)
    h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=null
    val newRetry=h.recovery!!;val pending=h.main.jobs.size;val baseReads=h.rootReads
    check(oldRetry!==newRetry)
    oldRetry.run()
    t("injected stale discovery callback cannot consume or replace newer retry",h.recovery===newRetry&&h.recoveryTarget==null&&h.main.jobs.size==pending&&h.rootReads==baseReads)
    // Real delayed handler scenario: delayed callback after elapsed-time jump.
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=null
    val skippedReads=h.rootReads
    SystemClock.now+=1_041
    h.main.advance(0)
    t("an overdue 240ms discovery cannot begin fresh 800ms temporary monitoring beyond original 1040ms window",h.recoveryTarget==null&&!h.granularListening&&h.main.jobs.isEmpty()&&h.rootReads==skippedReads)
    h=live();h.proofAvailable=false;h.signal(TARGET);h.main.advance(200);h.activeRoot=null
    val began=SystemClock.now
    SystemClock.now+=640;h.main.advance(0)
    t("late but eligible retry preserves unused original window instead of extending it",
      h.recoveryTarget==TARGET&&h.recoverySignalDeadline==began+1040)
    h=live();h.proofAvailable=false;h.state(TARGET);h.activeRoot=null
    val oldBaseReads=h.rootReads
    SystemClock.now+=2_000;h.main.advance(0)
    t("legacy ordinary BASE retry still performs its one discovery after a delayed handler",h.rootReads==oldBaseReads+1&&h.recoveryTarget==null&&!h.granularListening)
    // New scenarios deliberately distinguish known foreign focus / failed proof.
    h=lost();h.foreground(TARGET);h.proofAvailable=false;h.dedicated=true
    h.signal(TARGET);val missed=h.proofs
    repeat(2_000){h.signal(TARGET,it%2==0)}
    t("one failed leased cue cannot form self-renewing polling under same-package storms",!h.shown&&h.proofs==missed&&h.main.jobs.isEmpty())
    h=lost();h.foreground(TARGET);h.dedicated=false;h.proofAvailable=true;h.signal(TARGET,true)
    t("known ordinary screen still untouched through leased recovery",h.observed==TARGET&&!h.shown&&h.main.jobs.isEmpty())
    h=lost();h.foreground(HOME);h.dedicated=true;h.proofAvailable=true;h.signal(TARGET)
    t("known foreign foreground cannot show even when old cue is dedicated",!h.shown&&h.main.jobs.isEmpty())
'''

def main():
    p=argparse.ArgumentParser()
    p.add_argument("source",type=Path);p.add_argument("--kotlin",type=Path,required=True)
    p.add_argument("--harness",type=Path,default=None)
    a=p.parse_args();src=a.source/"app/src/main/java/com/shaanguard/studyfocus"
    original=a.harness or a.source/"tests/repro-selective-recovery.py"
    spec=importlib.util.spec_from_file_location("router",original)
    m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
    raw=(src/"GuardService.kt").read_text()
    # Separate this test's new assertions from the inherited 28 vectors.
    code=m.code(raw)
    begin=code.index('    var h=live();h.signal(TARGET);')
    end=code.index('    println("RESULT',begin)
    code=code[:begin]+'    var h=lost()\n'+CASES+code[end:]
    with tempfile.TemporaryDirectory() as d:
        td=Path(d); kt=td/"Lease.kt";kt.write_text(code)
        lib=next(a.kotlin.glob("kotlin-stdlib-[0-9]*.jar"));jar=td/"independent.jar"
        subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx450m","-cp",str(a.kotlin/"*"),"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-reflect","-no-stdlib","-jvm-target","1.8","-classpath",str(lib),"-d",str(jar),str(src/"GuardDiagnosticProbe.kt"),str(kt)],check=True)
        return subprocess.run(["java","-cp",f"{jar}:{lib}","com.shaanguard.studyfocus.LeaseKt"]).returncode

if __name__=="__main__":raise SystemExit(main())
