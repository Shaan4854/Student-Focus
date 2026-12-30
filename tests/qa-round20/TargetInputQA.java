import android.app.*;import android.content.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import com.shaanguard.studyfocus.Rule;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;
import static org.junit.Assert.*;import org.robolectric.shadows.ShadowAlertDialog;

/** All labels, domains, handles and data are synthetic. No retail browser or network. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TargetInputQA {
 static final String CHROME="com.android.chrome",YOUTUBE="com.google.android.youtube";
 Application app;FocusStore store;MainActivity activity;ActivityController<MainActivity> ctl;AlertDialog dlg;EditText field;
 String consentText;String original;
 @Before public void before(){
  app=RuntimeEnvironment.getApplication();store=FocusStore.Companion.get(app);store.clearRules();
  assertEquals(System.getProperty("timer.qa.locale","en-rUS").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);activity=ctl.get();idle();
 }
 @After public void after(){if(dlg!=null && dlg.isShowing())dlg.dismiss();ctl.pause().stop().destroy();}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View find(View v,String text){if(v instanceof TextView && text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View t=find(g.getChildAt(i),text);if(t!=null)return t;}}return null;}
 void click(View v){assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());v.performClick();idle();}
 View inside(String t){return find(dlg.getWindow().getDecorView(),t);}
 void open(String mode){boolean web=mode.startsWith("WEB");original=web?"study.example":"@study";
  consentText=web?"Allow local comparison of the visible address bar for this rule":"Allow local comparison of the visible creator handle for this rule";
  store.saveRule(new Rule(0,web?CHROME:YOUTUBE,"Practice fixture",mode,30,10,0,0,127,true,false,original));
  activity.navigate("rules");idle();click(find(activity.getWindow().getDecorView(),"Practice fixture"));
  dlg=ShadowAlertDialog.getLatestAlertDialog();assertTrue(dlg.isShowing());field=(EditText)inside(original);assertNotNull(field);
  CheckBox consent=(CheckBox)inside(consentText);click(consent);assertTrue(consent.isChecked());
 }
 void save(){click(dlg.getButton(AlertDialog.BUTTON_POSITIVE));}
 Rule saved(){assertEquals(1,store.rules().size());return store.rules().get(0);}
 String dns(int n,char c){String stem=String.valueOf(c).repeat(60)+".";
  String out=stem.repeat(3)+String.valueOf(c).repeat(n-8-3*61)+".example";assertEquals(n,out.length());return out;}
 String web512(){String v=dns(245,'a')+","+dns(245,'b')+","+"q".repeat(12)+".example";assertEquals(512,v.length());return v;}
 String creator512(){String v=("@"+"h".repeat(29)+",").repeat(16)+"@"+"s".repeat(15);assertEquals(512,v.length());return v;}
 void replace(String v){field.getText().replace(0,field.length(),v);idle();}
 void paste(String v){
  ClipboardManager cb=(ClipboardManager)app.getSystemService(Context.CLIPBOARD_SERVICE);
  cb.setPrimaryClip(ClipData.newPlainText("Synthetic QA text",v));field.requestFocus();field.setSelection(0,field.length());
  assertTrue("native Paste action handled",field.onTextContextMenuItem(android.R.id.paste));idle();
 }
 @Test public void oversizedNativePasteCannotPersistAChangedDenyDomain(){
  open("WEB_DENY");paste(web512()+".org");save();
  assertEquals("A truncated host must not be committed",original,saved().getTarget());
  assertTrue("keep editor open with recovery",dlg.isShowing());assertNotNull("show field error",field.getError());
 }
 @Test public void oversizedAllowListNeverDropsFinalStudySite(){
  open("WEB_ALLOW");replace(web512()+",last.example");save();
  assertEquals("an omitted allowed study site could falsely restrict access",original,saved().getTarget());
  assertTrue(dlg.isShowing());
 }
 @Test public void rejectedPastePreservesEntireSelectedDraft(){
  open("WEB_DENY");String draft="alpha.example,beta.example";replace(draft);
  field.getText().replace(0,"alpha.example".length(),web512()+".org");idle();
  assertEquals("reject rather than partially replace selected text",draft,field.getText().toString());
  assertNotNull("surface the reason as soon as the replacement is refused, before Save",field.getError());
 }
 @Test public void exactLimitRuleSavesAndOnlyMatchesTheExpectedDomain(){
  open("WEB_DENY");String exact=web512();replace(exact);save();assertFalse(dlg.isShowing());assertEquals(exact,saved().getTarget());
  assertNotNull(ContentRules.INSTANCE.matchingId(store.rules(),"q".repeat(12)+".example"));
  assertNull(ContentRules.INSTANCE.matchingId(store.rules(),"q".repeat(12)+".example.org"));
 }
 @Test public void correctedShorterPasteCanSaveAfterARejectedPaste(){
  open("WEB_ALLOW");replace(web512()+",last.example");save();assertTrue(dlg.isShowing());
  // Correct in the same dispatcher turn as a second refusal; a stale queued warning must not come back.
  field.getText().replace(0,field.length(),web512()+".org");
  field.getText().replace(0,field.length(),"revision.example,art.example");idle();assertNull(field.getError());
  save();assertFalse(dlg.isShowing());assertEquals("revision.example,art.example",saved().getTarget());
  assertNull(ContentRules.INSTANCE.matchingId(store.rules(),"art.example"));assertNotNull(ContentRules.INSTANCE.matchingId(store.rules(),"other.example"));
 }
 @Test public void overLimitHandleCannotBeTruncatedIntoADifferentCreator(){
  open("YT_DENY");replace(creator512()+"extra");save();assertEquals(original,saved().getTarget());assertTrue(dlg.isShowing());
 }
 @Test public void rejectedDraftNeverPreventsTurningOffTheSavedRule(){
  open("WEB_ALLOW");replace(web512()+",last.example");click(inside("Rule enabled"));save();
  assertFalse(dlg.isShowing());assertFalse(saved().getEnabled());assertEquals(original,saved().getTarget());
 }
 @Test public void cancelledOverflowDoesNotLeakIntoReopenedEditor(){
  open("WEB_DENY");replace(web512()+".org");click(dlg.getButton(AlertDialog.BUTTON_NEGATIVE));assertEquals(original,saved().getTarget());
  click(find(activity.getWindow().getDecorView(),"Practice fixture"));dlg=ShadowAlertDialog.getLatestAlertDialog();field=(EditText)inside(original);
  click(inside(consentText));save();assertFalse(dlg.isShowing());assertEquals(original,saved().getTarget());
 }
 @Test public void oneExtraCharacterIsNotDiscardedToLeaveAValidInput(){
  open("WEB_DENY");replace(web512()+"s");save();assertTrue(dlg.isShowing());assertEquals(original,saved().getTarget());
 }
 @Test public void repeatedSaveAndNoOpIMEEditCannotAcknowledgeRejectedInput(){
  open("WEB_ALLOW");replace(web512()+",another.example");
  String current=field.getText().toString();field.getText().replace(0,field.length(),current);idle();
  save();assertTrue(dlg.isShowing());save();assertTrue(dlg.isShowing());assertEquals(original,saved().getTarget());
 }
 @Test public void editingWithinExactMaximumReplacesOnlyTheChosenRegion(){
  open("WEB_DENY");replace(web512());String expected=web512().replace("qqqqqqqqqqqq","zzzzzzzzzzzz");
  int from=field.length()-20;field.getText().replace(from,from+12,"zzzzzzzzzzzz");idle();
  save();assertFalse(dlg.isShowing());assertEquals(expected,saved().getTarget());
 }
 @Test public void smallerMalformedTargetStillFailsTheOriginalValidation(){
  open("WEB_DENY");replace("https://study.example/path");save();assertTrue(dlg.isShowing());assertEquals(original,saved().getTarget());assertNotNull(field.getError());
 }
}
