import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.Build;
import android.os.Looper;
import android.os.PowerManager;
import android.view.*;
import android.animation.*;
import com.shaanguard.studyfocus.*;
import kotlin.Unit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import java.lang.reflect.*;
import java.time.Duration;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w320dp-h600dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MotionResourceQA {
    int checks=0,pass=0;
    Application app(){return RuntimeEnvironment.getApplication();}
    SharedPreferences prefs(){return FocusStore.Companion.get(app()).getPrefs();}
    @Before public void isolate() throws Exception {
        // Only synthetic Robolectric DB/prefs and static caches.
        Field f=FocusStore.class.getDeclaredField("INSTANCE");f.setAccessible(true);
        Object fs=f.get(null);
        if(fs!=null){Field hp=FocusStore.class.getDeclaredField("helper");hp.setAccessible(true);((android.database.sqlite.SQLiteOpenHelper)hp.get(fs)).close();}
        f.set(null,null);
        app().deleteDatabase("focus_private.db");
        app().getSharedPreferences("focus_settings",0).edit().clear().commit();
    }
    void t(boolean ok,String label){checks++;if(ok)pass++;System.out.println("MOTION "+(ok?"PASS":"FAIL")+" api="+Build.VERSION.SDK_INT+" "+label);}
    void finish(){System.out.println("MOTION SUMMARY "+pass+"/"+checks+" api="+Build.VERSION.SDK_INT);assertEquals(checks,pass);}
    static class CountingView extends View {
        public int calls;
        CountingView(Context c){super(c);}
        @Override public ViewPropertyAnimator animate(){calls++; return super.animate();}
    }
    Object propertyAnimator(View v){return org.robolectric.util.ReflectionHelpers.getField(v,"mAnimator");}
    Object privateField(Object o,String n){return org.robolectric.util.ReflectionHelpers.getField(o,n);}
    int trackCount(NativeMotion n,String field){return ((Map<?,?>)privateField(n,field)).size();}
    NativeMotion motion(Context ctx,String style){return new NativeMotion(ctx,style,Color.CYAN);}
    void configure(String quality,boolean reduce){
       prefs().edit().putString("motion_quality",quality).putBoolean("reduce_motion",reduce).putBoolean("economy",false).commit();
       shadowOf(app().getSystemService(ActivityManager.class)).setIsLowRamDevice(false);
       shadowOf(app().getSystemService(PowerManager.class)).setIsPowerSaveMode(false);
       try{Method scale=ValueAnimator.class.getDeclaredMethod("setDurationScale",float.class);scale.setAccessible(true);scale.invoke(null,1f);}catch(Exception ignored){}
    }
    ActivityController<Activity> owner;
    CountingView visible(){
       owner=Robolectric.buildActivity(Activity.class).create().start().resume();
       Activity a=owner.get();
       CountingView v=new CountingView(a);a.setContentView(v);owner.visible().windowFocusChanged(true);
       View d=a.getWindow().getDecorView();d.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));d.layout(0,0,320,600);
       Object attach=privateField(v,"mAttachInfo");assertNotNull(attach);
       org.robolectric.util.ReflectionHelpers.setField(attach,"mWindowVisibility",View.VISIBLE);
       v.onVisibilityAggregated(true);
       return v;
    }
    @After public void close(){if(owner!=null)try{owner.pause().stop().destroy();}catch(Exception ignored){}}
    @Test public void reducedResourcesAndRestingPose(){
       configure("high",true);
       NativeMotion m=motion(app(),"orbit");
       t(!m.profile().getAnimate(),"user reduced motion disables decorative animation");
       CountingView never=new CountingView(app());
       t(propertyAnimator(never)==null,"fresh fixture owns no ViewPropertyAnimator");
       m.cancel(never);
       t(never.calls==0&&propertyAnimator(never)==null,"cancel of untouched never-animated View allocates no animator");
       CountingView hidden=new CountingView(app());
       m.animate(hidden,MotionKind.NAVIGATION,1f,17f,3f,1f,1f,0f);
       t(hidden.getTranslationX()==17f&&hidden.getTranslationY()==3f,"reduced/unattached tween immediately applies final pose");
       t(hidden.calls==0&&propertyAnimator(hidden)==null,"disabled/unattached tween does not create ViewPropertyAnimator");
       CountingView control=visible();
       m.tactile(control);
       View.OnTouchListener touch=shadowOf(control).getOnTouchListener();
       MotionEvent down=MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,5,5,0);
       MotionEvent up=MotionEvent.obtain(0,1,MotionEvent.ACTION_UP,5,5,0);
       t(!touch.onTouch(control,down)&&!touch.onTouch(control,up),"touch observer never consumes normal interaction");
       down.recycle();up.recycle();
       t(control.calls==0&&propertyAnimator(control)==null,"limit motion: pressed and released control has no animator");
       owner.get().setContentView(new View(owner.get()));
       t(!control.isAttachedToWindow()&&control.calls==0&&propertyAnimator(control)==null,"detaching untouched reduced-motion tactile control avoids hidden animator allocation");
       t(trackCount(m,"tracks")==0&&trackCount(m,"pulses")==0&&trackCount(m,"pressed")==0,"no active track/pulse/touch state after detach");
       finish();
    }
    @Test public void replacementAndPulseControls(){
       configure("high",false);
       CountingView v=visible();NativeMotion m=motion(owner.get(),"orbit");
       t(m.profile().getAnimate()&&v.isAttachedToWindow()&&v.hasWindowFocus(),"visible non-reduced positive control");
       m.animate(v,MotionKind.NAVIGATION,1f,31f,0f,1f,1f,0f);
       t(v.calls>0&&propertyAnimator(v)!=null&&trackCount(m,"tracks")==1,"normal navigation creates one owned finite animator");
       m.animate(v,MotionKind.NAVIGATION,1f,81f,0f,1f,1f,0f);
       t(trackCount(m,"tracks")==1,"replacement transition retains one track");
       m.stopAll();
       t(v.getTranslationX()==81f&&trackCount(m,"tracks")==0,"cancellation settles to latest target, not earlier animation");
       shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_000));
       t(v.getTranslationX()==81f&&trackCount(m,"tracks")==0,"old completion cannot settle stale pose after cancel");
       // Pulse-only style uses drawable animation, never a ViewPropertyAnimator.
       CountingView pulseView=new CountingView(owner.get());owner.get().setContentView(pulseView);
       pulseView.layout(0,0,160,96);
       Object at=privateField(pulseView,"mAttachInfo");org.robolectric.util.ReflectionHelpers.setField(at,"mWindowVisibility",View.VISIBLE);
       pulseView.onVisibilityAggregated(true);
       NativeMotion pulse=motion(owner.get(),"koi");
       t(pulseView.isAttachedToWindow()&&pulseView.hasWindowFocus()&&pulseView.getWidth()>0,"actual pulse view ready");
       pulse.accent(pulseView,MotionReason.PRESET);
       t(trackCount(pulse,"pulses")==1&&propertyAnimator(pulseView)==null,"pulse uses drawable animator only");
       pulse.stopAll();
       t(trackCount(pulse,"pulses")==0&&pulseView.calls==0&&propertyAnimator(pulseView)==null,"pulse-only cancellation releases overlay without allocating property animator");
       finish();
    }
    static void list(View v,List<View> out){
       out.add(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)list(g.getChildAt(i),out);}
    }
    @Test public void persistentShellAt320Reduced(){
       configure("light",true);
       prefs().edit().putString("theme_style","paper").commit();
       ActivityController<MainActivity> ctrl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);
       MainActivity a=ctrl.get();
       try{
          View root=(View)privateField(a,"shellRoot"),pill=(View)privateField(a,"navPill"),navigation=(View)privateField(a,"navigation");
          root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));root.layout(0,0,320,600);
          Object at=privateField(root,"mAttachInfo");org.robolectric.util.ReflectionHelpers.setField(at,"mWindowVisibility",View.VISIBLE);
          List<View> pageViews=new ArrayList<>();list((View)privateField(a,"displayed"),pageViews);
          Set<View> candidates=Collections.newSetFromMap(new IdentityHashMap<>());
          for(View v:pageViews)if(propertyAnimator(v)==null)candidates.add(v);
          t(propertyAnimator(pill)==null,"initial persistent nav pill has no reduced-motion property animator");
          for(String tab:new String[]{"focus","plan","insights","rules","today","settings","today"})a.navigate(tab);
          root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));root.layout(0,0,320,600);
          t(root==privateField(a,"shellRoot")&&pill==privateField(a,"navPill")&&navigation==privateField(a,"navigation"),"seven navigations preserve actual shell/pill/navigation identity at 320dp");
          t(propertyAnimator(pill)==null,"nav pill never creates property animator while reduced motion snaps");
          int idleAllocated=0;for(View v:candidates)if(!v.isAttachedToWindow()&&propertyAnimator(v)!=null)idleAllocated++;
          t(idleAllocated==0,"detached prior page's previously animator-free Views: "+idleAllocated+" allocated unwanted property animators after reduced-motion detach");
          t(trackCount(a.getUi().getMotion(),"tracks")==0&&trackCount(a.getUi().getMotion(),"pulses")==0,"no retained animation tracks during repeated reduced-motion pages");
       }finally{ctrl.pause().stop().destroy();}
       finish();
    }
}
