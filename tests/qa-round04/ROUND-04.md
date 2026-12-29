# Round 04 — bounded selective recovery, source-only

Base: Round03 exact source candidate `e2f90e2071343c9ee30dc41a0d14988159264103`. Inherits proposed ledger schema migration. This is not a signed install, a proven phone migration, or a verified fix for the reported Vivo failure. Keep the previous signed preview intact. No new signer or version was issued.

## Causal finding from the tested control flow

If a normal selective screen has been proven, then an in-app Content/Selected event is queued and the root temporarily becomes unavailable, the earlier service forgets the target and disables granular events. Its existing one-shot 240ms discovery can also see no proof. A later valid dedicated screen's same-app cue then goes unnoticed until another base event. An opt-in diagnostic can retain an earlier normal/no-match result. This is a concrete conditional source-flow liveness defect, not proof of the frequency of this sequence in current retail apps or of the actual Vivo cause.

First candidate retained a single exact-package cue after the existing delayed discovery, tightly constrained by the original proof. Matched host fixture **22/28→28/28**. Independent adversarial tests then found that null-root BASE events could prematurely erase the lease, and that delayed callbacks could extend its nominal window. Final correction retains only an already-existing unexpired lease on inconclusive root metadata; known departure/lock/rule changes clear it; one target event consumes it and checks unchanged strong foreground proof. The extra cue's absolute deadline is at most 240+800 ms from the original recoverable proof loss, never refreshed after delayed execution. Expiry performs no root query; stale callback guards are synthetic defense-in-depth. Ordinary prior BASE/whole-app retry unchanged. The exact augmented source test matrix **11/21→21/21**. When known same-target metadata is present but full window proof subsequently fails, normal conservative BASE discovery may still miss; no promise of universal liveness or broad scanning.

No added permission/privileged behavior, OCR, screen recording, raw UI content logging, event text reads, polling loop, or classifier loosened. Full focused-window proof digest unchanged: `576f85bf4ecdf09fbf5df656244d44737f4500992999839825759f135c4a15bd`. GranularClassifier.kt and service/manifest XML unchanged; fail open under ambiguity. An eligible same-app cue can add one bounded proof attempt; physical energy cost is not measured.

## Current diagnostic and sampling

The optional local reason is a single historical result, not a sequence or evidence of current enforcement. A negative/waiting previous result can become inconclusive when a new same-target recheck cannot prove its window; a prior proven attachment remains explicitly historical. Start a fresh diagnostic for each surface: open one configured ordinary app all-day rule first, confirm visible interruption and recovery. For a selective rule use one dedicated public target (Shorts/Reels etc.) or ordinary video/search/messages as **separate** trials and record whether an interruption actually appeared, plus the local reason. Avoid raw content or personal history. Wait about two seconds and return to diagnostics; stop/clear afterwards. No actual handset evidence supplied yet.

## Exact integrated verification

Initial integrated 33 host groups passed. After independent hardening, all affected final gate groups reran: Python 94 passes/one optional skip, 92 guard contracts, 40/40 routing, 17 cases/142 exact proof assertions, selective 28/28, bounded lease 21/21, usage lifecycle 17/17. Unchanged suites ran before the hardening and their code was unaffected. Independent exact compiled final on API30 and API35: framework proof/classifier 30/30 combined, diagnostics 34/34 combined, and four matched BASE dispatch scenarios retained the original deadline and consumed one unknown same-package cue without overlay or renewal (all four lost their lease on the provisional jar). These are synthetic framework checks, not physical retail trials.

Final 81 production/build input files matched the independently compiled corrected snapshot; pinned AAPT2, Kotlin/JVM, D8, alignment, ZIP CRC and permission/component gate passed, unsigned internal only. Final GuardService SHA `31253c49c7c8ab2e8fe8bff3ad1fcd50179f7c1edb20b17ff0cca29105b410f0`, app.jar `197dc417e0862bfb016b382bb6117cf14810156528820f99f35ff4e637610cd9`, linked resources `33c54a114da072337dda564cd34b581ae0d688fca6208d0d2c710b98b33ab089`. No installed update, real Accessibility binding or physical energy claim.

- [Selective recovery baseline and field pilot](SELECTIVE-RECOVERY-REPORT.md)
- [Independent lease hardening review](LEASE-HARDENING-REPORT.md)
- [Exact hardened compiled validation and reproducible tests](independent/Student-Focus-Round04-Independent-QA.md)

The four granular feature families still remain experimental until current retail app/version and real phone tests establish false-positive/negative results. Keep the signed `.2` preview and its local records untouched. No release or main merge.
