# Disposable Android integration tests
Only run on an Android emulator you own; never a real or managed phone. The harness installs and clears the app's data in that disposable emulator, records synthetic screenshots, and explicitly enables/revokes a test device Accessibility service permission for a harmless sample app. There is no real personal study data.

Prerequisites: build the app, have a booted API26+ AOSP emulator with adb available, Python 3 and Tesseract, then:
```bash
bash tests/device-fixture/build-fixture.sh
for phase in setup offline timer ensure-rule insights themes settings admin guard; do
 python3 tests/device-smoke.py --serial emulator-5556 --fresh-disposable --phase "$phase" --out /tmp/student-focus-test-evidence || break
done
```

The default APK is the separately signed `Student-Focus-Themes-v0.3.0-preview.apk`. The optional original APK comparison is performed only if an original app happens to be installed on that disposable emulator. The original APK is neither required nor shipped in this source. Set `FOCUS_QA_ORIGINAL_SHA256` to the original artifact's expected SHA-256 if a deliberate comparison is desired. The tests never uninstall the original app. No personal Google account is needed. The "collect" phase removes only the configured tested package after privileges have been removed. The native runner records genuine outputs, not screenshots provided as design references.
