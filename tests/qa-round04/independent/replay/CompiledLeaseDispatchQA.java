import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.accessibility.*;
import com.shaanguard.studyfocus.GuardService;
import com.shaanguard.studyfocus.FocusStore;
import com.shaanguard.studyfocus.Rule;
import org.junit.Test;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.android.controller.ServiceController;
import static org.junit.Assert.*;import static org.robolectric.Shadows.shadowOf;
import java.lang.reflect.*;import java.util.*;
/** Actual compiled event dispatch over an unbound simulated service. A live recovery lease is
 * preseeded in this isolated JVM fixture. No service permission, overlay, or real app use. */
@RunWith(RobolectricTestRunner.class) @Config(sdk={30,35})
public class CompiledLeaseDispatchQA {
 static String target="com.android.chrome";
 static Field fld(String key)throws Exception{Field f=GuardService.class.getDeclaredField(key);f.setAccessible(true);return f;}
 static void put(GuardService s,String key,Object v)throws Exception{fld(key).set(s,v);}
 static Object get(GuardService s,String key)throws Exception{return fld(key).get(s);}
 static void check(boolean ok,String text){assertTrue(text,ok);System.out.println("COMPILED-LEASE PASS API"+Build.VERSION.SDK_INT+" "+text);}
 void fixture(int kind) throws Exception {
   ServiceController<GuardService> ctrl=Robolectric.buildService(GuardService.class).create();
   GuardService s=ctrl.get();
   try{
     Application app=RuntimeEnvironment.getApplication();
     // Synthetic ordinary package metadata; no real install or Android permission is granted.
     PackageInfo pi=new PackageInfo();pi.packageName=target;pi.applicationInfo=new ApplicationInfo();pi.applicationInfo.packageName=target;pi.applicationInfo.enabled=true;pi.applicationInfo.uid=12050;
     shadowOf(app.getPackageManager()).installPackage(pi);
     shadowOf(s.getSystemService(PowerManager.class)).setIsInteractive(true);
     FocusStore.Companion.get(app).getPrefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
     put(null,"connected",true);put(null,"current",s);
     Rule rule=new Rule(16,target,"Synthetic", "WEB_DENY",30,10,0,0,127,true,false,"test.example");
     put(s,"byPkg",Collections.singletonMap(target,Collections.singletonList(rule)));
     put(s,"granularListening",true);put(s,"subscriptionKnown",true);put(s,"observed",null);
     long deadline=SystemClock.elapsedRealtime()+800;
     put(s,"recoveryTarget",target);put(s,"recoverySignalDeadline",deadline);
     Method allowed=GuardService.class.getDeclaredMethod("allowed");allowed.setAccessible(true);
     Method interactive=GuardService.class.getDeclaredMethod("interactive");interactive.setAccessible(true);
     check(Boolean.TRUE.equals(allowed.invoke(s))&&Boolean.TRUE.equals(interactive.invoke(s)),"fixture policy and interactive predicates established");
     check(s.getRootInActiveWindow()==null,"actual Android-framework simulation has unknown active root");
     AccessibilityEvent e=AccessibilityEvent.obtain(kind);
     // An unrelated BASE cue is not a known departure when active root cannot be proven.
     e.setPackageName("android");s.onAccessibilityEvent(e);
     boolean retained=target.equals(get(s,"recoveryTarget"))&&Long.valueOf(deadline).equals(get(s,"recoverySignalDeadline"));
     System.out.println("COMPILED-LEASE OBSERVED API"+Build.VERSION.SDK_INT+" kind="+kind+" retained="+retained);
     assertEquals("lease retains original half-open deadline only if expected by tested revision",Boolean.parseBoolean(System.getProperty("qa.lease.retained","true")),retained);
     check(get(s,"observed")==null&&get(s,"view")==null,"inconclusive BASE never establishes a live overlay or selected foreground");
     if(retained){
       AccessibilityEvent content=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);content.setPackageName(target);s.onAccessibilityEvent(content);
       check(get(s,"recoveryTarget")==null&&get(s,"recovery")==null&&get(s,"view")==null&&get(s,"observed")==null,"leased target cue with unknown window consumes lease and establishes neither overlay nor renewed retry");
     }
   }finally{put(null,"connected",false);put(null,"current",null);ctrl.destroy();}
 }
 @Test public void unrelatedActivityWindow() throws Exception{fixture(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);}
 @Test public void unrelatedWindowListChange() throws Exception{fixture(AccessibilityEvent.TYPE_WINDOWS_CHANGED);}
}
