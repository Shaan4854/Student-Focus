"""Offline, dependency-free checks for the shipped Android platform declarations. Not runtime tests."""
import pathlib
import unittest
import xml.etree.ElementTree as et

ROOT = pathlib.Path(__file__).resolve().parents[1] / "app/src/main"
AND = "{http://schemas.android.com/apk/res/android}"
NINE = {"root", "file", "database", "sharedpref", "external", "device_root", "device_file", "device_database", "device_sharedpref"}

def xml(path):
    return et.parse(ROOT/path).getroot()
def attr(node, name, default=None):
    return node.get(AND+name, default)

class PlatformContract(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.man = xml("AndroidManifest.xml")
        cls.app = cls.man.find("application")

    def test_permission_allowlist_excludes_screenshot_overlay_admin_wakelock_installer(self):
        actual = {attr(x, "name") for x in self.man.findall("uses-permission")}
        self.assertEqual(actual, {"android.permission.PACKAGE_USAGE_STATS","android.permission.INTERNET","android.permission.ACCESS_NOTIFICATION_POLICY"})
        self.assertEqual(attr(self.app, "usesCleartextTraffic"), "false")

    def test_minimal_system_component_exposure(self):
        comps = {attr(x, "name"):(x.tag,attr(x,"exported"),attr(x,"permission")) for x in self.app if x.tag in {"activity","activity-alias","receiver","service","provider"}}
        self.assertEqual(comps, {
            ".MainActivity":("activity","true",None),
            ".GuardService":("service","true","android.permission.BIND_ACCESSIBILITY_SERVICE"),
            ".FocusAdminReceiver":("receiver","true","android.permission.BIND_DEVICE_ADMIN"),
            ".FocusWidgetProvider":("receiver","false",None),
            ".QuietExpiryReceiver":("receiver","false",None),
            ".FocusTileService":("service","true","android.permission.BIND_QUICK_SETTINGS_TILE")})

    def test_visibility_scoped(self):
        self.assertFalse(self.man.findall("queries/package"))
        intents=self.man.findall("queries/intent")
        self.assertEqual(len(intents),3)
        self.assertEqual({attr(a,"name") for i in intents for a in i.findall("action")},{"android.intent.action.MAIN","android.intent.action.DIAL"})
        self.assertEqual({attr(c,"name") for i in intents for c in i.findall("category")},{"android.intent.category.LAUNCHER","android.intent.category.HOME"})
        self.assertEqual({attr(x,"scheme") for i in intents for x in i.findall("data")},{"tel"})
        launcher_categories={attr(x,"name") for x in self.app.findall("activity/intent-filter/category")}
        self.assertEqual(launcher_categories,{"android.intent.category.LAUNCHER"})

    def test_explicit_backup_and_device_transfer_exclusions(self):
        self.assertEqual(attr(self.app,"allowBackup"),"false")
        self.assertEqual(attr(self.app,"fullBackupContent"),"@xml/backup_rules")
        self.assertEqual(attr(self.app,"dataExtractionRules"),"@xml/data_extraction_rules")
        legacy=xml("res/xml/backup_rules.xml")
        both=xml("res/xml/data_extraction_rules.xml")
        self.assertEqual({node.tag for node in both},{"cloud-backup","device-transfer"})
        for path in [legacy,both.find("cloud-backup"),both.find("device-transfer")]:
            self.assertEqual({node.tag for node in path},{"exclude"})
            self.assertEqual({node.get("domain") for node in path},NINE)
            self.assertEqual({node.get("path") for node in path},{"."})

    def test_admin_no_policies(self):
        policies=xml("res/xml/device_admin.xml").find("uses-policies")
        self.assertIsNotNone(policies)
        self.assertEqual(len(policies), 0)

    def test_guards_privacy_boundaries(self):
        cfg=xml("res/xml/guard_service.xml")
        self.assertEqual(attr(cfg,"accessibilityEventTypes"),"typeWindowStateChanged|typeWindowsChanged")
        self.assertEqual(attr(cfg,"canRetrieveWindowContent"),"true")
        self.assertEqual(set(attr(cfg,"accessibilityFlags").split("|")),{"flagReportViewIds","flagRetrieveInteractiveWindows"})
        for flag in ["canPerformGestures","canTakeScreenshot","canRequestFilterKeyEvents","canRequestTouchExplorationMode","isAccessibilityTool"]:
            self.assertNotEqual(attr(cfg,flag), "true")

    def test_widget_is_optin_home_only_no_timer(self):
        cfg=xml("res/xml/widget_info.xml")
        self.assertEqual(attr(cfg,"updatePeriodMillis"),"0")
        self.assertEqual(attr(cfg,"widgetCategory"),"home_screen")
        self.assertEqual(attr(cfg,"initialLayout"),"@layout/focus_widget")
        layout=xml("res/layout/focus_widget.xml")
        self.assertEqual(attr(layout,"id"),"@+id/widget_open")
        self.assertEqual(attr(layout,"contentDescription"),"@string/widget_description")

if __name__ == "__main__": unittest.main(verbosity=2)
