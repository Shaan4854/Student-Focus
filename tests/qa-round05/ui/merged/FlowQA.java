import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import java.util.*;
import java.time.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FlowQA extends CalmQA {
 @Override public void matrix(){} // parent suite runs independently.
 View clickable(View v){while(v!=null&&!v.isClickable())v=v.getParent() instanceof View ?(View)v.getParent():null;return need(v,"clickable owning row");}
 void clickText(MainActivity a,String lbl){View v=text(a,lbl);if(v==null)System.out.println("MISSING "+lbl+" / "+labels(a));assertTrue(clickable(need(v,lbl)).performClick());layout(a,360,600);}
 void tab(MainActivity a,String name){need(desc(a,name),"tab "+name).performClick();layout(a,360,600);}
 String labels(MainActivity a){StringBuilder b=new StringBuilder();for(View v:all(a)) if(!visibleText(v).isEmpty())b.append(visibleText(v)).append("|");return b.toString();}
 void mark(String label){System.out.println("QA-FLOW PASS "+label);}
 void check(boolean x,String label){assertTrue(label,x);mark(label);}
 FocusSnapshot snap(MainActivity a){return SessionStore.INSTANCE.snapshot(a);}
 @Test public void flows()throws Exception{
 prefs().edit().putString("theme_style","paper").putBoolean("dark",false).putString("draft_mode","Countdown").putString("draft_subject","Core Maths").putInt("draft_work",35).putString("last_started_id","qa-previous").putString("last_started_mode","Pomodoro").putString("last_started_subject","Economics").putInt("last_started_work",20).putInt("last_started_rest",4).putInt("last_started_rounds",2).commit();
 SessionStore.INSTANCE.addPlan(app(),"Physics",LocalDate.now().plusDays(2),40);
 ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctrl.get();layout(a,360,600);
 check(text(a,"35 min")!=null && text(a,"Subject · Core Maths")!=null,"restored current draft visible");
 check(prefix(a,"Repeat last")==null && text(a,"Suggested study block")==null && text(a,"History")==null,"secondary features absent on Today");
 clickText(a,"Edit timer");
 View last=need(prefix(a,"Repeat last · Economics"),"different last setup");
 check(visibleText(last).contains("20 min work / 4 min rest × 2"),"Repeat last exposes different saved plan");
 check(last.performClick(),"Repeat last action");
 layout(a,360,600);FocusSnapshot initial=snap(a);
 check(initial!=null&&initial.getMode().equals("Pomodoro")&&initial.getSubject().equals("Economics")&&initial.getRounds()==2&&initial.getPhase().getLength()==1200000,"exact alternate plan starts");
 clickText(a,"Pause session");
 check(snap(a).getPaused(),"pause commits");
 tab(a,"Today");
 need(text(a,"Resume session"),"single resume");check(text(a,"Start session")==null&&text(a,"Open session")==null,"paused Today has no competing start");capture(a,"after-paused",360,600);
 ctrl=ctrl.recreate();a=ctrl.get();layout(a,360,600);need(text(a,"Resume session"),"restored paused UI");
 clickText(a,"Resume session");
 check(!snap(a).getPaused()&&snap(a).getId().equals(initial.getId()),"resume after Activity recreation preserves same ID");
 tab(a,"Today");check(text(a,"Open session")!=null&&text(a,"Resume session")==null&&text(a,"Start session")==null,"running Today offers Open only");
 clickText(a,"Open session");check(snap(a).getId().equals(initial.getId()),"Open does not start another session");clickText(a,"End & save");
 AlertDialog confirm=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(confirm);confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick();layout(a,360,600);
 AlertDialog receipt=ShadowAlertDialog.getLatestAlertDialog();receipt.getButton(AlertDialog.BUTTON_POSITIVE).performClick();layout(a,360,600);
 check(snap(a)==null&&SessionStore.INSTANCE.entries(a,12,0).size()==1,"saved exactly one history row");
 tab(a,"Plan");check(text(a,"Physics")!=null,"Plan owns seeded exam and block");
 clickText(a,"Suggested study block");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();d.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();layout(a,360,600);
 check(!prefs().getBoolean("study_suggestions",true)&&text(a,"Suggested study block")==null,"Hide preference persists; Plan suggestion disappears");
 need(desc(a,"Open settings"),"Settings").performClick();layout(a,360,600);
 Switch toggle=(Switch)need(desc(a,"Study suggestions"),"suggestion toggle");
 check(!toggle.isChecked(),"Settings reflects Hide");
 toggle.performClick();layout(a,360,600);check(prefs().getBoolean("study_suggestions",false),"Settings can re-enable");
 tab(a,"Plan");clickText(a,"Suggested study block");d=ShadowAlertDialog.getLatestAlertDialog();d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();layout(a,360,600);
 check(text(a,"Subject · Physics")!=null&&text(a,"40 min")!=null&&snap(a)==null,"Use suggestion edits draft only and returns Today");
 check(text(a,"Start session").isEnabled(),"voluntary ungranted protection never prevents starting");
 View status=need(prefix(a,"Protection · "),"protection state");String statusText=visibleText(status);check(!statusText.contains("Active enforcement")&&!statusText.contains("Blocking now"),"no unsupported claim when ungranted: "+statusText);status.performClick();layout(a,360,600);
 d=ShadowAlertDialog.getLatestAlertDialog();List<View> diag=new ArrayList<>();collect(d.getWindow().getDecorView(),diag);check(diag.stream().anyMatch(v->visibleText(v).equals("Start local test")),"diagnostic probe still reachable");
 d.dismiss();layout(a,360,600);
 clickText(a,"Start session");check(snap(a)!=null&&snap(a).getSubject().equals("Physics")&&snap(a).getPhase().getLength()==2400000,"one-tap starts precise 40 minute promoted draft");
 tab(a,"Insights");check(text(a,"History")!=null&&text(a,"Badges")!=null&&text(a,"Study by subject")!=null,"Insights retains totals/history/badges");clickText(a,"History");
 d=ShadowAlertDialog.getLatestAlertDialog();List<View> journal=new ArrayList<>();collect(d.getWindow().getDecorView(),journal);check(journal.stream().anyMatch(v->visibleText(v).contains("Economics")),"archive visible in actual History dialog");
 d.dismiss();stop(ctrl);
 }
}
