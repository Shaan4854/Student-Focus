import com.shaanguard.studyfocus.Rule;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;
import static org.junit.Assert.*;import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class RulesRefreshQA {
 Application app;FocusStore s;MainActivity a;ActivityController<MainActivity> ctl;
 @Before public void setup(){
  app=RuntimeEnvironment.getApplication();s=FocusStore.Companion.get(app);s.clearRules();s.getPrefs().edit().remove("consented").commit();
  assertEquals(System.getProperty("timer.qa.locale","en-rUS").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
 }
 @After public void done(){ctl.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void show(){a.navigate("rules");idle();assertNotNull(view("Add an app rule"));}
 Rule r(long id,String label,String mode,boolean on){return new Rule(id,"org.student.example",label,mode,30,17,0,0,127,on,false,"");}
 View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View t=find(g.getChildAt(i),text);if(t!=null)return t;}}return null;}
 View view(String t){return find(a.getWindow().getDecorView(),t);}
 void click(View v){assertNotNull("missing requested control",v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());v.performClick();idle();}
 void tap(String t){click(view(t));}
 Spinner spinner(View v){if(v instanceof Spinner)return (Spinner)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){Spinner t=spinner(g.getChildAt(i));if(t!=null)return t;}}return null;}
 @Test public void emptyListReceivesInsertedRule(){show();assertNotNull(view("Pause before opening"));s.saveRule(r(0,"Atlas","BLOCK",true));idle();assertNotNull("new saved row on already visible page",view("Atlas"));assertNull(view("Pause before opening"));}
 @Test public void removedLastRuleReturnsToStartingPoints(){long id=s.saveRule(r(0,"Atlas","BLOCK",true));show();s.deleteRule(id);idle();assertNull("deleted row must disappear",view("Atlas"));assertNotNull(view("Pause before opening"));}
 @Test public void resumedPageReadsNewBehaviorAndTarget(){long id=s.saveRule(r(0,"Atlas","BLOCK",true));show();ctl.pause().stop();s.saveRule(r(id,"Atlas renamed","DELAY",true));idle();ctl.restart().start().resume().visible().windowFocusChanged(true);idle();assertNull(view("Atlas"));tap("Atlas renamed");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertEquals("Delay each opening",spinner(d.getWindow().getDecorView()).getSelectedItem().toString());d.dismiss();}
 @Test public void unchangedLabelOpensNewlySavedBehavior(){long id=s.saveRule(r(0,"Atlas","BLOCK",true));show();s.saveRule(r(id,"Atlas","DELAY",true));idle();tap("Atlas");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertEquals("Delay each opening",spinner(d.getWindow().getDecorView()).getSelectedItem().toString());d.dismiss();}
 @Test public void deletionClampsLastPageNotFilter(){long last=0;for(int i=1;i<=16;i++)last=s.saveRule(r(0,"Rule "+i,"BLOCK",true));show();tap("On");tap("Next");assertNotNull(view("Rule 16"));s.deleteRule(last);idle();assertNull(view("Rule 16"));assertNotNull(view("Rule 1"));assertNull(view("Next"));}
 @Test public void secondActivityToggleUpdatesFirstOnFilter(){s.saveRule(r(0,"Atlas","BLOCK",true));show();tap("On");ActivityController<MainActivity> other=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);
  try{MainActivity b=other.get();b.navigate("rules");idle();click(find(b.getWindow().getDecorView(),"Atlas"));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();CheckBox enabled=(CheckBox)find(d.getWindow().getDecorView(),"Rule enabled");assertTrue(enabled.isChecked());click(enabled);assertFalse(enabled.isChecked());click(d.getButton(AlertDialog.BUTTON_POSITIVE));assertFalse("real editor persisted disable",s.rules().get(0).getEnabled());assertNull("Off rule left in On filter",view("Atlas"));assertNotNull(view("No on rules."));tap("Off");assertNotNull(view("Atlas · Off"));}
  finally{other.pause().stop().destroy();}}
 @Test public void optionalSetupFollowsConsentWithoutAnotherRuleWrite(){show();assertNotNull(view("Set up protection (optional)"));s.getPrefs().edit().putBoolean("consented",true).apply();idle();assertNull("already consented",view("Set up protection (optional)"));s.getPrefs().edit().putBoolean("consented",false).apply();idle();assertNotNull(view("Set up protection (optional)"));}
 @Test public void unrelatedHealthTickKeepsPageAndEditor(){s.saveRule(r(0,"Atlas","BLOCK",true));show();View button=view("Add an app rule");tap("Atlas");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();Spinner sp=spinner(d.getWindow().getDecorView());sp.setSelection(2);idle();s.getPrefs().edit().putLong("guard_health_changed",1234).apply();idle();assertSame(button,view("Add an app rule"));assertTrue(d.isShowing());assertEquals(2,sp.getSelectedItemPosition());d.dismiss();}
 @Test public void externalChangeDoesNotDiscardOrOverwriteOpenDraft(){long id=s.saveRule(r(0,"Atlas","BLOCK",true));show();tap("Atlas");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();Spinner sp=spinner(d.getWindow().getDecorView());sp.setSelection(1);idle();s.saveRule(r(id,"Atlas renamed","DELAY",true));idle();assertTrue(d.isShowing());assertEquals(1,sp.getSelectedItemPosition());click(d.getButton(AlertDialog.BUTTON_POSITIVE));assertTrue(d.isShowing());assertEquals("DELAY",s.rules().get(0).getMode());assertNotNull(find(d.getWindow().getDecorView(),"Rule changed or unavailable. Close and reopen it before saving. You can pause protection in Settings."));d.dismiss();idle();assertNotNull("next open uses current rule",view("Atlas renamed"));}
 @Test public void insertionWhileElsewhereDoesNotSwitchTabs(){show();a.navigate("today");idle();View start=view("Start session");assertNotNull(start);s.saveRule(r(0,"Atlas","BLOCK",true));idle();assertNotNull(view("Start session"));assertNull(view("Atlas"));show();assertNotNull(view("Atlas"));}
}
