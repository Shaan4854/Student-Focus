import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.*; import android.content.*; import android.content.pm.*;
import android.graphics.Rect; import android.view.*; import android.widget.*;
import com.shaanguard.studyfocus.*; import java.lang.reflect.Field; import java.util.concurrent.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*; import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "en-rUS-w360dp-h640dp-port-mdpi", shadows = {WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PickerViewportJourney {
 final WindowReturnQA f=new WindowReturnQA(); ActivityController<MainActivity> ac; MainActivity a;
 ListView list; EditText search; AlertDialog picker; View root; String prefix="org.example.picker";
 static final String NAME="Field notebook for international science and engineering students";
 void idle() throws Exception { f.idle(); f.flush(); f.flush(); }
 void click(View v) throws Exception {assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();}
 <T extends View> T first(View v, Class<T> c){if(c.isInstance(v))return c.cast(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){T x=first(g.getChildAt(i),c);if(x!=null)return x;}}return null;}
 void prepare(float scale)throws Exception{
  RuntimeEnvironment.setFontScale(scale); f.setup(); f.store.clearRules(); idle(); PackageManager pm=f.svc.getPackageManager();
  for(int i=0;i<12;i++){String pkg=prefix+String.format(java.util.Locale.ROOT,"%02d",i);
   f.install(pkg,16050+i); ResolveInfo ri=new ResolveInfo();ri.activityInfo=new ActivityInfo();ri.activityInfo.packageName=pkg;ri.activityInfo.name=pkg+".Main";ri.activityInfo.applicationInfo=pm.getApplicationInfo(pkg,0);ri.nonLocalizedLabel=NAME+" "+String.format(java.util.Locale.ROOT,"%02d",i);
   shadowOf(pm).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),ri);}
  ac=Robolectric.buildActivity(MainActivity.class,new Intent(f.svc,MainActivity.class).putExtra("tab","rules")).setup().visible().windowFocusChanged(true);a=ac.get();idle();
  assertEquals(scale,a.getResources().getConfiguration().fontScale,0.001f);
  click(f.find(a.getWindow().getDecorView(),"Pause before opening")); picker=ShadowAlertDialog.getLatestAlertDialog();assertTrue(picker.isShowing());
  Field jobs=MainActivity.class.getDeclaredField("workers");jobs.setAccessible(true);((ExecutorService)jobs.get(a)).submit(()->{}).get(10,TimeUnit.SECONDS);idle();
  root=picker.getWindow().getDecorView();list=first(root,ListView.class);search=first(root,EditText.class);
  assertNotNull(list);assertNotNull(search);search.setText(prefix);idle();assertEquals(12,list.getCount());
 }
 @After public void end(){try{if(ac!=null)ac.pause().stop().destroy();}finally{if(f.svc!=null)f.end();RuntimeEnvironment.setFontScale(1f);}}
 void layout(int w,int h){root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);}
 void check(int w,int h,float scale)throws Exception{
  RuntimeEnvironment.setQualifiers("en-rUS-w"+w+"dp-h"+h+"dp-"+(w>h?"land":"port")+"-mdpi"); prepare(scale);layout(w,h);
  for(int n=0;n<512 && list.canScrollVertically(1);n++)list.scrollListBy(Math.max(1,list.getHeight()/2));
  assertFalse("native list actually reached its terminal scroll position",list.canScrollVertically(1));layout(w,h);
  Rect visible=new Rect(),button=new Rect();boolean lv=list.getLocalVisibleRect(visible),bv=picker.getButton(-2).getGlobalVisibleRect(button);
  System.out.println("actual visible list="+lv+" "+visible+" cancel="+bv+" "+button+" first="+list.getFirstVisiblePosition()+" last="+list.getLastVisiblePosition());
  assertTrue("list reachable",lv);assertTrue("Cancel reachable",bv);
  View last=list.getChildAt(11-list.getFirstVisiblePosition());assertNotNull("final row was laid out",last);
  int[] l=new int[2];list.getLocationOnScreen(l);int[] e=new int[2];root.getLocationOnScreen(e);
  int available=Math.max(0,Math.min(visible.bottom,button.top-l[1]));
  System.out.printf("picker W=%d H=%d font=%.1f listH=%d clip=%d beforeCancel=%d finalRow=%d..%d window=%d,%d%n",w,h,scale,list.getHeight(),visible.bottom,available,last.getTop(),last.getBottom(),e[0],e[1]);
  assertTrue("at least one 48dp selection target", available>=48);
  assertTrue("entire list viewport must be reachable above Cancel: actual="+list.getHeight()+" usable="+available,list.getHeight()<=available+1);
  assertTrue("at least 48dp of final app row exposed",Math.min(last.getBottom(),available)-Math.max(last.getTop(),visible.top)>=48);
  float x=list.getWidth()/2f, y=(Math.max(visible.top,last.getTop())+Math.min(available,last.getBottom()))/2f;
  assertEquals("the visible touch coordinate resolves to the intended app",11,list.pointToPosition((int)x,(int)y));
  long t=android.os.SystemClock.uptimeMillis();
  for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
   MotionEvent ev=MotionEvent.obtain(t,t+(action==MotionEvent.ACTION_UP?30:0),action,x,y,0);
   try{assertTrue("dispatch tap on actual list",list.dispatchTouchEvent(ev));}finally{ev.recycle();}
  }
  f.advance(400);idle();
  AlertDialog editor=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(picker,editor);assertTrue(editor.isShowing());assertNotNull(f.find(editor.getWindow().getDecorView(),prefix+"11"));assertTrue(f.store.rules().isEmpty());
  editor.dismiss();idle();assertTrue(f.store.rules().isEmpty());
 }
 @Test public void noMatchAndVoluntaryCancel()throws Exception{
  prepare(2f);search.setText("no.match.example");idle();layout(320,480);
  assertEquals(0,list.getCount());assertNotNull(f.find(root,"No selectable apps match. System tools are excluded."));
  assertTrue(picker.getButton(-2).performClick());idle();assertFalse(picker.isShowing());assertTrue(f.store.rules().isEmpty());
 }
 @Test public void compactDouble()throws Exception{check(320,440,2f);}
 @Test public void shortLandscape()throws Exception{check(580,320,1f);}
 @Test public void mediumDouble()throws Exception{check(360,520,2f);}
 @Test public void spaciousNormal()throws Exception{check(390,720,1f);}
}
