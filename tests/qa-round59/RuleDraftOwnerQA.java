import static org.junit.Assert.*;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import com.shaanguard.studyfocus.Rule;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows={WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class RuleDraftOwnerQA {
 final ScheduleEditorHandoffQA t=new ScheduleEditorHandoffQA();Rule r;AlertDialog edit;
 @Before public void init()throws Exception{t.init();r=t.create(1153,1204,2,false);edit=t.editRow("Block\nWed");}
 @After public void close(){t.end();}
 AlertDialog days()throws Exception{t.hit(t.prefix(t.dv(edit),"Days ·"));return t.dialog();}
 AlertDialog presets()throws Exception{t.hit(t.f.find(t.dv(edit),"Use an editable schedule preset"));return t.dialog();}
 void untouched(){assertEquals(r,t.f.store.rules().get(0));}
 void replayChoice(AlertDialog d,int i){ListView l=d.getListView();assertTrue(l.performItemClick(l.getAdapter().getView(i,null,l),i,l.getItemIdAtPosition(i)));}
 @Test public void withdrawnDayApplyCannotExtendBlockIntoThursday()throws Exception{
  AlertDialog d=days();t.choose(d.getListView(),3);Button apply=d.getButton(-1);boolean[] called={false};
  new Handler(Looper.getMainLooper()).post(()->{assertFalse(d.isShowing());called[0]=true;apply.performClick();});d.cancel();t.ui.settle();assertTrue(called[0]);untouched();
  t.save(edit);t.jump(ScheduleEditorHandoffQA.T+"19:14:00");t.enter(t.pkg);t.f.absent();untouched();
 }
 @Test public void withdrawnPresetCannotReplaceWednesdayWithEveryDay()throws Exception{
  AlertDialog d=presets();boolean[] called={false};new Handler(Looper.getMainLooper()).post(()->{assertFalse(d.isShowing());called[0]=true;replayChoice(d,1);});d.cancel();t.ui.settle();assertTrue(called[0]);untouched();t.save(edit);untouched();
 }
 @Test public void stoppedEditorCannotPersistScheduleUntilResumed()throws Exception{
  AlertDialog d=presets();t.choose(d.getListView(),1);untouched();Button save=edit.getButton(-1);t.ui.ac.pause().stop();
  try {assertTrue(edit.isShowing());save.performClick();t.ui.settle();untouched();}finally{t.ui.ac.restart().start().resume().visible();t.ui.settle();}
  assertTrue(edit.isShowing());t.save(edit);Rule after=t.f.store.rules().get(0);assertEquals(127,after.getDaysMask());assertEquals(360,after.getStartMinute());
 }
 @Test public void retiredChildCannotReplaceNewDaySelection()throws Exception{
  AlertDialog p=presets();p.cancel();t.ui.settle();AlertDialog d=days();t.choose(d.getListView(),0);replayChoice(p,2);t.ui.settle();assertTrue(d.isShowing());t.hit(d.getButton(-1));t.save(edit);
  Rule after=t.f.store.rules().get(0);assertEquals(5,after.getDaysMask());assertEquals(1153,after.getStartMinute());assertEquals(1204,after.getEndMinute());
 }
 @Test public void normalDaysApplyWaitsForExplicitSaveAndRespectivelyEnforces()throws Exception{
  AlertDialog d=days();t.choose(d.getListView(),3);t.hit(d.getButton(-1));untouched();t.save(edit);assertEquals(12,t.f.store.rules().get(0).getDaysMask());
  t.jump(ScheduleEditorHandoffQA.T+"19:14:00");t.enter(t.pkg);t.f.shown(ScheduleEditorHandoffQA.PAUSE);
 }
 @Test public void validPresetWaitsForSaveAndCancellingParentPreservesRule()throws Exception{
  AlertDialog d=presets();t.choose(d.getListView(),2);assertNotNull(t.prefix(t.dv(edit),"Days · Every day"));untouched();t.hit(edit.getButton(-2));untouched();
 }
 @Test public void emptyWeekdaysStayInPickerUntilCorrected()throws Exception{
  AlertDialog d=days();t.choose(d.getListView(),2);t.hit(d.getButton(-1));assertTrue(d.isShowing());untouched();t.choose(d.getListView(),1);t.hit(d.getButton(-1));assertFalse(d.isShowing());t.save(edit);assertEquals(2,t.f.store.rules().get(0).getDaysMask());
 }
}
