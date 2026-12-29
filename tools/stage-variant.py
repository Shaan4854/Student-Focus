#!/usr/bin/env python3
"""Stage a separate install identity without changing its Kotlin namespace or user data."""
import argparse
import shutil
import xml.etree.ElementTree as ET
from pathlib import Path

ORIGINAL = "com.shaanguard.studyfocus"
IDENTITIES = {
    "original": ORIGINAL,
    "themes": ORIGINAL + ".themes",
    "lab": ORIGINAL + ".lab",
    "lab-candidate": ORIGINAL + ".hardened.lab",
    "calm-preview": ORIGINAL + ".calm.preview.lab",
}
LABELS = {"themes": "Themes", "lab": "Lab", "lab-candidate": "Lab RC", "calm-preview": "Calm Preview"}
OFFLINE = {"lab", "lab-candidate", "calm-preview"}
A = "{http://schemas.android.com/apk/res/android}"


def replace_once(path, before, after):
    source = path.read_text()
    if source.count(before) != 1:
        raise ValueError("Review staging hook after source change: " + str(path.name))
    path.write_text(source.replace(before, after))


def stage(source, dest, variant):
    shutil.copytree(source, dest)
    ET.register_namespace("android", A[1:-1])
    manifest = dest / "AndroidManifest.xml"
    doc = ET.parse(manifest)
    root = doc.getroot()
    if root.get("package") != ORIGINAL:
        raise ValueError("Unexpected source package")
    java = dest / "java/com/shaanguard/studyfocus"
    # All produced variants fail open for app configuration and recovery in every sibling.
    before = "packageName == ownPackage || packageName in essential"
    after = " || ".join(["packageName == ownPackage"] +
                        [f'packageName == "{pkg}"' for pkg in IDENTITIES.values()] +
                        ["packageName in essential"])
    replace_once(java / "Core.kt", before, after)
    if variant == "original":
        return

    root.set("package", IDENTITIES[variant])
    for component in root.find("application"):
        if component.tag not in ("activity", "activity-alias", "service", "receiver", "provider"):
            continue
        for attr in ("name", "targetActivity"):
            name = component.get(A + attr)
            if name and name.startswith("."):
                component.set(A + attr, ORIGINAL + name)
        if component.get(A + "authorities") is not None:
            raise ValueError("Review authority collision before building")
    if variant in OFFLINE:
        network = [e for e in root.findall("uses-permission") if e.get(A + "name") == "android.permission.INTERNET"]
        if len(network) != 1:
            raise ValueError("Review offline variant network policy")
        root.remove(network[0])
    doc.write(manifest, encoding="utf-8", xml_declaration=True)
    if variant == "calm-preview":
        # If the stock App Info intent fails, refer to this install, not the older RC.
        replace_once(java / "MainActivity.kt",
                     "Open Android Settings → Apps → Student Focus Lab RC → App info.",
                     "Open Android Settings → Apps → ${getString(R.string.app_name)} → App info.")
    role = LABELS[variant]
    labels = {
        "app_name": "Student Focus " + role,
        "guard_name": "Student Focus " + role + " · app rules",
        "admin_label": "Student Focus " + role + " · uninstall reminder",
        "widget_name": role + " timer shortcut", "tile_name": role + " focus timer",
        "widget_description": "Open the Student Focus " + role + " timer",
    }
    res = dest / "res/values/strings.xml"
    resources = ET.parse(res)
    for el in resources.getroot():
        if el.get("name") in labels:
            el.text = labels[el.get("name")]
    resources.write(res, encoding="utf-8", xml_declaration=True)
    replace_once(java / "Platform.kt", '.setAction("com.shaanguard.studyfocus.OPEN_FOCUS")',
                 '.setAction(context.packageName + ".OPEN_FOCUS")')


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("dest", type=Path)
    parser.add_argument("variant", choices=IDENTITIES)
    args = parser.parse_args()
    stage(args.source, args.dest, args.variant)
