import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.view.accessibility.AccessibilityEvent;
import com.shaanguard.studyfocus.Rule;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.time.Instant;
import static org.junit.Assert.*;

/** Does a saved browser rule engage/release at the time boundary while the page stays open?
 * Actual rule editor, opt-in, native SQLite, production schedule and service. Browser nodes,
 * service binding, clock transitions, package manager and WindowManager supplied by the test. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={WebRulesJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TimedWebQA {
 final WebRulesJourneyQA u=new WebRulesJourneyQA();
 static final WebRulesJourneyQA.App CH=WebRulesJourneyQA.App.CH,ED=WebRulesJourneyQA.App.EDGE,FF=WebRulesJourneyQA.App.FF;
 static final WebRulesJourneyQA.Page BAR=WebRulesJourneyQA.Page.BAR, EDIT=WebRulesJourneyQA.Page.EDIT, DUP=WebRulesJourneyQA.Page.DUPLICATE;
 static final String DENY="WEB_DENY",ALLOW="WEB_ALLOW",PLAY="https://arcade.study.example/play",OTHER="https://notes.example/study",DATE="2026-12-30T";
 MappedByteBuffer clock;
 void wall(String time){long s=Instant.parse(DATE+time+"Z").getEpochSecond();clock.putLong(0,s);assertEquals(s,Instant.now().getEpochSecond());}
 @Before public void start() throws Exception {
   try(RandomAccessFile f=new RandomAccessFile(System.getenv("QA_WALL_SECONDS"),"rw")){
     clock=f.getChannel().map(FileChannel.MapMode.READ_WRITE,0,8);
   } clock.order(ByteOrder.nativeOrder());wall("09:59:58");u.setup();
 }
 @After public void end(){u.end();}
 View textPrefix(View v,String p){if(v instanceof TextView && ((TextView)v).getText().toString().startsWith(p))return v;
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View m=textPrefix(g.getChildAt(i),p);if(m!=null)return m;}}return null;}
 void chooseClock(AlertDialog ed,String label,int minute)throws Exception {
   u.press(textPrefix(ed.getWindow().getDecorView(),label));TimePickerDialog time=(TimePickerDialog)ShadowAlertDialog.getLatestAlertDialog();assertTrue(time.isShowing());
   time.updateTime(minute/60,minute%60);u.press(time.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(time.isShowing());assertTrue(ed.isShowing());
 }
 void scheduled(WebRulesJourneyQA.App app,String mode,String target,int start,int end)throws Exception {
   AlertDialog ed=u.draft(app,mode,target);
   CheckBox custom=(CheckBox)u.f.text(ed.getWindow().getDecorView(),"Set a daily time window");assertNotNull(custom);if(!custom.isChecked())custom.performClick();u.settle();assertTrue(custom.isChecked());
   chooseClock(ed,"From  ",start);chooseClock(ed,"Until  ",end);
   long id=u.commit(app,mode,target,ed);Rule r=u.f.store.rules().stream().filter(v->v.getId()==id).findFirst().get();
   assertEquals(start,r.getStartMinute());assertEquals(end,r.getEndMinute());assertEquals(127,r.getDaysMask());
 }
 void tick(String time,long ms)throws Exception{wall(time);u.f.advance(ms);u.settle();}
 boolean listens(){int bits=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED|AccessibilityEvent.TYPE_VIEW_SELECTED;return (WebRulesJourneyQA.info.eventTypes&bits)==bits;}
 void noListener(){assertEquals(0,WebRulesJourneyQA.info.eventTypes&(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED|AccessibilityEvent.TYPE_VIEW_SELECTED));}
 @Test public void visibleDeniedSiteEngagesAndReleasesAtBothBoundariesWithoutPageEvent()throws Exception{
   scheduled(CH,DENY,"study.example",600,601);u.enter(CH,BAR,PLAY);u.f.absent();noListener();
   tick("09:59:59",1000);u.f.absent();tick("10:00:00",1000);View v=u.visible(CH);assertTrue(listens());
   tick("10:01:00",60000);u.released(v);noListener();u.f.checkCount(1);
 }
 @Test public void timedExplicitDenyOverridesAllowedParentOnlyDuringItsOwnMinute()throws Exception{
   u.save(CH,ALLOW,"study.example");scheduled(CH,DENY,"arcade.study.example",600,601);u.enter(CH,BAR,PLAY);u.f.absent();assertTrue(listens());
   tick("10:00:00",2000);View v=u.visible(CH);tick("10:01:00",60000);u.released(v);assertTrue(listens());
   u.change(CH,BAR,OTHER);u.visible(CH);u.f.checkCount(2);
 }
 @Test public void secondTimedStudyListReleasesUnlistedSiteThenRestoresOriginalList()throws Exception{
   u.save(CH,ALLOW,"study.example");scheduled(CH,ALLOW,"notes.example",600,601);u.enter(CH,BAR,OTHER);View first=u.visible(CH);
   tick("10:00:00",2000);u.released(first);tick("10:01:00",60000);View second=u.visible(CH);assertNotSame(first,second);
   u.change(CH,BAR,PLAY);u.released(second);u.f.checkCount(2);
 }
 @Test public void scheduledEdgeRuleUsesCurrentFocusedBrowserNotEarlierChromePage()throws Exception{
   scheduled(CH,DENY,"study.example",600,601);scheduled(ED,ALLOW,"notes.example",600,602);
   u.enter(CH,BAR,PLAY);u.f.absent();u.enter(ED,BAR,OTHER);u.f.absent();
   tick("10:00:00",2000);u.f.absent();u.change(ED,BAR,PLAY);View active=u.visible(ED);
   tick("10:01:00",60000);assertSame(active,u.visible(ED));u.enter(CH,BAR,PLAY);u.released(active);noListener();u.f.checkCount(1);
 }
 @Test public void editingOrDuplicateAtBoundaryDoesNotInterruptUntilKnownReadOnlyField()throws Exception{
   scheduled(CH,DENY,"study.example",600,601);u.enter(CH,EDIT,PLAY);
   tick("10:00:00",2000);u.f.absent();assertTrue(listens());u.change(CH,DUP,PLAY);u.f.absent();u.f.checkCount(0);
   u.change(CH,BAR,PLAY);View active=u.visible(CH);tick("10:01:00",60000);u.released(active);u.f.checkCount(1);
 }
 @Test public void pauseAcrossBoundaryIsHonoredAndIndependentOtherBrowserStaysFree()throws Exception{
   scheduled(CH,DENY,"study.example",600,602);u.enter(CH,BAR,PLAY);tick("10:00:00",2000);u.visible(CH);
   u.f.tap(SelectiveJourneyQA.PAUSE);u.f.absent();u.enter(FF,BAR,PLAY);u.f.absent();
   tick("10:02:00",120000);u.enter(CH,BAR,PLAY);u.f.absent();
   tick("10:05:00",180000);u.enter(CH,BAR,PLAY);u.f.absent();u.f.checkCount(1);
 }
}
