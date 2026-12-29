"""Fail-closed controls for destructive smoke QA on synthetic AOSP emulators only."""
from dataclasses import dataclass, asdict
import hashlib
import json
import re
from pathlib import Path

NAMESPACE = "com.shaanguard.studyfocus"
KNOWN_PACKAGES = {NAMESPACE, NAMESPACE+".themes", NAMESPACE+".lab", NAMESPACE+".hardened.lab"}
ERASING_PHASES = {"setup", "collect"}
QA_SCOPE = "disposable-emulator-smoke-not-migration"


def require(ok, message):
    # Do not let python -O disable safeguards.
    if not ok:
        raise RuntimeError(message)


@dataclass(frozen=True)
class Candidate:
    apk_sha256: str
    package: str
    version_name: str
    version_code: int


def validate_intent(serial, fresh_disposable, erase_test_data, phase, package):
    require(fresh_disposable, "Explicit --fresh-disposable consent is required for synthetic QA.")
    require(re.fullmatch(r"emulator-[0-9]+", serial) is not None,
            "Only a disposable synthetic emulator serial is allowed, never a user's phone.")
    require(package in KNOWN_PACKAGES, "Unsupported Student Focus test package.")
    if phase in ERASING_PHASES:
        require(erase_test_data, "--erase-test-data is required for setup (clear) or collect (uninstall).")


def verify_apk(path, expected_sha, expected_package, expected_version_name,
               expected_version_code, badging):
    require(isinstance(expected_sha, str) and re.fullmatch(r"[a-fA-F0-9]{64}", expected_sha) is not None,
            "Provide the independently expected APK SHA-256.")
    require(isinstance(expected_version_name, str) and bool(expected_version_name.strip()),
            "Provide the expected APK version name.")
    require(isinstance(expected_version_code, int) and expected_version_code > 0,
            "Provide the positive expected APK version code.")
    require(path.is_file(), "Candidate APK is missing.")
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    require(digest == expected_sha.lower(), "Local APK SHA-256 does not match the expected candidate.")
    line = next((s for s in badging(path).splitlines() if s.startswith("package: ")), "")
    require(bool(line), "Cannot verify packaged APK identity via aapt2.")
    fields = dict(re.findall(r"\b(name|versionCode|versionName)='([^']*)'", line))
    require(fields.get("name") == expected_package
            and fields.get("versionName") == expected_version_name
            and fields.get("versionCode") == str(expected_version_code),
            "Packaged APK identity/version differs from the expected candidate.")
    return Candidate(digest, expected_package, expected_version_name, expected_version_code)


def verify_disposable_device(getprop):
    require(getprop("sys.boot_completed") == "1", "Synthetic emulator not fully booted.")
    require(getprop("ro.kernel.qemu") == "1" or getprop("ro.boot.qemu") == "1",
            "Android did not confirm a QEMU emulator; refusing all device mutations.")
    require(getprop("ro.build.type") in {"userdebug", "eng"},
            "Require a disposable AOSP debug/engineering emulator, not a retail user image.")


def verify_installed(candidate, installed_digest):
    require(installed_digest == candidate.apk_sha256,
            "Installed APK is absent/different; refusing test actions against unintended app version.")


def prepare_output(out, candidate, serial, phase):
    """Reject mixed APK evidence, and require a new directory for a destructive setup."""
    context = dict(asdict(candidate), device=serial, qa_scope=QA_SCOPE, migration_test=False)
    marker = out / "smoke-context.json"
    if out.exists() and any(out.iterdir()):
        require(phase != "setup", "Destructive fresh setup requires a new empty evidence directory.")
        require(marker.is_file() and json.loads(marker.read_text()) == context,
                "Evidence directory belongs to another or unverified smoke run; use a new directory.")
    else:
        out.mkdir(parents=True, exist_ok=True)
        marker.write_text(json.dumps(context, indent=2)+"\n")
    return context
