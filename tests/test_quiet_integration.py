"""Static checks for the UI and explicit non-exported recovery boundary (not runtime proof)."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/'app/src/main/java/com/shaanguard/studyfocus'
class QuietIntegration(unittest.TestCase):
    def test_reset_has_verified_recovery_or_warns(self):
        text=(SRC/'MainActivity.kt').read_text()
        reset=text[text.index('private fun resetDialog()'):]
        self.assertLess(reset.index('NotificationFocus.stopForReset(this)'),reset.index('store.prefs.edit().clear()'))
        self.assertIn('if(quietStopped)',reset)
        self.assertIn('Check Android Modes',reset)
    def test_explicit_settings_and_no_listener(self):
        text=(SRC/'MainActivity.kt').read_text()
        self.assertIn('NotificationFocus.showControls(this) { refresh() }',text)
        self.assertIn('NotificationFocus.reconcile(this)',text)
        xml=ET.parse(ROOT/'app/src/main/AndroidManifest.xml').getroot(); a='{http://schemas.android.com/apk/res/android}'
        receivers=[r for r in xml.find('application').findall('receiver') if r.get(a+'name')=='.QuietExpiryReceiver']
        self.assertEqual(len(receivers),1); self.assertEqual(receivers[0].get(a+'exported'),'false')
        self.assertFalse(receivers[0].findall('intent-filter'))
        self.assertNotIn('android.permission.BIND_NOTIFICATION_LISTENER_SERVICE',(ROOT/'app/src/main/AndroidManifest.xml').read_text())
if __name__=='__main__':unittest.main()
