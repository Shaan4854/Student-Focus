import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import com.shaanguard.studyfocus.Rule;
import java.util.*;
import java.util.concurrent.*;
import java.lang.reflect.Field;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScheduleEditorHandoffQA {
 final ScheduleJourneyQA time=new ScheduleJourneyQA();
 final OpeningDelayJourney ui=new OpeningDelayJourney();
 final WindowReturnQA f=ui.f;
 final String pkg=WindowReturnQA.APP;
 static final String W="2026-12-30T", T="2026-12-31T", F="2027-01-01T", PAUSE=WindowReturnQA.PAUSE;
 @Before public void init() throws Exception {
  time.f=f;time.setUp();f.store.clearRules();ui.settle();
  PackageManager pm=f.svc.getPackageManager();
  ResolveInfo ri=new ResolveInfo();ri.activityInfo=new ActivityInfo();ri.activityInfo.packageName=pkg;
  ri.activityInfo.name=pkg+".Fixture";ri.activityInfo.applicationInfo=pm.getApplicationInfo(pkg,0);ri.nonLocalizedLabel="Test Notebook";
  shadowOf(pm).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),ri);
  ui.ac=Robolectric.buildActivity(MainActivity.class,new Intent(f.svc,MainActivity.class).putExtra("tab","rules")).setup().visible().windowFocusChanged(true);ui.a=ui.ac.get();ui.settle();
  assertEquals(System.getProperty("timer.qa.locale").substring(0,2),ui.a.getResources().getConfiguration().getLocales().get(0).getLanguage());
 }
 @After public void end(){try {if(ui.ac!=null)ui.ac.pause().stop().destroy();} finally{time.tearDown();}}
 View root(){return ui.a.getWindow().getDecorView();}
 View dv(AlertDialog d){return d.getWindow().getDecorView();}
 AlertDialog dialog(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);assertTrue(d.isShowing());return d;}
 TextView prefix(View v,String p) {
  if(v instanceof TextView && ((TextView)v).getText().toString().startsWith(p))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int j=0;j<g.getChildCount();j++){TextView x=prefix(g.getChildAt(j),p);if(x!=null)return x;}}
  return null;
 }
 void hit(View v) throws Exception{assertNotNull(v);assertTrue(v.isEnabled());
  if(v instanceof CompoundButton){CompoundButton c=(CompoundButton)v;boolean old=c.isChecked();c.performClick();ui.settle();assertNotEquals("Android checkable state",old,c.isChecked());}
  else ui.press(v);}
 void choose(ListView l,int i) throws Exception{
  assertNotNull(l);assertTrue(l.performItemClick(l.getAdapter().getView(i,null,l),i,l.getItemIdAtPosition(i)));ui.settle();
 }
 AlertDialog draft() throws Exception {
  hit(f.find(root(),"Add an app rule"));AlertDialog picker=dialog();
  Field w=MainActivity.class.getDeclaredField("workers");w.setAccessible(true);
  ((ExecutorService)w.get(ui.a)).submit(()->{}).get(10,TimeUnit.SECONDS);ui.settle();
  ui.first(dv(picker),EditText.class,"Search selectable apps").setText(pkg);ui.settle();
  ListView l=ui.first(dv(picker),ListView.class,null);assertEquals(1,l.getCount());choose(l,0);
  AlertDialog editor=dialog();assertNotSame(picker,editor);return editor;
 }
 void clockField(AlertDialog d,String p,int min) throws Exception{
  hit(prefix(dv(d),p));TimePickerDialog tp=(TimePickerDialog)dialog();tp.updateTime(min/60,min%60);
  hit(tp.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(tp.isShowing());assertTrue(d.isShowing());
 }
 void days(AlertDialog d,int day) throws Exception{
  hit(prefix(dv(d),"Days ·"));AlertDialog child=dialog();ListView l=child.getListView();
  for(int i=0;i<7;i++) if(l.isItemChecked(i)!=(i==day))choose(l,i);
  hit(child.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(child.isShowing());assertTrue(d.isShowing());
 }
 void window(AlertDialog d,int start,int end,int day) throws Exception{
  CheckBox cb=(CheckBox)f.find(dv(d),"Set a daily time window");if(!cb.isChecked())hit(cb);
  clockField(d,"From  ",start);clockField(d,"Until  ",end);days(d,day);
 }
 void save(AlertDialog d)throws Exception{hit(d.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse("editor must accept the save",d.isShowing());}
 Rule create(int start,int end,int day,boolean limit) throws Exception{
  List<Rule> before=f.store.rules();AlertDialog d=draft();
  if(limit){Spinner s=ui.first(dv(d),Spinner.class,"Rule behavior");s.setSelection(1);ui.settle();}
  window(d,start,end,day);assertEquals("editor not committed prematurely",before,f.store.rules());save(d);
  List<Rule> stored=f.store.rules();assertEquals(before.size()+1,stored.size());Rule r=stored.get(stored.size()-1);
  for(Rule old:before)assertTrue(stored.contains(old));assertEquals(pkg,r.getPackageName());assertEquals(1<<day,r.getDaysMask());
  assertEquals(start,r.getStartMinute());assertEquals(end,r.getEndMinute());assertTrue(r.getEnabled());assertEquals(limit?"LIMIT":"BLOCK",r.getMode());return r;
 }
 void enter(String pkg)throws Exception {ui.enter(pkg);}
 void jump(String utc)throws Exception{time.wall(utc);time.broadcast(Intent.ACTION_TIME_CHANGED);ui.settle();}
 void tick(String utc,int seconds)throws Exception {time.wall(utc);f.advance(seconds*1000L);ui.settle();}
 void pair()throws Exception {create(1438,4,2,false);create(2,8,3,false);}
 AlertDialog editRow(String prefix)throws Exception{hit(prefix(root(),prefix));return dialog();}
 @Test public void editedSchedulesCoverUnionAcrossMidnightAndNotTheNextNight()throws Exception{
  pair();jump(W+"23:57:59");enter(pkg);f.absent();
  tick(W+"23:58:00",1);f.shown(PAUSE);
  tick(T+"00:00:00",120);f.shown(PAUSE);
  tick(T+"00:02:00",120);f.shown(PAUSE);
  tick(T+"00:04:00",120);f.shown(PAUSE);
  tick(T+"00:07:59",239);View last=f.shown(PAUSE);
  tick(T+"00:08:00",1);f.detached(last);
  jump(T+"23:59:00");enter(pkg);f.absent();jump(F+"00:03:00");f.absent();
 }
 @Test public void disablingOnlyFirstSchedulePreservesLaterSibling()throws Exception{
  pair();jump(T+"00:03:00");enter(pkg);f.shown(PAUSE);
  enter(ui.a.getPackageName());f.absent();List<Rule> old=f.store.rules();
  AlertDialog d=editRow("Block\nWed · ");hit(f.find(dv(d),"Rule enabled"));save(d);
  List<Rule> now=f.store.rules();assertEquals(2,now.size());assertEquals(old.get(0).getId(),now.get(0).getId());assertFalse(now.get(0).getEnabled());assertEquals(old.get(1),now.get(1));
  enter(pkg);f.shown(PAUSE);jump(T+"00:01:00");f.absent();jump(T+"00:02:00");f.shown(PAUSE);
 }
 @Test public void userPauseOutlastsFirstScheduleButSecondCanResume()throws Exception{
  pair();jump(W+"23:59:00");enter(pkg);f.shown(PAUSE);f.tap(PAUSE);
  tick(T+"00:02:00",180);enter(pkg);f.absent();
  tick(T+"00:04:00",120);enter(pkg);f.shown(PAUSE);f.tap(PAUSE);
  tick(T+"00:09:00",300);enter(pkg);f.absent();
 }
 @Test public void noUsageAccessDoesNotCancelScheduledBlockOrInventQuotaAfterIt()throws Exception{
  create(1438,4,2,false);create(2,8,3,true);
  shadowOf(f.svc.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),f.svc.getPackageName(),AppOpsManager.MODE_IGNORED);ui.settle();
  jump(T+"00:03:00");enter(pkg);f.shown(PAUSE);
  tick(T+"00:04:00",60);enter(pkg);f.absent();
 }
 @Test public void invalidSecondDraftAndCancelledWeekdayPickerNeverChangeFirstRule()throws Exception{
  Rule first=create(1438,4,2,false);AlertDialog d=draft();window(d,2,2,3);
  hit(d.getButton(AlertDialog.BUTTON_POSITIVE));assertTrue(d.isShowing());assertNotNull(prefix(dv(d),"Use different start and end times"));assertEquals(Arrays.asList(first),f.store.rules());
  hit(prefix(dv(d),"Days ·"));AlertDialog child=dialog();choose(child.getListView(),4);hit(child.getButton(AlertDialog.BUTTON_NEGATIVE));
  assertNotNull(prefix(dv(d),"Days · Thu"));hit(d.getButton(AlertDialog.BUTTON_NEGATIVE));assertFalse(d.isShowing());assertEquals(Arrays.asList(first),f.store.rules());
  jump(T+"00:03:00");enter(pkg);f.shown(PAUSE);tick(T+"00:04:00",60);f.absent();
 }

 @Test public void dueDailyQuotaTakesOverWhenUiScheduledWholeBlockEnds()throws Exception{
  // Thursday 10:00–10:04 BLOCK and 10:02–10:08 LIMIT; 35 fictional usage minutes
  // have accrued earlier that morning. No midnight carry-over or real app history.
  Rule block=create(600,604,3,false);Rule budget=create(602,608,3,true);
  assertEquals(30,budget.getMinutes());
  shadowOf(f.svc.getSystemService(UserManager.class)).setUserUnlocked(true);
  shadowOf(f.svc.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),f.svc.getPackageName(),AppOpsManager.MODE_ALLOWED);
  long at=java.time.Instant.parse(T+"10:03:00Z").toEpochMilli();
  android.app.usage.UsageStatsManager us=f.svc.getSystemService(android.app.usage.UsageStatsManager.class);
  shadowOf(us).addEvent(org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage(pkg).setClass("Page").setTimeStamp(at-35*60000L).setEventType(1).build());
  jump(T+"10:03:00");enter(pkg);View whole=f.shown(block.getLabel()+" is on your focus list. You are always in control.");
  tick(T+"10:04:00",60);View quota=f.shown("Your daily limit is up.");assertNotSame(whole,quota);assertFalse(whole.isAttachedToWindow());
  tick(T+"10:08:00",240);f.detached(quota);
 }
}
