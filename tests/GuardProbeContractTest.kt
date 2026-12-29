package com.shaanguard.studyfocus

/** Runs production probe exactly, no Android stubs or device. */
fun main() {
    var tests=0
    fun expect(reason: GuardProbeReason?) {
        check(GuardDiagnosticProbe.latest==reason) {
            "expected $reason, got ${GuardDiagnosticProbe.latest}"
        }
        tests++
    }
    GuardDiagnosticProbe.clear()
    expect(null)
    GuardProbeReason.entries.forEach { GuardDiagnosticProbe.record(it); expect(null) }
    GuardDiagnosticProbe.begin()
    expect(GuardProbeReason.WAITING)
    // Not a configured target-entry evaluation: ordinary departure must not overwrite.
    GuardDiagnosticProbe.record(GuardProbeReason.PACKAGE_MISMATCH,false)
    expect(GuardProbeReason.WAITING)
    GuardProbeReason.entries.filterNot { it==GuardProbeReason.WAITING }.forEach {
        GuardDiagnosticProbe.record(it)
        expect(it)
        GuardDiagnosticProbe.record(GuardProbeReason.NOT_FOCUSED,false)
        expect(it)
    }
    GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)
    expect(GuardProbeReason.OVERLAY_ATTACHED)
    GuardDiagnosticProbe.record(GuardProbeReason.PACKAGE_MISMATCH,false)
    expect(GuardProbeReason.OVERLAY_ATTACHED)
    GuardDiagnosticProbe.clear()
    expect(null)
    GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)
    expect(null)
    GuardDiagnosticProbe.begin()
    expect(GuardProbeReason.WAITING)
    GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_PENDING)
    expect(GuardProbeReason.OVERLAY_PENDING)
    GuardDiagnosticProbe.clear()
    GuardDiagnosticProbe.record(GuardProbeReason.OVERLAY_ATTACHED)
    expect(null)
    GuardDiagnosticProbe.begin()
    GuardDiagnosticProbe.begin()
    expect(GuardProbeReason.WAITING)
    GuardDiagnosticProbe.clear()
    expect(null)
    println("Guard probe contract: $tests assertions passed (production memory-only state, not Android UI)")
}
