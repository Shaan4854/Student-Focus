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

/** Host integration: an opt-in user creates a clips rule via the real picker/editor then
 * edits its daily window. Foreground retail packages, tree contents, clock and window
 * binding are synthetic fixtures; no retail apps or physical touch inputs are used. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi",shadows={SocialJourneyQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TimedSocialQA {
 final SocialJourneyQA u=new SocialJourneyQA();
 static final SocialJourneyQA.App IG=SocialJourneyQA.App.IG,FB=SocialJourneyQA.App.FB,SC=SocialJourneyQA.App.SC;
 static final SocialJourneyQA.Page PLAYER=SocialJourneyQA.Page.PLAYER,FEED=SocialJourneyQA.Page.FEED,UNKNOWN=SocialJourneyQA.Page.UNKNOWN,CHAT=SocialJourneyQA.Page.CHAT_OVER_PLAYER,FOREIGN=SocialJourneyQA.Page.FOREIGN_MARKER;
 static final int EVENTS=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED|AccessibilityEvent.TYPE_VIEW_SELECTED;
 static final String DATE="2026-12-30T";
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
 void scheduled(SocialJourneyQA.App app,int start,int end)throws Exception {
   u.save(app);
   Rule saved=u.f.store.rules().stream().filter(r->r.getPackageName().equals(app.pkg)).findFirst().get();
   u.press(u.f.text(u.a.getWindow().getDecorView(),app.label));AlertDialog ed=ShadowAlertDialog.getLatestAlertDialog();assertTrue(ed.isShowing());
   CheckBox custom=(CheckBox)u.f.text(ed.getWindow().getDecorView(),"Set a daily time window");assertNotNull(custom);assertFalse(custom.isChecked());
   custom.performClick();u.settle();assertTrue(custom.isChecked());
   chooseClock(ed,"From  ",start);chooseClock(ed,"Until  ",end);
   u.press(ed.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse(ed.isShowing());
   Rule r=u.f.store.rules().stream().filter(x->x.getId()==saved.getId()).findFirst().get();
   assertEquals(app.pkg,r.getPackageName());assertTrue(r.getEnabled());assertEquals("CLIPS",r.getMode());assertEquals(start,r.getStartMinute());assertEquals(end,r.getEndMinute());assertEquals(127,r.getDaysMask());
 }
 void tick(String t,long ms)throws Exception{wall(t);u.f.advance(ms);u.settle();}
 void listeners(boolean expected){assertEquals(expected?EVENTS:0,SocialJourneyQA.info.eventTypes&EVENTS);}
 void boundaries(SocialJourneyQA.App app)throws Exception{
   scheduled(app,600,601);u.enter(app,PLAYER);u.f.absent();listeners(false);u.f.checkCount(0);
   tick("09:59:59",1000);u.f.absent();
   tick("10:00:00",1000);View panel=u.visible(app);listeners(true);u.f.checkCount(1);
   tick("10:00:59",59000);assertSame(panel,u.visible(app));u.f.checkCount(1);
   tick("10:01:00",1000);u.released(panel);listeners(false);u.f.checkCount(1);
 }
 @Test public void instagramReelEngagesAndExpiresWithoutNavigation()throws Exception{boundaries(IG);}
 @Test public void facebookReelEngagesAndExpiresWithoutNavigation()throws Exception{boundaries(FB);}
 @Test public void snapchatSpotlightEngagesAndExpiresWithoutNavigation()throws Exception{boundaries(SC);}
 @Test public void ordinaryFeedAndChatAtScheduledStartStayUsable()throws Exception{
   scheduled(IG,600,601);u.enter(IG,FEED);tick("10:00:00",2000);u.f.absent();listeners(true);
   u.change(IG,CHAT);u.f.absent();u.change(IG,UNKNOWN);u.f.absent();u.f.checkCount(0);
   u.change(IG,PLAYER);View panel=u.visible(IG);tick("10:01:00",60000);u.released(panel);listeners(false);u.f.checkCount(1);
 }
 @Test public void timedSnapchatRejectsForeignMarkerUntilKnownAppMarker()throws Exception{
   scheduled(SC,600,601);u.enter(SC,FOREIGN);tick("10:00:00",2000);u.f.absent();listeners(true);u.f.checkCount(0);
   u.change(SC,PLAYER);View p=u.visible(SC);u.change(SC,FEED);u.released(p);
   tick("10:01:00",60000);u.f.absent();listeners(false);u.f.checkCount(1);
 }
 @Test public void pauseIsHonoredAcrossEndAndNewRuleStart()throws Exception{
   scheduled(IG,600,601);scheduled(FB,601,603);u.enter(IG,PLAYER);tick("10:00:00",2000);
   View first=u.visible(IG);u.f.tap(SelectiveJourneyQA.PAUSE);u.released(first);
   u.enter(FB,PLAYER);tick("10:01:00",60000);u.f.absent();tick("10:03:00",120000);u.f.absent();
   tick("10:05:00",120000);u.enter(FB,PLAYER);u.f.absent();u.f.checkCount(1);
 }
 @Test public void leavingTimedAppForOverlappingIndependentRuleUsesCurrentForegroundOnly()throws Exception{
   scheduled(IG,600,601);scheduled(SC,600,602);u.enter(IG,PLAYER);u.enter(SC,PLAYER);u.f.absent();
   tick("10:00:00",2000);View live=u.visible(SC);listeners(true);
   tick("10:01:00",60000);assertSame(live,u.visible(SC));listeners(true);
   u.enter(IG,PLAYER);u.released(live);listeners(false);
   u.enter(SC,PLAYER);View back=u.visible(SC);assertNotSame(live,back);
   tick("10:02:00",60000);u.released(back);listeners(false);u.f.checkCount(2);
 }
}
