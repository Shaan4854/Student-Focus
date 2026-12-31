"""Theme-only change regression gates; source-level contracts, NOT Android runtime proof."""
from pathlib import Path
import hashlib
import json
import re
from collections import defaultdict
import unittest
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/"app/src/main/java/com/shaanguard/studyfocus"
BASE=json.loads((ROOT/"tests/theme_baseline_contract.json").read_text())
def sha(data): return hashlib.sha256(data).hexdigest()
def methods(path,targets):
    lines=path.read_text().splitlines(keepends=True)
    pattern=r'^    (?:private |override |internal |public )*(?:fun |val )'
    indexes=[n for n,l in enumerate(lines) if re.search(pattern,l)]
    out={}
    for i,n in enumerate(indexes):
        for t in targets:
            if re.search(r'\bfun '+re.escape(t)+r'\(',lines[n]):
                s=''.join(lines[n:(indexes[i+1] if i+1<len(indexes) else len(lines))]).strip()
                out[t]=sha(s.encode())
    return out

class Regression(unittest.TestCase):
    def test_data_engine_and_privileges_unchanged(self):
        for rel,expected in BASE['sha256'].items():
            with self.subTest(file=rel): self.assertEqual(sha((ROOT/rel).read_bytes()),expected)

    def test_enforcement_and_admin_policies_preserved(self):
        # Aesthetic revisions should not modify blocking or permission grant/revoke logic.
        for rel,expected in BASE['policy_method_sha256'].items():
            actual=methods(ROOT/rel,expected.keys())
            with self.subTest(file=rel): self.assertEqual(actual,expected)

    def test_manifest_keeps_minimal_capabilities_and_system_ui(self):
        m=ET.parse(ROOT/"app/src/main/AndroidManifest.xml").getroot()
        a="{http://schemas.android.com/apk/res/android}"
        names=lambda elems:{e.get(a+"name") for e in elems}
        self.assertEqual(names(m.findall("uses-permission")),{"android.permission.PACKAGE_USAGE_STATS","android.permission.INTERNET","android.permission.ACCESS_NOTIFICATION_POLICY"})
        app=m.find("application")
        self.assertEqual(app.get(a+"allowBackup"),"false")
        self.assertEqual(app.get(a+"usesCleartextTraffic"),"false")
        self.assertEqual(names(app.findall("activity/intent-filter/category")),{"android.intent.category.LAUNCHER"})
        components=set()
        for tag in ("service","receiver","activity"):
            for c in app.findall(tag):
                components.add((tag,c.get(a+"name").split('.')[-1],c.get(a+"exported"),c.get(a+"permission")))
        self.assertEqual(components,{
           ("activity","MainActivity","true",None),
           ("service","GuardService","true","android.permission.BIND_ACCESSIBILITY_SERVICE"),
           ("receiver","FocusAdminReceiver","true","android.permission.BIND_DEVICE_ADMIN"),
           ("receiver","FocusWidgetProvider","false",None),
           ("receiver","QuietExpiryReceiver","false",None),
           ("service","FocusTileService","true","android.permission.BIND_QUICK_SETTINGS_TILE"),
        })

    def test_actual_palette_text_contrast(self):
        source=(SRC/'UiKit.kt').read_text()
        fields=re.findall(r'val (\w+):String',source[source.index('private data class SkinPalette'):source.index('private data class SkinSpec')])
        pairs=[('ink','paper'),('ink','surface'),('muted','paper'),('muted','surface'),('accent','paper'),('accent','surface'),('accent','soft'),('ink','soft'),('actionInk','action'),('heroInk','hero'),('heroMuted','hero'),('heroAccent','hero')]
        def luminance(color):
            cv=[int(color[i:i+2],16)/255 for i in (1,3,5)]
            return sum(t*x for t,x in zip((.2126,.7152,.0722), [v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in cv]))
        def ratio(c1,c2):
            a,b=sorted([luminance(c1),luminance(c2)])
            return (b+.05)/(a+.05)
        entries=defaultdict(list);theme=None
        for line in source.splitlines():
            if ' to SkinSpec' in line:
                theme=re.search(r'"(.*?)" to SkinSpec',line).group(1)
                # Dark foreground reused on pastel status/metric chips.
                inks=re.findall(r'"(#[A-Fa-f0-9]{6})"',line)
                for bg in inks[1:]:
                    with self.subTest(theme=theme,chip=bg): self.assertGreaterEqual(ratio(inks[0],bg),4.5)
            elif 'SkinPalette("' in line:
                colors=dict(zip(fields,re.findall(r'"(#[A-Fa-f0-9]{6})"',line)))
                entries[theme].append(colors)
                values=[ratio(colors[a],colors[b]) for a,b in pairs]
                for (a,b),r in zip(pairs,values):
                    with self.subTest(theme=theme,palette=len(entries[theme]),pair=f'{a}/{b}'):
                        self.assertGreaterEqual(r,4.5)
                print(f'{theme} {"Daylight" if len(entries[theme])==1 else "Midnight"}: base palette minimum {min(values):.2f}:1')
        self.assertEqual(set(entries),{'orbit','paper','koi','signal','after','pop'})
        self.assertTrue(all(len(items)==2 and items[0]["paper"]!=items[1]["paper"] for items in entries.values()))

    def test_appearance_preference_and_legacy_mode_wiring(self):
        main=(SRC/'MainActivity.kt').read_text()
        toolkit=(SRC/'UiKit.kt').read_text()
        change=main[main.index('private fun appearanceChanged('):main.index('private fun themePicker()')]
        picker=main[main.index('private fun themePicker()'):main.index('private fun checkUpdates(')]
        self.assertIn('val style=validateStyle(styleId?:FocusStore.get(ctx).prefs.getString(THEME_KEY,null))',toolkit)
        self.assertIn('getBoolean("dark",false)',main)
        self.assertIn('val p=if(dark)spec.night else spec.day',toolkit)
        self.assertIn('val id=style?.let{UiKit.validateStyle(it)}?:savedStyle',change)
        self.assertIn('if(style!=null&&id!=savedStyle)edit.putString(UiKit.THEME_KEY,id)',change)
        self.assertIn('if(dark!=null&&mode!=savedDark)edit.putBoolean("dark",mode)',change)
        self.assertIn('recreate()',change)
        self.assertNotIn('GuardService.refresh',change)
        self.assertNotIn('setPrefs',change)
        for unwarranted in ('delete','clear','SessionStore','protection_enabled','consented','pause_until_wall'):
            self.assertNotIn(unwarranted,change)
        self.assertIn('UiKit.STYLES.forEachIndexed',picker)
        self.assertIn('appearanceChanged(style=id)',picker)
        self.assertIn('appearanceChanged(dark=on)',main)
        self.assertIn('if(ui.style=="orbit")todayPage()else themedTodayPage()',main)
    def test_guard_uses_selected_palette_with_same_controls(self):
        guard=(SRC/'GuardService.kt').read_text()
        show=guard[guard.index('private fun show('):guard.index('private fun pause()')]
        for token in ('UiKit(this, store.prefs.getBoolean("dark", false))',
                      'palette.paper','palette.ink','palette.skinAction','palette.skinActionInk',
                      'button("Return to my home screen",true)','button("Pause all protection for 5 min",false)',
                      'store.interventionGeneration()','store.recordIntervention(pkg,rule.mode'):
            self.assertIn(token,show)
        listener=guard[guard.index('override fun onSharedPreferenceChanged'):guard.index('private fun allowed()')]
        self.assertNotIn('theme_style',listener)
        self.assertNotIn('UiKit.THEME_KEY',listener)

    def test_native_and_real_data_sources(self):
        ui=(SRC/"MainActivity.kt").read_text()
        focus=(SRC/"FocusPages.kt").read_text()
        new_sources="\n".join(f.read_text() for f in SRC.glob("*.kt") if f.name!="UpdateChecker.kt")
        for actual in ("store.rules()", "SessionStore.snapshot"):
            self.assertIn(actual,ui)
        for actual in ("SessionStore.lastWeek", "SessionStore.entries", "SessionStore.plans", "SessionStore.timetable","UsageReader.today", "interventionCountToday()"):
            self.assertIn(actual,focus)
        for forbidden in ("import android.webkit.WebView","evaluateJavascript(","http://", "https://","openConnection(","java.net.Socket","HttpURLConnection"):
            self.assertNotIn(forbidden,new_sources)

    def test_approved_updater_scoped_and_opt_in(self):
        source=(SRC/"UpdateChecker.kt").read_text()
        for required in ('prefs.getBoolean(OPT_IN,false)', 'now - lastAttempt >= DAY_MS',
                         '"https://api.github.com/repos/$REPO/releases/latest"',
                         '"https://api.github.com/repos/$REPO/releases?per_page=10"',
                         'Shaan4854/Student-Focus', 'instanceFollowRedirects = false',
                         'connection.requestMethod = "GET"', 'connection.connectTimeout = 5_000',
                         'connection.readTimeout = 5_000', 'output.size()+read>LIMIT_BYTES',
                         'catch (_: Exception)', 'Your timer and rules still work offline.',
                         'if(!PublicReleasePolicy.allowed(activity.packageName,release)) return false',
                         'Intent.ACTION_VIEW', 'Intent.CATEGORY_BROWSABLE'):
            self.assertIn(required, source)
        for forbidden in ('REQUEST_INSTALL_PACKAGES','PackageInstaller','setHostnameVerifier','setSSLSocketFactory',
                          'setDoOutput(true)','http://','Authorization','access_token','SharedPreferences.clear'):
            self.assertNotIn(forbidden,source)

if __name__ == "__main__": unittest.main(verbosity=2)
