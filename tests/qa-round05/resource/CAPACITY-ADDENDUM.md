# Round05 scene queue capacity addendum

Executed the extra scene capacity method on the existing isolated resource overlay
SHA256 478eb49158022694c930738771cdb53d822adc2330df38278b310a9c6147fe2f against the
prior exact full compile 197dc417e0862bfb016b382bb6117cf14810156528820f99f35ff4e637610cd9
and corresponding original linked resources. Actual native graphics Robolectric
API 30 and 35. All four SceneCompletionQA methods on each API, 8/8 total passed.
No production code change.

The SceneCache accepts only five non-Orbit themes times two appearances times three
subsampling levels: exactly 30 valid keys. The existing capacity is 30 keys, so
an additional *different valid key* cannot exist when 30 supported keys are held.
At 29 ready live keys and a trimmed LRU, a new attached/visible Pop Night sample4
request did accept the remaining key. With all 30 ready and the LRU empty, another
attached visible target for Pop Night sample4 joined its ready job. Both received
the same actual native Bitmap (180 px wide). Invalid family and sample rejected.
One pending coalesced main callback, no key overflow, all keys/targets released
after delivery.

The pre-existing 32-target-per-key cap still has an explicit false-return fallback.
With 32 synthetic live weak targets for one key deliberately waiting on main,
the 33rd attached visible view could not reserve another target. It remained on its
placeholder with pending=false; no automatic hidden retry was scheduled. When
main delivered the already queued results, normal visibility loss/re-entry
triggered a new request and successfully delivered the actual native sample4 art.
The change extends the bounded accounting until delivery, so under artificial
saturation this existing fallback can now extend over the ready interval. Do not
claim the saturated placeholder always heals automatically while continuously
shown. Ordinary observed UI has five art callsites: one current main page,
settings/theme picker with one sample4 instance per distinct non-Orbit theme,
a session receipt or planner/insights illustration. Detach/visibility loss cancels
the old generation. There is no ordinary observed way to maintain 32 same-key
pending visible targets; arbitrary synthetic view construction or abnormal repeated
dialog accumulation is a different scenario. Prefer bounded fallback to an
unbounded retry/polling mechanism for unsupported stress states.

Re-run the updated SceneCompletionQA.java (includes original three methods plus
exactKeyAndPerKeyCapacityVisibleBoundary) using the existing run-scene-completion.sh
and matching final integrated classes/resources. Test data and Views are synthetic;
native Bitmap decoding uses the project's own packaged artwork. This is not a
physical/device/emulator frame-time, memory or energy benchmark.
