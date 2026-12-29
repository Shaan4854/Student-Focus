import android.app.*;import android.content.*;import android.graphics.*;import android.database.sqlite.SQLiteDatabase;
import android.os.*;import android.view.*;import android.widget.*;import android.text.Layout;
import com.shaanguard.studyfocus.*;
import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.shadows.ShadowAlertDialog;
import java.time.*;import java.util.*;import java.io.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
/**
 * Native-view JVM audit under constrained mdpi viewport. No physical-phone/IME/TalkBack
 * claims. Dialog content measured under the same small synthetic viewport.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w320dp-h533dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SecondaryAccessibilityQA {
 static final int W=320,H=533,DW=320,DH=501;
 static final String LONG_APP="International academic reference library and preparation workspace";
 static final String LONG_SUB="Advanced mathematical economics and interdisciplinary problem solving";
 int pass=0,warn=0,missing=0,shotId=0;String ctx="";
 Application app(){return RuntimeEnvironment.getApplication();}
 android.content.SharedPreferences prefs(){return app().getSharedPreferences("focus_settings",0);}
 void idle(){shadowOf(Looper.getMainLooper()).idle();}
 String txt(View v){return v instanceof TextView?((TextView)v).getText().toString():"";}
 String desc(View v){CharSequence c=v.getContentDescription();return c==null?"":c.toString();}
 void collect(View v,List<View> all){if(v.getVisibility()!=View.VISIBLE)return;all.add(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),all);}}
 List<View> all(View root){List<View> a=new ArrayList<>();collect(root,a);return a;}
 View exact(View r,String name){for(View v:all(r))if(txt(v).equalsIgnoreCase(name)||desc(v).equalsIgnoreCase(name))return v;return null;}
 View prefix(View r,String name){for(View v:all(r))if(txt(v).toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT))||desc(v).toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT)))return v;return null;}
 View hit(View v){if(v==null)return null;for(View c=v;c!=null;c=c.getParent() instanceof View?(View)c.getParent():null)if(c.isClickable()&&c.isEnabled())return c;return null;}
 void report(boolean ok,String label){if(ok)pass++;else missing++;System.out.println("SECONDARY "+(ok?"PASS":"FAIL")+" "+ctx+" "+label);}
 void warning(String msg){warn++;System.out.println("SECONDARY WARN "+ctx+" "+msg);}
 void layout(View root,int w,int h){idle();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);}
 View root(MainActivity a){return a.getWindow().getDecorView();}
 View dialogRoot(AlertDialog d){return d.getWindow().getDecorView();}
 void shot(View r,String name,int w,int h)throws Exception{
   Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);r.draw(c);
   File f=new File("evidence/"+ctx.replaceAll("[^a-zA-Z0-9-]","_")+"-"+name+"-"+(++shotId)+".png");
   try(FileOutputStream os=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.PNG,100,os);}b.recycle();
   System.out.println("SECONDARY IMAGE "+f.getName());
 }
 void textCheck(View root,View v,String label) throws Exception{
   if(!(v instanceof TextView)||v instanceof EditText)return;
   TextView t=(TextView)v;Layout l=t.getLayout();if(l==null||t.getWidth()<=0||t.getHeight()<=0)return;
   int avail=t.getHeight()-t.getTotalPaddingTop()-t.getTotalPaddingBottom();
   boolean truncated=l.getLineCount()>0&&l.getLineEnd(l.getLineCount()-1)<t.getText().length();
   int ell=0;for(int i=0;i<l.getLineCount();i++)ell+=l.getEllipsisCount(i);
   if(l.getHeight()>avail+2||truncated||ell>0){
     warning("text may be clipped "+label+" lines="+l.getLineCount()+" textHeight="+l.getHeight()+" interiorHeight="+avail+" ellipsis="+ell+" truncated="+truncated);
     shot(root,"text-warning",root.getWidth(),root.getHeight());
   }
 }
 Rect rootRect(View root){Rect visible=new Rect();Point offset=new Point();if(root.getGlobalVisibleRect(visible,offset)){Rect actual=new Rect(offset.x,offset.y,offset.x+root.getWidth(),offset.y+root.getHeight());if(actual.intersect(visible))return actual;}return new Rect(0,0,root.getWidth(),root.getHeight());}
 Rect clipped(View v,Rect outer){Rect r=new Rect();if(!v.getGlobalVisibleRect(r)||!r.intersect(outer))r.setEmpty();return r;}
 ScrollView scrollAncestor(View v){ViewParent p=v.getParent();while(p instanceof View&&!(p instanceof ScrollView))p=p.getParent();return p instanceof ScrollView?(ScrollView)p:null;}
 // A tall card/row may be bigger than the viewport. At least one contiguous 48dp
 // touch area plus normal scroll-to-control suffices; report full visibility separately.
 boolean touch(View root,View label,String name,boolean click) throws Exception{
   View v=hit(label);
   if(v==null){report(false,"missing enabled action: "+name);shot(root,"missing-action",root.getWidth(),root.getHeight());return false;}
   // Compare against the actual measured outer host bitmap, not a global
   // window rectangle that can extend beyond our constrained viewport.
   Rect outer=rootRect(root);
   ScrollView sc=scrollAncestor(v);
   Rect viewport=new Rect(outer);
   if(sc!=null){Rect sr=new Rect();if(sc.getGlobalVisibleRect(sr)&&sr.intersect(outer))viewport=sr;}
   int desired=Math.min(v.getHeight(),Math.max(0,viewport.height()));
   boolean scroll=v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),Math.max(1,desired)),true);
   idle();
   Rect rect=clipped(v,outer);boolean visible=!rect.isEmpty();
   if(!visible||rect.height()<Math.min(desired,v.getHeight())-1||rect.width()<Math.min(48,v.getWidth())){
      if(sc!=null){Rect rel=new Rect(0,0,v.getWidth(),Math.max(1,desired));sc.offsetDescendantRectToMyCoords(v,rel);sc.scrollTo(0,Math.max(0,rel.top-sc.getPaddingTop()));idle();}
      rect=clipped(v,outer);visible=!rect.isEmpty();
   }
   boolean reachable=visible&&rect.width()>=Math.min(48,v.getWidth())&&rect.height()>=Math.min(48,v.getHeight());
   boolean fullFeasible=visible&&rect.width()>=v.getWidth()-1&&rect.height()>=desired-1;
   report(reachable,name+" reachable="+reachable+" bounds="+v.getWidth()+"x"+v.getHeight()+" clipped="+rect.width()+"x"+rect.height()+" desiredHeight="+desired+" fullFeasible="+fullFeasible+" focusable="+v.isFocusable()+" requestScroll="+scroll);
   if(!fullFeasible&&v.getHeight()<=viewport.height()){warning("control not fully visible within modeled viewport: "+name+" desired="+desired+" actual="+rect.height());shot(root,"control-clip",root.getWidth(),root.getHeight());}
   if(v.getWidth()<48||v.getHeight()<48){warning("target under 48dp: "+name+" actual="+v.getWidth()+"x"+v.getHeight());shot(root,"small-target",root.getWidth(),root.getHeight());}
   if(!reachable)shot(root,"visibility-fail",root.getWidth(),root.getHeight());
   if(label instanceof TextView)textCheck(root,label,name);
   if(v instanceof TextView&&v!=label)textCheck(root,v,name+" action");
   if(click&&reachable){boolean done=v.performClick();idle();report(done,name+" action responds");return done;}
   return reachable;
 }
 boolean touch(MainActivity a,String label,boolean click)throws Exception{return touch(root(a),exact(root(a),label),label,click);}
 void tab(MainActivity a,String label)throws Exception{
   if(!touch(a,label,true))return;layout(root(a),W,H);
 }
 AlertDialog dlg(){return ShadowAlertDialog.getLatestAlertDialog();}
 View prepare(AlertDialog d){View r=dialogRoot(d);layout(r,DW,DH);return r;}
 boolean dialogAction(AlertDialog d,String label,boolean click)throws Exception{
    View r=dialogRoot(d);return touch(r,exact(r,label),label,click);
 }
 void auditTextBounds(View root,String context)throws Exception{
   // Look only at fully measured TextViews in the current viewport with visible bounds;
   // no decorative overlap or intentionally offscreen scroll content is reported.
   Set<String> sampled=new HashSet<>();
   for(View v:all(root))if(v instanceof TextView&&!(v instanceof EditText)&&v.getWidth()>0&&v.getHeight()>0){
    Rect vv=new Rect();if(v.getGlobalVisibleRect(vv)&&vv.height()==v.getHeight()&&vv.width()==v.getWidth()&&sampled.add(txt(v)))textCheck(root,v,context+":"+txt(v).replace('\n',' ').substring(0,Math.min(55,txt(v).length())));
   }
 }
 void close(AlertDialog d)throws Exception{if(d==null||!d.isShowing())return;View r=dialogRoot(d);View dismiss=exact(r,"Close");if(dismiss==null)dismiss=exact(r,"Cancel");if(dismiss!=null)touch(r,dismiss,txt(dismiss),true);if(d.isShowing())d.dismiss();idle();}
 void populate(){
   FocusStore fs=FocusStore.Companion.get(app());
   fs.saveRule(new Rule(0,"fixture.example.longapp",LONG_APP,"DELAY",30,10,1320,420,127,true,false,""));
   for(int i=1;i<16;i++)fs.saveRule(new Rule(0,"fixture.example.app"+i,"Practice fixture "+i,"BLOCK",30,10,0,0,127,i%3!=0,false,""));
   SessionStore s=SessionStore.INSTANCE;s.addPlan(app(),LONG_SUB,LocalDate.now().plusDays(4),45);
   int day=LocalDate.now().getDayOfWeek().getValue();
   s.addBlock(app(),LONG_SUB,day,1320,60);s.addBlock(app(),"Physics",day,480,25);
   try(SQLiteDatabase db=app().openOrCreateDatabase("study_ledger_v1.db",0,null)){
    long time=System.currentTimeMillis()-120000L;String date=LocalDate.now().toString();
    for(int i=0;i<14;i++)db.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",new Object[]{"qa-"+i,time-1800000L-(i*1000),time-(i*1000),date,i%2==0?LONG_SUB:"Physics revision","Countdown",1800000L,"Completed"});
   }
 }
 void topAudit(MainActivity a)throws Exception{
    for(String name:new String[]{"Today","Rules","Focus","Plan","Insights","Open settings"})touch(a,name,false);
    auditTextBounds(root(a),"page");
 }
 void rules(MainActivity a,boolean populated,boolean photos)throws Exception{
   ctx+="-rules";tab(a,"Rules");if(photos)shot(root(a),"top",W,H);
   touch(a,"Add an app rule",false);
   touch(a,"Choose a schedule preset",false);
   topAudit(a);
   if(populated){
     View label=exact(root(a),LONG_APP);
     if(touch(root(a),label,"long application rule",true)){
       AlertDialog d=dlg();View r=prepare(d);if(photos)shot(r,"editor-top",DW,DH);
       dialogAction(d,"Save",false);dialogAction(d,"Delete",false);dialogAction(d,"Cancel",false);
       View behavior=exact(r,"Rule behavior");touch(r,behavior,"Rule behavior selector",false);
       touch(r,exact(r,"Rule enabled"),"Rule enabled toggle",false);
       View days=prefix(r,"Days ·");touch(r,days,"rule weekdays",false);
       View review=prefix(r,"Review before saving");
       if(review!=null){review.requestRectangleOnScreen(new Rect(0,0,Math.min(review.getWidth(),50),Math.min(review.getHeight(),50)),true);idle();}
       if(photos)shot(r,"editor-lower",DW,DH);
       auditTextBounds(r,"rule editor");
       close(d);layout(root(a),W,H);
     }
     if(touch(a,"Next",true)){layout(root(a),W,H);report(prefix(root(a),"Practice fixture 15")!=null,"second rule page populated and reachable");touch(a,"Previous",true);layout(root(a),W,H);}
   }else report(exact(root(a),"Try a starting point")!=null||exact(root(a),"TRY A STARTING POINT")!=null,"empty Rules starting point visible");
   ctx=ctx.substring(0,ctx.lastIndexOf("-rules"));
 }
 void plan(MainActivity a,boolean populated,boolean photos)throws Exception{
   ctx+="-plan";tab(a,"Plan");
   if(photos)shot(root(a),"exam-top",W,H);
   touch(a,"Exams",false);touch(a,"Weekly plan",false);
   touch(a,"Add exam plan",false);topAudit(a);
   if(populated){View appLabel=exact(root(a),LONG_SUB);report(appLabel!=null,"long exam subject preserved in view");if(appLabel!=null){appLabel.requestRectangleOnScreen(new Rect(0,0,56,52),true);idle();textCheck(root(a),appLabel,"long exam subject");if(photos)shot(root(a),"long-exam",W,H);}}
   // Real add dialog, cancel without mutating synthetic plans.
   if(touch(a,"Add exam plan",true)){AlertDialog d=dlg();View r=prepare(d);dialogAction(d,"Save",false);dialogAction(d,"Cancel",false);if(photos)shot(r,"new-exam",DW,DH);auditTextBounds(r,"new exam");close(d);layout(root(a),W,H);}
   if(touch(a,"Weekly plan",true)){
      layout(root(a),W,H);if(photos)shot(root(a),"weekly",W,H);
      for(View v:all(root(a)))if(desc(v).contains("scheduled blocks"))touch(root(a),v,"weekday "+desc(v),false);
      touch(a,"Add weekly slot",false);
      if(populated){View appLabel=exact(root(a),LONG_SUB);report(appLabel!=null,"long timetable subject preserved in view");if(appLabel!=null){appLabel.requestRectangleOnScreen(new Rect(0,0,56,52),true);idle();if(photos)shot(root(a),"long-weekly",W,H);}}
      if(touch(a,"Add weekly slot",true)){AlertDialog d=dlg();View r=prepare(d);dialogAction(d,"Save",false);dialogAction(d,"Cancel",false);if(photos)shot(r,"new-weekly",DW,DH);auditTextBounds(r,"new weekly");close(d);layout(root(a),W,H);}
   }
   ctx=ctx.substring(0,ctx.lastIndexOf("-plan"));
 }
 void history(MainActivity a,boolean populated,boolean photos)throws Exception{
   ctx+="-history";tab(a,"Insights");
   if(touch(a,"History",true)){
     AlertDialog d=dlg();View r=prepare(d);
     dialogAction(d,"Close",false);dialogAction(d,"All saved records",false);dialogAction(d,"Any mode",false);dialogAction(d,"Apply filters",false);
     if(photos)shot(r,"filters",DW,DH);
     if(populated){
       View name=exact(r,LONG_SUB);report(name!=null,"long synthetic archived subject preserved");
       if(name!=null){name.requestRectangleOnScreen(new Rect(0,0,54,52),true);idle();textCheck(r,name,"long archived subject");if(photos)shot(r,"record",DW,DH);}
       if(dialogAction(d,"Older",true)){report(prefix(r,"PAGE 2")!=null,"older archived records actually reachable");dialogAction(d,"Newer",true);}
     }else report(prefix(r,"No saved sessions match")!=null,"empty history text truthful");
     auditTextBounds(r,"history");
     close(d);layout(root(a),W,H);
   }
   ctx=ctx.substring(0,ctx.lastIndexOf("-history"));
 }
 void settings(MainActivity a,boolean photos)throws Exception{
   ctx+="-settings";
   if(touch(a,"Open settings",true)){
     layout(root(a),W,H);if(photos)shot(root(a),"top",W,H);
     touch(root(a),prefix(root(a),"Device Admin"),"Device Admin status/control",false);touch(a,"Quiet notifications",false);
     if(touch(a,"View protection diagnostics",true)){
        AlertDialog d=dlg();View r=prepare(d);
        dialogAction(d,"Close",false);dialogAction(d,"Refresh",false);
        if(photos)shot(r,"diagnostic-top",DW,DH);
        dialogAction(d,"Start local test",false);
        dialogAction(d,"Open app protection settings",false);
        dialogAction(d,"Keep studying without changing permissions",false);
        auditTextBounds(r,"diagnostics");
        if(photos)shot(r,"diagnostic-recovery",DW,DH);
        close(d);layout(root(a),W,H);
     }
   }
   ctx=ctx.substring(0,ctx.lastIndexOf("-settings"));
 }
 void one(String theme,boolean dark,float scale,boolean populated,boolean photos)throws Exception{
   RuntimeEnvironment.setFontScale(scale);
   prefs().edit().putString("theme_style",theme).putBoolean("dark",dark).putInt("focus_plan_tab",0).putInt("focus_plan_day",LocalDate.now().getDayOfWeek().getValue()).commit();
   ctx=(Boolean.getBoolean("qa.adaptive")?"after":"before")+"-api"+Build.VERSION.SDK_INT+"-"+theme+"-"+(dark?"night":"day")+"-"+(int)(scale*100)+"-"+(populated?"populated":"empty");
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(root(a),W,H);
   report(Math.abs(a.getResources().getConfiguration().fontScale-scale)<0.01f,"fontScale="+a.getResources().getConfiguration().fontScale+" viewport="+root(a).getWidth()+"x"+root(a).getHeight());
   // No permission state changed; actual projected app config persists theme.
   rules(a,populated,photos);plan(a,populated,photos);history(a,populated,photos);settings(a,photos);
   ctl.pause().stop().destroy();idle();
 }
 @Test public void largePopulated() throws Exception {
   populate();
   String[] themes={"orbit","paper","koi","signal","after","pop"};
   for(int i=0;i<themes.length;i++){boolean dark=(i%2==0)==(Build.VERSION.SDK_INT>=35);one(themes[i],dark,2f,true,i==0||i==2||i==5);}
   System.out.println("SECONDARY SUMMARY api="+Build.VERSION.SDK_INT+" populated pass="+pass+" fail="+missing+" warnings="+warn);
 }
 @Test public void emptyBaseline() throws Exception {
   one(Build.VERSION.SDK_INT>=35?"paper":"orbit",false,1f,false,true);
   one(Build.VERSION.SDK_INT>=35?"signal":"after",true,2f,false,true);
   System.out.println("SECONDARY SUMMARY api="+Build.VERSION.SDK_INT+" empty pass="+pass+" fail="+missing+" warnings="+warn);
 }
}
