import android.app.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;

/** Actual editor/views + disposable SQLite in a JVM Android shadow. Not a physical multitouch claim. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h800dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NestedRuleDialogQA extends RuleRecoveryEdgesQA {
    int passes,baselineViolations;
    boolean guarded=Boolean.getBoolean("qa.modal.fixed");
    void expect(boolean condition,String msg){assertTrue(msg,condition);passes++;System.out.println("NESTED PASS "+msg);}
    void measure(AlertDialog d) {
        View r=d.getWindow().getDecorView();
        r.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(770,View.MeasureSpec.EXACTLY));r.layout(0,0,360,770);
        shadowOf(Looper.getMainLooper()).idle();
    }
    AlertDialog openExisting(MainActivity a,Rule rule){
        tab(a,"Plan");tab(a,"Rules");click(a,rule.getLabel());AlertDialog d=dialog();measure(d);return d;
    }
    // Bring the selected child opener into the editor's normal scroll viewport; no overlay interactions.
    void visible(View v){
        v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),v.getHeight()),true);
        shadowOf(Looper.getMainLooper()).idle();Rect clipped=new Rect();
        assertTrue("fixture requires visible enabled target: "+v+" size "+v.getWidth()+"x"+v.getHeight()+" bounds "+clipped,v.isShown()&&v.isEnabled()&&v.getGlobalVisibleRect(clipped)&&clipped.width()>0&&clipped.height()>0);
    }
    // Dispatch both taps to eligible controls while the editor is still the top dialog.
    // Paused looper drains Android's own posted View.PerformClick callbacks in tap order.
    void tap(AlertDialog d,View v){
        int[] origin=new int[2],at=new int[2];d.getWindow().getDecorView().getLocationInWindow(origin);v.getLocationInWindow(at);
        Rect b=new Rect();assertTrue("visible target rectangle",v.getLocalVisibleRect(b));
        long t=SystemClock.uptimeMillis();float x=at[0]+b.exactCenterX()-origin[0],y=at[1]+b.exactCenterY()-origin[1];
        System.out.println("NESTED INPUT "+visibleText(v)+" local="+b.toShortString()+" origin="+origin[0]+","+origin[1]+" x/y="+x+","+y);
        MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0),up=MotionEvent.obtain(t,t,MotionEvent.ACTION_UP,x,y,0);
        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try{assertTrue(d.dispatchTouchEvent(down));assertTrue(d.dispatchTouchEvent(up));}finally{down.recycle();up.recycle();}
    }
    @Test public void queuedEditorTaps()throws Exception{
        RuntimeEnvironment.setFontScale(1); ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,800);
        for(String kind:new String[]{"days","time","preset","delete","usage"}){
            long id=fs().saveRule(new Rule(0,"fixture.modal."+kind,"Modal fixture "+kind,kind.equals("usage")?"LIMIT":"BLOCK",30,10,600,900,127,true,false,""));
            Rule saved=byId(id);
            AlertDialog d=openExisting(a,saved);
            ((CheckBox)need(dlgText(d,"Rule enabled"),"rule enabled")).setChecked(false); // unsaved draft; don't change real row yet
            View opener=kind.equals("days")?dlgText(d,"Days ·"):kind.equals("time")?dlgText(d,"From  "):kind.equals("preset")?dlgText(d,"Use an editable schedule preset"):kind.equals("usage")?dlgText(d,"Optional · Usage Access"):d.getButton(AlertDialog.BUTTON_NEUTRAL);
            opener=need(opener,kind);visible(opener);
            Button save=d.getButton(AlertDialog.BUTTON_POSITIVE);visible(save);
            long rev0=rev();expect(d.isShowing()&&dialog()==d&&byId(id).getEnabled(),kind+": editor is top; draft still uncommitted");
            tap(d,opener);
            expect(dialog()==d,kind+": child-opening View click is queued, not delivered");
            tap(d,save);
            expect(dialog()==d&&rev()==rev0,kind+": second Save tap queued before the child exists");
            shadowOf(Looper.getMainLooper()).idle();
            AlertDialog child=dialog();expect(child!=d&&child.isShowing(),kind+": first queued click opened actual nested picker or confirmation");
            boolean intact=(rev()==rev0&&byId(id).equals(saved)&&d.isShowing());
            if(!intact)baselineViolations++;
            expect(intact==guarded,kind+": exact "+(guarded?"protected":"baseline")+" transition observed; revisionDelta="+(rev()-rev0)+", editorShowing="+d.isShowing());
            child.cancel();shadowOf(Looper.getMainLooper()).idle();
            if(guarded){
                expect(d.isShowing()&&byId(id).equals(saved),kind+": cancellation retains saved state and editor");
                tap(d,save);shadowOf(Looper.getMainLooper()).idle();
                expect(!d.isShowing()&&!byId(id).getEnabled()&&rev()==rev0+1,kind+": fresh Save now writes draft exactly once");
            }
            if(d.isShowing())d.dismiss();
            shadowOf(Looper.getMainLooper()).idle();
        }
        expect(baselineViolations==(guarded?0:5),"all five bounded comparators agree");
        System.out.println("NESTED SUMMARY sdk="+Build.VERSION.SDK_INT+" fixed="+guarded+" passed="+passes+" baselineViolations="+baselineViolations);
        stop(ctl);
    }
    @Test public void childDraftFlow() throws Exception {
        RuntimeEnvironment.setFontScale(1);ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,800);
        long id=fs().saveRule(new Rule(0,"fixture.modal.fresh","Modal fresh operations","BLOCK",30,10,600,900,127,true,false,""));Rule orig=byId(id);
        AlertDialog d=openExisting(a,orig);
        // Ordinary input: every tap is separated by a complete looper turn.
        View op=need(dlgText(d,"From  "),"start");visible(op);tap(d,op);shadowOf(Looper.getMainLooper()).idle();
        AlertDialog child=dialog();expect(child instanceof TimePickerDialog&&child.isShowing(),"fresh time action opens platform picker");
        ((TimePickerDialog)child).updateTime(11,17);
        child.getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
        expect(d.isShowing()&&!child.isShowing()&&byId(id).equals(orig),"time confirmation updates draft only");
        save(d);expect(byId(id).getStartMinute()==677,"fresh Save commits specific selected time");
        Rule beforeDays=byId(id);d=openExisting(a,beforeDays);
        op=need(dlgText(d,"Days ·"),"days");visible(op);tap(d,op);shadowOf(Looper.getMainLooper()).idle();
        child=dialog();ListView list=child.getListView();assertNotNull(list);
        list.performItemClick(list.getChildAt(0),0,list.getAdapter().getItemId(0));child.getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
        expect(d.isShowing()&&!child.isShowing()&&byId(id).equals(beforeDays),"day selection stays local until save");save(d);
        expect(byId(id).getDaysMask()==126,"confirmed fresh days are stored correctly");
        Rule beforePreset=byId(id);d=openExisting(a,beforePreset);
        op=need(dlgText(d,"Use an editable schedule preset"),"preset");visible(op);tap(d,op);shadowOf(Looper.getMainLooper()).idle();
        child=dialog();list=child.getListView();assertNotNull(list);int ix=0;
        BoundaryPresets.Draft wanted=BoundaryPresets.INSTANCE.getTemplates().get(ix).getDraft();
        list.performItemClick(list.getChildAt(ix),ix,list.getAdapter().getItemId(ix));shadowOf(Looper.getMainLooper()).idle();
        expect(d.isShowing()&&!child.isShowing()&&byId(id).equals(beforePreset),"fresh preset selection updates draft only");save(d);
        Rule stored=byId(id);expect(stored.getDaysMask()==wanted.getDays()&&stored.getDuringFocus()==wanted.getFocusOnly()&&stored.getStartMinute()==(wanted.getWindow()?wanted.getStart():0)&&stored.getEndMinute()==(wanted.getWindow()?wanted.getEnd():0),"chosen preset stored on fresh Save");
        d=openExisting(a,stored);Button deletion=d.getButton(AlertDialog.BUTTON_NEUTRAL);visible(deletion);tap(d,deletion);shadowOf(Looper.getMainLooper()).idle();child=dialog();
        child.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();shadowOf(Looper.getMainLooper()).idle();expect(d.isShowing()&&byId(id).equals(stored),"Keep retains exact row, leaves editor usable");
        deletion.performClick();shadowOf(Looper.getMainLooper()).idle();child=dialog();
        child.getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
        expect(!d.isShowing()&&fs().rules().stream().noneMatch(r->r.getId()==id),"fresh explicit Delete removes row");
        System.out.println("NESTED FRESH sdk="+Build.VERSION.SDK_INT+" passed="+passes);
        stop(ctl);
    }

}
