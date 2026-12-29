# Session store adversarial fixture

Run from the frozen source checkout with pinned Kotlin CLI 2.1.20 and org.json
20240303 JAR paths as documented in tests/RELIABILITY.md:

```sh
bash tests/run-session-storage-tests.sh
bash tests/run-session-storage-tests.sh "$PWD" legacy
# Optional historical reproduction on the exact 0.4.3 source archive, extracted:
bash tests/run-session-storage-tests.sh /path/to/Student-Focus-v0.4.3-Source-QA legacy
```

The historical run should fail with both clock-jump data-erasure regressions.
The current release should pass both regression cases. The candidate-mode suite
exercises actual SessionStore/FocusStore source (only wall/elapsed clock inputs are
controlled; Android UsageReader is excluded because it needs real OS events).
Android Context/SharedPreferences/SQLiteOpenHelper calls are supplied by small
test-only shims; SQL is genuinely executed by Python's SQLite in a newly created
temporary directory. No emulator, phone, real user data, signing, networking or
existing DB is used. A simulated process reload clears the actual in-memory
SessionStore cache and reopens the same synthetic SQLite file. Reboot fixtures
change the boot counter and monotonic epoch. Durable preference semantics,
power-loss guarantees and physical-device lifecycle/performance/battery still
need Android runtime validation. Do not install these fixtures in the app.

The tests include exact-ID receipt after wall rollback, concurrent Start and Save,
failed SQL archive rollback/retry, duplicate/stale pause-resume-save, monotonic
timing, persisted visible and lifecycle checkpoints, reboot interruption,
paused recovery, local midnight, trusted and anomalous date/zone/boot evidence,
deferred expiry after durable preference failure, normal 365/90-day expiration,
last-started configuration recovery, bounded bound-parameter history queries,
and actual completion counts. The fixture's controlled clock and callback
intervals are not a claim of OEM timer scheduling or battery savings.
