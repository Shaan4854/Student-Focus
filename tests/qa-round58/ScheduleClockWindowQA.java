import static org.junit.Assert.*;
import android.app.*;import android.provider.Settings;import android.widget.*;import android.view.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import java.util.*;import com.shaanguard.studyfocus.Rule;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ScheduleClockWindowQA {
 final ScheduleEditorHandoffQA t=new ScheduleEditorHandoffQA(); TimeZone orig;
 @Before public void setup()throws Exception{orig=TimeZone.getDefault();t.init();}
 @After public void done(){try{t.end();}finally{TimeZone.setDefault(orig);}}
 void pref(String v){Settings.System.putString(t.ui.a.getContentResolver(),Settings.System.TIME_12_24,v);}
 String exp(int m){java.text.DateFormat f=android.text.format.DateFormat.getTimeFormat(t.ui.a);Calendar c=Calendar.getInstance();c.clear();c.set(2028,0,15,m/60,m%60);return f.format(c.getTime());}
 String win(int m,int n){return exp(m)+"–"+exp(n)+(n<m?" (+1 day)":"");}
 void row(int m,int n){String field="Block\nWed · "+win(m,n);assertNotNull("missing rule row "+field,t.prefix(t.root(),field));}
 void fields(AlertDialog d,int m,int n){assertNotNull("from "+exp(m),t.prefix(t.dv(d),"From  "+exp(m)));assertNotNull("until "+exp(n),t.prefix(t.dv(d),"Until  "+exp(n)));}
 void confirmPreview(AlertDialog d,int m,int n){TextView x=t.prefix(t.dv(d),"Test Notebook · Block");assertNotNull(x);assertTrue(x.getText().toString(),x.getText().toString().contains(win(m,n)));}
 @Test public void overnightRowPref24InIndia()throws Exception{pref("24");TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));t.create(1438,4,2,false);row(1438,4);}
 @Test public void pickerMidnightPreviewAndSavePreserveWallMinutes()throws Exception{pref("24");TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));AlertDialog d=t.draft();t.window(d,1153,0,2);fields(d,1153,0);confirmPreview(d,1153,0);t.save(d);Rule r=t.f.store.rules().get(0);assertEquals(1153,r.getStartMinute());assertEquals(0,r.getEndMinute());row(1153,0);}
 @Test public void noon12HourPreferenceAndDayMaskSurviveReopen()throws Exception{pref("12");Rule r=t.create(723,1100,2,false);row(723,1100);AlertDialog d=t.editRow("Block\nWed");fields(d,723,1100);t.hit(d.getButton(-2));assertEquals(r,t.f.store.rules().get(0));}
 @Test public void changedDevicePreferenceReadsSameSavedRule()throws Exception{pref("12");Rule r=t.create(1213,4,2,false);pref("24");AlertDialog d=t.editRow("Block\nWed");fields(d,1213,4);t.hit(d.getButton(-2));assertEquals(r,t.f.store.rules().get(0));}
 @Test public void allDayKeepsNoClockBounds()throws Exception{pref("24");AlertDialog d=t.draft();t.save(d);Rule r=t.f.store.rules().get(0);assertEquals(0,r.getStartMinute());assertEquals(0,r.getEndMinute());TextView row=t.prefix(t.root(),"Block\n");assertTrue(row.getText().toString(),row.getText().toString().contains("all day"));}
 @Test public void withdrawnQueuedTimeConfirmationDoesNotChangeDraftLaterSaved()throws Exception{
  Rule r=t.create(1153,0,2,false);AlertDialog d=t.editRow("Block\nWed");t.hit(t.prefix(t.dv(d),"From  "));TimePickerDialog tp=(TimePickerDialog)t.dialog();tp.updateTime(22,58);
  // Queue a genuine Android positive-button delivery, then withdraw the dialog before the main looper drains.
  Button ok=tp.getButton(-1);boolean[] delivered={false};new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{assertFalse("callback must run after withdrawal",tp.isShowing());delivered[0]=true;ok.performClick();});assertFalse(delivered[0]);tp.cancel();t.ui.settle();assertTrue(delivered[0]);assertFalse(tp.isShowing());assertTrue(d.isShowing());t.save(d);
  assertEquals("withdrawn time must not be committed",r,t.f.store.rules().get(0));
 }
 @Test public void genuineSameTimeValidationDoesNotReplaceExistingRule()throws Exception{pref("24");Rule r=t.create(1438,4,2,false);AlertDialog d=t.editRow("Block\nWed");t.clockField(d,"Until  ",1438);t.hit(d.getButton(-1));assertTrue(d.isShowing());assertNotNull(t.prefix(t.dv(d),"Use different start and end times"));t.hit(d.getButton(-2));assertEquals(r,t.f.store.rules().get(0));}
}
