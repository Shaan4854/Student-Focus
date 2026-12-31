# Round 46 — YouTube creator Study Mode, from opt-in to a recoverable interruption

**Question.** If a student actually picks YouTube and sets a creator rule, does the rule they saw in the editor become the rule used when they return to a video? Prior checks of owner recognition and creator matching were not a substitute for this path. This round adds a matched UI-to-service fixture, not another classifier heuristic.

**Seven journeys.**

1. Declining creator-field consent leaves SQLite empty and the listed creator open; retrying with explicit consent enables the expected interruption.
2. Two separately saved study lists span ASCII and Devanagari; a distinct explicit deny outranks an overlapping allow, and an unlisted creator still triggers the study limit.
3. A saved Devanagari nukta spelling matches its canonically equivalent Unicode presentation. A display name without an @, a materially different spelling, and a longer handle do not match a deny rule.
4. With a study list, a proven unlisted watch owner interrupts; duplicate owners, no known owner, search input, and an owner-shaped Home recommendation release or stay open. A newly recognized owner can interrupt again.
5. Switching an unsaved deny draft to allow clears its per-rule consent. A second agreement saves exactly the selected mode and inverts its behavior.
6. Mixed-script input outside the supported handle syntax does not save an allowlist. Replacing it with a supported handle allows the saved creator; unsupported live identity remains open, while an unlisted recognized creator pauses.
7. Departing to Android Settings removes the attached panel. Disabling the saved creator rule does not require a new creator-access opt-in, leaves its target intact and does not interrupt a later visit.

**Evidence chain.** Real MainActivity Rules → app picker/search → Android Spinner/text box, consent and Save → native SQLite rules → compiled GuardService → Android host window and attached recovery panel → intervention count. The optional app-wide preference and service connection are seeded; the per-rule opt-in is interacted with. Package metadata, window trees, system connection and events are authored fixtures, not retail observations. No student data, real account, external video, competing app code or network traffic.

**Result and limits.** See matched-results.txt. This is a regression-only round. It does not claim to fix a failure on a Vivo, verify every YouTube layout, improve battery usage, or prove Android accessibility permission was actually granted. Unsupported scripts and ambiguous screens deliberately remain open. No production class, permission, configuration, compatibility threshold or release changed; no signed APK is supplied.

**Replay.** Use the pinned SDK 35/Kotlin offline compile (tools/compile-only.sh). Set FOCUS_QA_COMPILE_DIR to the corresponding output, FOCUS_TOOLCHAIN to the pinned tools, FOCUS_ROBO_QA_HOME to the Robolectric 4.15.1 deps/android jars, FOCUS_QA_OUTPUT_DIR to a new absolute directory, and FOCUS_QA_LOCALE to en-rUS or hi-rIN, then run bash tests/qa-round46/run-framework.sh. The runner also uses the unchanged R24 and R38 helpers for Android nodes, visible controls and worker settlement, not their pre-seeded behavioral tests. Baseline R45 commit be6cc51d34a552e731fb68add1cbf38f19e837c3; repeat the same runner against both independent builds. Locale selects Android configuration, not evidence of Hindi translation or real keyboard/TalkBack use. Removing tests/qa-round46 rolls this test-only change back.
