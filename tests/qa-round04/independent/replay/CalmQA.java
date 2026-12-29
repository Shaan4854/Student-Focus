import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import java.util.*;
import java.io.*;
import java.time.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CalmQA {
 static boolean before=Boolean.getBoolean("qa.before");
 Application app(){return RuntimeEnvironment.getApplication();}
 SharedPreferences prefs(){return app().getSharedPreferences("focus_settings",0);}
 String visibleText(View v){return v instanceof TextView ? ((TextView)v).getText().toString():"";}
 void collect(View v,List<View> items){if(v.getVisibility()!=View.VISIBLE)return; items.add(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),items);}}
 List<View> all(MainActivity a){List<View> found=new ArrayList<>();collect(a.getWindow().getDecorView(),found);return found;}
 View text(MainActivity a,String needle){for(View v:all(a)) if(visibleText(v).equals(needle)) return v;return null;}
 View prefix(MainActivity a,String needle){for(View v:all(a)) if(visibleText(v).startsWith(needle)) return v;return null;}
 View desc(MainActivity a,String name){for(View v:all(a))if(name.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;return null;}
 View need(View v,String label){assertNotNull(label,v);return v;}
 void layout(MainActivity a,int w,int h){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();View dec=a.getWindow().getDecorView();dec.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));dec.layout(0,0,w,h);}
 void stop(ActivityController<MainActivity> c){c.pause().stop().destroy();}
 void capture(MainActivity a,String name,int w,int h)throws Exception {View dec=a.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(b);dec.draw(canvas);File out=new File("evidence/"+name+".png");try(FileOutputStream stream=new FileOutputStream(out)){b.compress(Bitmap.CompressFormat.PNG,100,stream);}b.recycle();}
 @Test public void matrix()throws Exception{
 for(int sc: new int[]{1,2}){RuntimeEnvironment.setFontScale(sc);
 for(String theme:new String[]{"orbit","paper","koi","signal","after","pop"})for(boolean dark:new boolean[]{false,true}){
 prefs().edit().putString("theme_style",theme).putBoolean("dark",dark).commit();
 ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctrl.get();
 int w=360,h=600;layout(a,w,h);View p=before?prefix(a,"Start 25 min"):text(a,"Start session");need(p,"primary "+theme);
 Rect full=new Rect();boolean vis=p.getGlobalVisibleRect(full);int links=0;StringBuilder readout=new StringBuilder();for(View v:all(a)){if(!visibleText(v).isEmpty()){readout.append(visibleText(v)).append("~");if(v.isClickable()) links++;}}
 String id=(before?"before":"after")+"-"+theme+"-"+(dark?"night":"day")+"-font"+sc;System.out.println("QA-MATRIX "+id+" "+a.getResources().getConfiguration().fontScale+" CTA bounds "+full.toShortString()+" height="+p.getHeight()+" fullVisible="+(vis &&full.height()==p.getHeight())+" clickableLabels="+links);
 if(sc==1||theme.equals("paper"))capture(a,id,w,h);
 if(!before){assertTrue(id+" Start fully visible",vis&&full.height()==p.getHeight()&&full.height()>=48);need(text(a,"Edit timer"),"edit");need(prefix(a,"Subject ·"),"subject");assertNull(prefix(a,"Repeat last"));assertNull(text(a,"Exam countdown"));assertNull(text(a,"Study history"));assertNotNull(prefix(a,"Protection ·"));assertTrue(readout.toString().contains("25 min"));}
 stop(ctrl);
 }}
 }
}
