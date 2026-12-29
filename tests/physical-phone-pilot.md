# Student Focus Lab • on-phone selective blocking pilot

No live YouTube, Instagram, Facebook or Snapchat result is claimed here. The exercises below are a proposed acceptance test, not a promise or a checklist of already passed items.

## Before starting
- Choose one consenting tester and their own Android handset. No administrator activation, inspection of private messages, or data upload is required for this pilot. Keep the existing app installed. Confirm the exact signed candidate's install track and signer before attempting an update; do not uninstall an existing app to fix a signature mismatch.
- Record only candidate APK SHA-256, install package/version, phone model, Android release, app version, locale, orientation, display scaling and power-saver state. Do not record usernames, private URLs, chat text, browsing history or account credentials.
- Enable only the selected candidate's voluntary accessibility/protection feature. Disable overlapping experimental rules, cloned-app protection and other overlay tests. Keep whole-app block, schedules, app quotas and focus-only restrictions off. Apply **one** Shorts or equivalent CLIPS rule. Normal YouTube behavior is the negative control. Use public test content.
- First confirm stock Android settings, home launcher, navigation and dialer remain reachable. Stop immediately on a stuck overlay; use the in-app five-minute pause or turn off its accessibility service in normal Android Settings.

## One ruled app per run
| State tested | Action | Independent measures |
| --- | --- | --- |
| Direct dedicated Shorts player | Five opens of a public Short using normal UI. Reset to a known starting state between attempts (allow normal propagation). | Count blocks / 5. Record visible block latency if possible. |
| Normal educational long-form watch | Five independent opens of the same known ordinary educational video from search. Stay through first playback and navigate its controls. | Count **unwanted** blocks / 5. |
| Search and listings | From a plain search screen type a query; scroll ordinary results including Shorts thumbnails. Repeat with keyboard open and closed. | No block/obscured search, editable text or results preview. |
| Explicit Shorts nav vs player | Leave the target player via Back/Home, open ordinary content; if the optional app has a Shorts tab/shelf, merely seeing its icon must not block. | Zero retained/stale overlays after exit (note transition duration). |
| Stock OS recovery | With overlay visible, use Home; open Android Settings. Test IME and normal orientation changes. | OS and keyboard unobstructed. No retroactive re-block outside selected app. |
| Recovery and opt-out | Tap the visible five-minute pause. On completion disable the test rule/service via normal Settings. | Pause takes effect, rule disabled ⇒ no further interruption. No reported behavior based on camera, microphone or logs. |

Use the same controls per social app with its CLIPS rule only: five dedicated Reels/Spotlight opens vs five ordinary feed, educational, chat or DM screens. Use an empty chat or draft sandbox; do not open any personal messages for testing. Check recovery after a preview card and after returning to study material. For browser/creator/Home rules use independent sessions; an allowlist must not mask a Shorts defect.

**Initial pass bar on this specific device/app combination:** 5/5 intended blocks, 0/5 false blocks on normal content, all search/navigation/recovery checks pass. Unknown/changed layouts staying unblocked should be reported as an *unsupported layout / false negative*, not hidden by calling it intentional. One device or five trials is not proof of universal support.

Record counts separately for each app: positives [__/5]; false positives [__/5]; search clear [Y/N]; no stale overlay [Y/N]; exact tested combination [____]. If any check fails, disable only the tested rule and describe the screen type and visible outcome, without transmitting content.

## Battery is a separate question
This pilot does not estimate battery savings. Emulators, memory, CPU or event counts cannot establish a real battery percentage. If separately approved, compare paired rule-enabled vs rule-disabled workloads on the same handset under matched brightness, content duration, network, temperature and power conditions. Record energy/usage only through supported local instrumentation. No always-on telemetry or polling is needed.
