import android.app.*;import android.content.pm.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;import static org.junit.Assert.*;
/** Negative control using the exact, separately staged offline Calm Preview inputs. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi") @LooperMode(LooperMode.Mode.PAUSED)
public class OfflineUpdateControlsQA {
 boolean has(View v,String t){if(t.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())||v instanceof TextView && t.contentEquals(((TextView)v).getText()))return true;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(has(((ViewGroup)v).getChildAt(i),t))return true;return false;}
 @Test public void staleOptInDoesNotExposeNetworkControlsOrStartAnUpdateAttempt() throws Exception{
  Application app=RuntimeEnvironment.getApplication();assertEquals("com.shaanguard.studyfocus.calm.preview.lab",app.getPackageName());
  String[] perms=app.getPackageManager().getPackageInfo(app.getPackageName(),PackageManager.GET_PERMISSIONS).requestedPermissions;
  assertFalse(java.util.Arrays.asList(perms).contains("android.permission.INTERNET"));
  android.content.SharedPreferences prefs=FocusStore.Companion.get(app).getPrefs();prefs.edit().putBoolean("updates_on_open",true).remove("updates_last_attempt_ms").commit();
  ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);MainActivity a=ctl.get();
  a.navigate("settings");Shadows.shadowOf(Looper.getMainLooper()).idle();View v=a.getWindow().getDecorView();
  assertTrue(has(v,"Privacy"));assertFalse(has(v,"Check for updates"));assertFalse(has(v,"Automatic update checks"));assertFalse(prefs.contains("updates_last_attempt_ms"));
  ctl.pause().stop().destroy();
 }
}
