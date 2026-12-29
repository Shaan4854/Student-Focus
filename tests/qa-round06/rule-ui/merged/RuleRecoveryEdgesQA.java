import android.app.*;import android.content.*;import android.database.Cursor;import android.database.sqlite.*;import android.os.*;
import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import com.shaanguard.studyfocus.Rule;
import org.junit.Test;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.ShadowAlertDialog;
import java.lang.reflect.Method;import java.time.*;import java.util.*;import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
/** Actual native editor and Activity callbacks; disposable synthetic SQLite and mocked Android APIs only. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w320dp-h533dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RuleRecoveryEdgesQA extends CalmQA {
 @Override public void matrix(){}
 boolean fixed=Boolean.getBoolean("qa.fixed");int pass=0, faults=0;
 FocusStore fs(){return FocusStore.Companion.get(app());}
 long rev(){return prefs().getLong("rules_revision",0);}
 void ck(boolean yes,String text){assertTrue(text,yes);pass++;System.out.println("RULE-EDGE API"+Build.VERSION.SDK_INT+" PASS "+text);}
 void issue(boolean good,String text){if(!good)faults++;System.out.println("RULE-EDGE API"+Build.VERSION.SDK_INT+" "+(good?"PASS":"DEFECT")+" "+text);}
 void done(String method){System.out.println("RULE-EDGE SUMMARY API"+Build.VERSION.SDK_INT+" fixed="+fixed+" "+method+" passing="+pass+" defects="+faults);}
 void init(){RuntimeEnvironment.setFontScale(2f);prefs().edit().putString("theme_style",Build.VERSION.SDK_INT>=35?"signal":"after").putBoolean("dark",true).commit();}
 void relayout(MainActivity a){layout(a,320,533);layout(a,320,533);}
 View clickable(View v){while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;return need(v,"action");}
 void click(MainActivity a,String exact){View v=need(text(a,exact),exact);clickable(v).performClick();relayout(a);}
 void tab(MainActivity a,String name){View v=null;for(View x:all(a)){String c=x.getContentDescription()==null?"":x.getContentDescription().toString();if(x.isClickable()&&(c.equals(name)||c.equals(name+", current tab"))){v=x;break;}}need(v,name).performClick();relayout(a);}
 AlertDialog dialog(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);return d;}
 List<View> dViews(AlertDialog d){List<View> v=new ArrayList<>();collect(d.getWindow().getDecorView(),v);return v;}
 View dlgText(AlertDialog d,String starts){for(View v:dViews(d))if(visibleText(v).startsWith(starts))return v;return null;}
 View dlgId(AlertDialog d,String starts){for(View v:dViews(d)){CharSequence c=v.getContentDescription();if(c!=null&&c.toString().startsWith(starts))return v;}return null;}
 <T extends View> T first(AlertDialog d,Class<T> cls){for(View v:dViews(d))if(cls.isInstance(v))return cls.cast(v);return null;}
 void settleDialog(AlertDialog d){shadowOf(Looper.getMainLooper()).idle();View r=d.getWindow().getDecorView();r.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(501,View.MeasureSpec.EXACTLY));r.layout(0,0,320,501);shadowOf(Looper.getMainLooper()).idle();}
 AlertDialog open(MainActivity a,String p,String label,Rule prior,String initial,boolean bedtime)throws Exception{
   Method m=MainActivity.class.getDeclaredMethod("ruleEditor",String.class,String.class,Rule.class,String.class,Class.forName("com.shaanguard.studyfocus.BoundaryPresets$Template"));m.setAccessible(true);
   Object tpl=bedtime?BoundaryPresets.INSTANCE.getBedtime():null;
   m.invoke(a,p,label,prior,initial,tpl);AlertDialog d=dialog();settleDialog(d);return d;
 }
 void save(AlertDialog d){d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();}
 Rule byId(long id){return fs().rules().stream().filter(r->r.getId()==id).findFirst().orElseThrow();}
 Rule add(String p,String title,String mode){long id=fs().saveRule(new Rule(0,p,title,mode,30,10,0,0,127,true,false,""));return byId(id);}
 @Test public void staleRapidControls()throws Exception {
   init();ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();relayout(a);
   AlertDialog d=open(a,"fixture.example.rapid","Rapid fixture",null,"BLOCK",false);
   Button stale=d.getButton(AlertDialog.BUTTON_POSITIVE);long before=rev();
   stale.performClick();shadowOf(Looper.getMainLooper()).idle();ck(fs().rules().size()==1&&rev()==before+1&&!d.isShowing(),"first valid Save writes exactly one rule");
   // Repeat delivery to the retained View/listener after its dialog was dismissed.
   // This is an adversarial stale callback, not a claim that a physical double-tap behaves so.
   stale.performClick();shadowOf(Looper.getMainLooper()).idle();
   boolean once=fs().rules().size()==1&&rev()==before+1;
   issue(once,"dismissed editor stale Save does not create duplicate rule; rows="+fs().rules().size()+" revisionDelta="+(rev()-before));
   ck(once==fixed,"known old/new duplicate behavior reproduced exactly");
   // A separate explicit new draft and valid save remains allowed.
   int count=fs().rules().size();d=open(a,"fixture.example.rapid","Intentional second",null,"BLOCK",false);save(d);
   ck(fs().rules().size()==count+1,"a fresh explicit rule draft can save even same package");
   AlertDialog abandoned=open(a,"fixture.example.abandoned","Earlier draft",null,"BLOCK",false);
   Button abandonedSave=abandoned.getButton(AlertDialog.BUTTON_POSITIVE);
   AlertDialog newest=open(a,"fixture.example.newest","Newest draft",null,"BLOCK",false);
   int draftsBefore=fs().rules().size();
   abandonedSave.performClick();shadowOf(Looper.getMainLooper()).idle();
   boolean earlierIgnored=fs().rules().size()==draftsBefore;
   issue(earlierIgnored,"replaced earlier editor callback cannot write another rule");
   ck(earlierIgnored==fixed,"old/new replaced-dialog identity reproduced");
   int newestBefore=fs().rules().size();save(newest);
   ck(fs().rules().size()==newestBefore+1&&fs().rules().stream().anyMatch(r->r.getPackageName().equals("fixture.example.newest")),"current fresh editor can save");
   if(abandoned.isShowing())abandoned.dismiss();
   // The ordinary Android settings layout must not interpret an old OFF callback as ON.
   prefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).putLong("pause_until_wall",0).commit();
   tab(a,"Rules");View settings=need(desc(a,"Open settings"),"settings");settings.performClick();relayout(a);
   View off=clickable(need(text(a,"Turn protection off"),"off"));
   off.performClick();relayout(a);ck(!prefs().getBoolean("protection_enabled",true),"first master OFF disables local protection");
   off.performClick();relayout(a);
   boolean offStayed=!prefs().getBoolean("protection_enabled",true);
   issue(offStayed,"stale master-OFF callback cannot turn protection back ON");
   ck(offStayed==fixed,"known old/new master-off replay behavior reproduced");
   if(prefs().getBoolean("protection_enabled",false))click(a,"Turn protection off");
   click(a,"Turn protection on");ck(prefs().getBoolean("protection_enabled",false),"fresh explicit master-ON still works");
   off.performClick();relayout(a);
   boolean afterNewOn=prefs().getBoolean("protection_enabled",false);
   issue(afterNewOn,"already consumed old master-off cannot affect later deliberate ON");
   ck(afterNewOn==fixed,"old/new consumed callback after fresh opposite action reproduced");
   if(!afterNewOn)click(a,"Turn protection on");
   View pause=clickable(need(text(a,"Pause for 15 minutes"),"pause"));
   pause.performClick();relayout(a);long deadline=prefs().getLong("pause_until_wall",0);ck(deadline>System.currentTimeMillis(),"first local Pause establishes future deadline");
   pause.performClick();relayout(a);
   boolean stillPaused=prefs().getLong("pause_until_wall",0)==deadline;
   issue(stillPaused,"stale Pause callback cannot resume protection");
   ck(stillPaused==fixed,"known old/new pause replay behavior reproduced");
   if(prefs().getLong("pause_until_wall",0)==0)click(a,"Pause for 15 minutes");
   click(a,"Resume now");ck(prefs().getLong("pause_until_wall",-1)==0,"fresh deliberate Resume still works");
   // Cancel a real delete confirmation, then inject delayed stale confirm button callback.
   Rule keep=add("fixture.example.keep","Keep this","BLOCK");d=open(a,keep.getPackageName(),keep.getLabel(),keep,"BLOCK",false);
   d.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();shadowOf(Looper.getMainLooper()).idle();AlertDialog confirm=dialog();
   Button oldDelete=confirm.getButton(AlertDialog.BUTTON_POSITIVE);confirm.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();shadowOf(Looper.getMainLooper()).idle();ck(!confirm.isShowing()&&byId(keep.getId()).equals(keep),"explicit Keep dismisses delete confirmation without mutation");
   oldDelete.performClick();shadowOf(Looper.getMainLooper()).idle();
   boolean kept=fs().rules().stream().anyMatch(r->r.getId()==keep.getId());
   issue(kept,"cancelled delete confirmation late callback cannot remove saved rule");
   ck(kept==fixed,"known old/new stale delete callback reproduced");
   Rule explicitRemove=kept?byId(keep.getId()):add("fixture.example.deliberate","Deliberate remove","BLOCK");
   int beforeRemove=fs().rules().size();
   d=open(a,explicitRemove.getPackageName(),explicitRemove.getLabel(),explicitRemove,"BLOCK",false);
   d.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();shadowOf(Looper.getMainLooper()).idle();dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
   ck(fs().rules().size()==beforeRemove-1&&fs().rules().stream().noneMatch(r->r.getId()==explicitRemove.getId()),"fresh explicit delete removes only intended row");
   stop(ctl);done("staleRapidControls");
 }
 @Test public void draftConsentAndCivilWindows() throws Exception{
   init();ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();relayout(a);
   String browser="com.android.chrome";AlertDialog d=open(a,browser,"Budget fixture",null,"LIMIT",true);
   EditText number=(EditText)need(dlgId(d,"Daily budget"),"numeric daily limit");
   number.setText("0");save(d);ck(fs().rules().isEmpty()&&d.isShowing()&&number.getError()!=null,"invalid zero daily budget does not save");
   number.setText("45");shadowOf(app().getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),app().getPackageName(),AppOpsManager.MODE_IGNORED);ck(!UsageReader.INSTANCE.hasAccess(app()),"synthetic OS Usage Access explicitly unavailable");
   save(d);ck(!d.isShowing()&&fs().rules().size()==1,"valid LIMIT can be saved without optional grant");
   Rule limit=fs().rules().get(0);
   ck(limit.getMode().equals("LIMIT")&&limit.getMinutes()==45&&limit.getStartMinute()==1320&&limit.getEndMinute()==420&&limit.getDaysMask()==127,"actual bedtime preset persists exact local overnight schedule and budget");
   ck(!prefs().getBoolean("consented",false)&&!prefs().getBoolean("protection_enabled",false)&&!UsageReader.INSTANCE.hasAccess(app()),"saving budget never creates Accessibility opt-in or Usage Access");
   d=open(a,browser,"Coincident block",null,"BLOCK",true);save(d);ck(fs().rules().size()==2,"overlapping block and limit saved independently");
   Rule blocker=fs().rules().get(1);
   ZoneId ny=ZoneId.of("America/New_York");
   ZonedDateTime spring=ZonedDateTime.of(LocalDate.of(2027,3,14),LocalTime.of(3,30),ny);
   ck(Rules.INSTANCE.active(limit,spring,false)&&Rules.INSTANCE.active(blocker,spring,false),"saved overnight windows agree through spring DST gap");
   ZonedDateTime end=ZonedDateTime.of(spring.toLocalDate(),LocalTime.of(7,0),ny);
   ck(Rules.INSTANCE.nextBoundary(limit,spring).equals(end)&&!Rules.INSTANCE.active(limit,end,false),"actual saved rule next boundary end-exclusive at 07:00 after DST");
   LocalDateTime repeated=LocalDateTime.of(2027,11,7,1,30);
   for(ZoneOffset offset:ny.getRules().getValidOffsets(repeated))ck(Rules.INSTANCE.active(limit,ZonedDateTime.ofLocal(repeated,ny,offset),false),"saved overnight covers repeated fall DST offset "+offset);
   // Actual selective editor dialog and mode resets.
   d=open(a,browser,"Selective fixture",null,"WEB_DENY",false);Spinner spin=first(d,Spinner.class);
   EditText field=first(d,EditText.class);assertNotNull(field);
   CheckBox consent=(CheckBox)need(dlgText(d,"Allow local comparison"),"field consent");
   field.setText("school.example");save(d);ck(d.isShowing()&&fs().rules().size()==2&&consent.getError()!=null,"selective rule rejects Save without extra field consent");
   consent.setChecked(true);int allow=-1;for(int i=0;i<spin.getAdapter().getCount();i++)if(spin.getAdapter().getItem(i).toString().contains("Study sites only"))allow=i;
   assertTrue(allow>=0);spin.setSelection(allow);settleDialog(d);
   ck(!consent.isChecked(),"switching selective behavior resets extra consent");
   save(d);ck(d.isShowing()&&fs().rules().size()==2,"new selective mode cannot inherit previous consent");
   consent.setChecked(true);field.setText("https://school.example/lesson");save(d);ck(d.isShowing()&&fs().rules().size()==2&&field.getError()!=null,"full URL rejected rather than saved as domain");
   field.setText("school.example");save(d);ck(!d.isShowing()&&fs().rules().size()==3,"explicit new field consent plus valid domain can save");
   Rule selected=fs().rules().get(2);ck(selected.getMode().equals("WEB_ALLOW")&&selected.getTarget().equals("school.example"),"actual selected mode and exact local target stored");
   // An ordinary stale edit must not overwrite a concurrent legitimate update.
   d=open(a,limit.getPackageName(),limit.getLabel(),limit,"LIMIT",false);
   Rule concurrent=new Rule(limit.getId(),limit.getPackageName(),limit.getLabel(),limit.getMode(),50,limit.getDelaySeconds(),limit.getStartMinute(),limit.getEndMinute(),limit.getDaysMask(),limit.getEnabled(),limit.getDuringFocus(),limit.getTarget());
   fs().saveRule(concurrent);long changedRev=rev();
   save(d);ck(d.isShowing()&&byId(limit.getId()).equals(concurrent)&&rev()==changedRev,"stale ordinary editor cannot rewrite changed rule");
   d.dismiss();tab(a,"Rules");
   View status=need(prefix(a,"Protection · "),"protection");ck(!visibleText(status).contains("Blocking now")&&!visibleText(status).contains("Active enforcement"),"overlapping saved rules without grant do not imply active protection");
   stop(ctl);done("draftConsentAndCivilWindows");
 }
 @Test public void unreadableRuleStoreRecovery()throws Exception{
   init();
   // Fixture-only unknown future protection DB; no real records or system state.
   try(SQLiteDatabase db=app().openOrCreateDatabase("focus_private.db",0,null)){
     db.execSQL("CREATE TABLE future_rule(s TEXT)");db.execSQL("INSERT INTO future_rule VALUES('preserve synthetic record')");db.setVersion(2);
   }
   prefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).putLong("pause_until_wall",0).commit();
   SessionStore.INSTANCE.entries(app(),10,0); // initialize separate study fixture database
   try(SQLiteDatabase db=app().openOrCreateDatabase("study_ledger_v1.db",0,null)){
      long now=System.currentTimeMillis();
      db.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",new Object[]{"old-study",now-120000L,now-60000L,LocalDate.now().toString(),"Earlier study fixture","Countdown",60000L,"Completed"});
   }
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();relayout(a);
   View status=need(prefix(a,"Protection · "),"protection");ck(!visibleText(status).contains("Blocking now")&&!visibleText(status).contains("Active enforcement"),"unreadable protection DB never claims current blocking");
   tab(a,"Rules");ck(text(a,"Rule list unverified")!=null&&prefix(a,"Saved rules could not be read")!=null,"actual Rules page reports unreadable data");
   View settings=need(desc(a,"Open settings"),"recovery Settings");settings.performClick();relayout(a);
   click(a,"Pause for 15 minutes");ck(prefs().getLong("pause_until_wall",0)>System.currentTimeMillis(),"unreadable rule store does not prevent local emergency pause");
   click(a,"Turn protection off");ck(!prefs().getBoolean("protection_enabled",true),"user can turn protection off independently of unreadable rules");
   tab(a,"Today");ck(text(a,"Start session")!=null,"separate study timer remains available");
   click(a,"Start session");FocusSnapshot live=SessionStore.INSTANCE.snapshot(a);ck(live!=null,"actual timer starts while rule DB is future/unreadable");
   boolean insights=true;
   try{tab(a,"Insights");}catch(RuntimeException|AssertionError ex){insights=false;System.out.println("RULE-EDGE OBSERVED API"+Build.VERSION.SDK_INT+" Insights lookup failed: "+ex.getClass().getSimpleName());ex.printStackTrace(System.out);}
   issue(insights,"Insights remains available when protection data cannot be read rather than crashing or inventing counts");
   ck(insights==fixed,"known old/new unreadable protection-store Insights outcome");
   if(insights){
      ck(text(a,"Unavailable")!=null&&text(a,"Interventions today")!=null&&prefix(a,"Intervention history unavailable")!=null,"unreadable metrics marked unavailable; no fake zero chart");
      ck(text(a,"Earlier study fixture")!=null,"actual preserved study journal remains visible in Insights");
      click(a,"Badges");AlertDialog badges=dialog();settleDialog(badges);
      ck(dlgText(badges,"Saved rule status unavailable")!=null&&dlgText(badges,"Ignition")!=null,"independent study badges available and unknown rule badge not presented as zero");
      badges.dismiss();relayout(a);click(a,"History");AlertDialog hist=dialog();settleDialog(hist);
      ck(dlgText(hist,"Intervention retention status unavailable")!=null&&dlgText(hist,"Earlier study fixture")!=null,"history intact with honest unreadable protection-retention note");
      hist.dismiss();relayout(a);
   }
   // User-created study state and unknown future rules record remain untouched.
   ck(SessionStore.INSTANCE.snapshot(a).getId().equals(live.getId()),"independent active timer identity preserved");
   try(SQLiteDatabase db=app().openOrCreateDatabase("focus_private.db",0,null);Cursor c=db.rawQuery("SELECT s FROM future_rule",null)){
      ck(db.getVersion()==2&&c.moveToFirst()&&c.getString(0).equals("preserve synthetic record"),"future protection DB and contents preserved without destructive downgrade");
   }
   stop(ctl);done("unreadableRuleStoreRecovery");
 }
}
