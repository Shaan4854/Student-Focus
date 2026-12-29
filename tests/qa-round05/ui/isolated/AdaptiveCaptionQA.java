import android.app.*;import android.content.*;import android.graphics.*;
import android.view.*;import android.widget.*;import android.text.Layout;
import com.shaanguard.studyfocus.*;
import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import java.util.*;import java.time.*;import static org.junit.Assert.*;
/** Matched actual native-View host layout for base/candidate on a 320dp viewport. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w320dp-h533dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AdaptiveCaptionQA extends CalmQA {
 @Override public void matrix(){}
 final boolean fixed=Boolean.getBoolean("qa.adaptive");
 int faults=0, checks=0; String context="";
 String descText(View v){CharSequence d=v.getContentDescription();return d==null?"":d.toString();}
 View nav(MainActivity a,String full){for(View v:all(a)){String d=descText(v);if(v.isClickable()&&(d.equals(full)||d.equals(full+", current tab")))return v;}return null;}
 void settle(MainActivity a){layout(a,320,533);layout(a,320,533);}
 void require(boolean pass,String what){assertTrue(context+" "+what,pass);checks++;System.out.println("ADAPT-PASS "+context+" "+what);}
 void visual(boolean good,String what){if(!good)faults++;System.out.println("ADAPT-"+(good?"PASS":"ISSUE")+" "+context+" "+what);}
 boolean midWord(TextView v){
   Layout l=v.getLayout();if(l==null)return true;String s=v.getText().toString();
   for(int i=0;i<l.getLineCount()-1;i++){int end=l.getLineEnd(i);if(end>0&&end<s.length()&&Character.isLetterOrDigit(s.charAt(end-1))&&Character.isLetterOrDigit(s.charAt(end)))return true;}
   return false;
 }
 void go(MainActivity a,String full){View v=need(nav(a,full),full);assertTrue(v.performClick());settle(a);require(nav(a,full).isSelected()&&descText(nav(a,full)).equals(full+", current tab"),"selected full accessible name "+full);}
 TextView label(View item){List<View> list=new ArrayList<>();collect(item,list);return (TextView)list.stream().filter(v->v instanceof TextView).findFirst().orElseThrow();}
 void navAudit(MainActivity a, float scale)throws Exception{
   for(String full:new String[]{"Today","Rules","Focus","Plan","Insights"}){
    View item=need(nav(a,full),full);TextView t=label(item);Layout l=t.getLayout();Rect b=new Rect();
    require(item.getWidth()>=48&&item.getHeight()>=48&&item.getGlobalVisibleRect(b)&&b.width()==item.getWidth()&&b.height()==item.getHeight(),"whole visible 48dp tab "+full);
    require(descText(item).equals(full)||descText(item).equals(full+", current tab"),"complete tab accessibility label "+full);
    visual(l!=null&&l.getLineCount()==1&&!midWord(t),"tab "+full+" shown="+t.getText()+" px="+t.getTextSize()+" lines="+(l==null?-1:l.getLineCount())+" width="+t.getWidth()+" measured="+t.getPaint().measureText(t.getText().toString()));
    if(scale==1f)require(t.getText().toString().equals(full),"normal text full unchanged "+full);
   }
 }
 void heading(MainActivity a,String content)throws Exception{
   TextView t=(TextView)need(text(a,content),content);
   visual(!midWord(t),"title "+content+" lines="+t.getLayout().getLineCount()+" pixels="+t.getTextSize()+" width="+t.getWidth());
 }
 void weekly(MainActivity a)throws Exception {
   go(a,"Plan");View button=need(text(a,"Weekly plan"),"weekly");assertTrue(button.performClick());settle(a);
   List<View> days=new ArrayList<>();for(View v:all(a))if(v.isClickable()&&descText(v).contains("scheduled blocks"))days.add(v);
   require(days.size()==7,"all seven weekday controls");
   for(int i=0;i<7;i++){TextView t=(TextView)days.get(i);String day=DayOfWeek.of(i+1).getDisplayName(java.time.format.TextStyle.FULL,Locale.getDefault());
      require(descText(t).startsWith(day+",")&&t.getWidth()>=48&&t.getHeight()>=48,"chronological weekday and 48dp "+day);
      visual(!midWord(t),"weekly "+t.getText().toString().replace('\n','/')+" lines="+t.getLayout().getLineCount()+" width="+t.getWidth());
   }
   View chosen=days.get(2);assertTrue(chosen.performClick());settle(a);
   require(prefs().getInt("focus_plan_day",0)==3&&descText(chosen).endsWith(", selected"),"day selection identity/accessible state preserved");
   // Scroll the full weekday grid into view to capture in a constrained viewport.
   days.get(0).requestRectangleOnScreen(new Rect(0,0,days.get(0).getWidth(),days.get(0).getHeight()),true);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
 }
 void history(MainActivity a,float scale)throws Exception {
   go(a,"Insights");View h=need(text(a,"History"),"History");assertTrue(h.performClick());Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();View r=d.getWindow().getDecorView();
   r.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(501,View.MeasureSpec.EXACTLY));r.layout(0,0,320,501);
   List<View> vv=new ArrayList<>();collect(r,vv);EditText f=null;for(View v:vv)if(v instanceof EditText&&v.getContentDescription()!=null&&v.getContentDescription().toString().equals("Exact subject (optional)")){f=(EditText)v;break;}
   assertNotNull(f);
   require(f.getContentDescription().toString().equals("Exact subject (optional)"),"history optional subject semantic label retained");
   require(f.getText().length()==0&&vv.stream().anyMatch(v->v instanceof TextView&&((TextView)v).getText().toString().equals("All saved records")),"blank subject defaults all records");
   int avail=f.getWidth()-f.getCompoundPaddingLeft()-f.getCompoundPaddingRight();String hint=f.getHint().toString();
   visual(f.getPaint().measureText(hint)<=avail+1,"history hint '"+hint+"' px="+f.getTextSize()+" available="+avail+" measured="+f.getPaint().measureText(hint));
   if(scale>=2f&&context.contains("orbit")&&r.isAttachedToWindow()){
      Bitmap b=Bitmap.createBitmap(320,501,Bitmap.Config.ARGB_8888);r.draw(new Canvas(b));try(java.io.FileOutputStream o=new java.io.FileOutputStream("evidence/"+context+"-history.png")){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();
   }
   d.dismiss();settle(a);
 }
 void one(String theme,boolean dark,float scale)throws Exception {
   RuntimeEnvironment.setFontScale(scale);prefs().edit().putString("theme_style",theme).putBoolean("dark",dark).putInt("focus_plan_tab",0).putInt("focus_plan_day",1).commit();
   context=(fixed?System.getProperty("qa.variant","after"):"before")+"-api"+android.os.Build.VERSION.SDK_INT+"-"+theme+"-"+(dark?"night":"day")+"-"+(int)(scale*100);
   ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();settle(a);
   require(Math.abs(a.getResources().getConfiguration().fontScale-scale)<0.001,"actual configured text scale="+scale);
   go(a,"Rules");navAudit(a,scale);heading(a,"Rules.");capture(a,context+"-rules",320,533);
   View settings=need(desc(a,"Open settings"),"Settings");assertTrue(settings.performClick());settle(a);heading(a,"Settings.");capture(a,context+"-settings",320,533);
   weekly(a);capture(a,context+"-weekly",320,533);history(a,scale);
   stop(ctl);
 }
 @Test public void matched() throws Exception {
  String[] themes={"orbit","paper","koi","signal","after","pop"};
  for(int i=0;i<themes.length;i++)one(themes[i],(i%2==0)==(android.os.Build.VERSION.SDK_INT>=35),2f);
  one("orbit",false,1f);
  System.out.println("ADAPT-SUMMARY fixed="+fixed+" api="+android.os.Build.VERSION.SDK_INT+" checks="+checks+" visualIssues="+faults);
 }
}
