import android.app.Application;
import android.app.Activity;
import android.app.ActivityManager;
import android.widget.FrameLayout;
import android.view.View;
import android.graphics.BitmapFactory;
import org.robolectric.android.controller.ActivityController;
import android.content.*;
import android.graphics.Bitmap;
import android.os.*;
import android.util.LruCache;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import java.lang.reflect.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w320dp-h600dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SceneCompletionQA {
    @Test public void cancelledReadyBacklog() throws Exception{
       Application a=RuntimeEnvironment.getApplication();
       FocusStore.Companion.get(a).getPrefs().edit().putString("theme_style","paper").putString("motion_quality","light").commit();
       UiKit ui=new UiKit(a,false,"paper");
       SceneCache cache=SceneCache.INSTANCE;
       Object lock=field(cache,"lock");
       SceneDecodeQueue<?> queue=(SceneDecodeQueue<?>)field(cache,"queue");
       LruCache<?,?> bitmaps=(LruCache<?,?>)field(cache,"cache");
       shadowOf(Looper.getMainLooper()).idle();
       awaitIdle(cache,lock);
       // A test-only burst models repeated page rebuild/cancel/trim while the
       // main Looper does not yet deliver decode results. Decode uses the actual
       // original project WebP and subsampled native Bitmap path.
       int burst=40;
       for(int i=0;i<burst;i++){
           cache.trim();
           SkinScene v=new SkinScene(a,ui,80,false);
           assertTrue("explicit synthetic target",cache.load(a,"paper_day",4,v,i+1L));
           awaitIdle(cache,lock);
           cache.cancel(v); // same method called at a real page/surface detach.
       }
       cache.trim();
       synchronized(lock){
           System.out.println("SCENE-QUEUE current keys="+queue.keyCount()+" targets="+queue.targetCount()+" cache bytes="+bitmaps.size());
       }
       StringBuilder info=new StringBuilder();Looper.getMainLooper().dump(x->info.append(x).append('\n'),"");
       String[] lines=info.toString().split("\n");
       int pending=0;for(String line:lines)if(line.contains("SceneCache"))pending++;
       System.out.println("SCENE pending actual looper callbacks with SceneCache label="+pending);
       System.out.println(info.substring(0,Math.min(info.length(),1000)));
       // Read only synthetic framework MessageQueue in this JVM, not a physical
       // device, to identify captured completion Bitmap references.
       MessageQueue q=Looper.getMainLooper().getQueue();
       Message msg=(Message)org.robolectric.util.ReflectionHelpers.getField(q,"mMessages");
       int callbacks=0,held=0;long bitmapBytes=0;
       Set<Message> visited=Collections.newSetFromMap(new IdentityHashMap<>());
       while(msg!=null&&visited.add(msg)){
           Runnable run=msg.getCallback();
           if(run!=null&&run.getClass().getName().contains("SceneCache")){
              callbacks++;
              for(Field f:run.getClass().getDeclaredFields())if(Bitmap.class.isAssignableFrom(f.getType())){
                  f.setAccessible(true);Bitmap b=(Bitmap)f.get(run);
                  if(b!=null){held++;bitmapBytes+=b.getAllocationByteCount();}
              }
           }
           msg=(Message)org.robolectric.util.ReflectionHelpers.getField(msg,"next");
       }
       System.out.println("SCENE actual queued callbacks="+callbacks+" direct bitmap fields="+held+" logical allocation bytes="+bitmapBytes);
       // Looper dumps may include shadow formatting; the actual queue fields are
       // a separate positive/stale-retention observation.
       boolean cleared=Math.max(callbacks,pending)==0&&held==0;
       try {
           Object ready=field(cache,"ready");
           cleared&=((Map<?,?>)ready).isEmpty();
       }catch(RuntimeException noReadyField){/* baseline has no ready map */}
       shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
       synchronized(lock){assertEquals(0,queue.keyCount());assertEquals(0,queue.targetCount());}
       assertTrue("cancelled completions release all queued bitmap work (actual queued "+callbacks+"; dump "+pending+")",cleared);
    }

    int pendingSceneCallbacks(){
       StringBuilder dump=new StringBuilder();Looper.getMainLooper().dump(x->dump.append(x).append('\n'),"");
       int count=0;for(String line:dump.toString().split("\n"))if(line.contains("SceneCache"))count++;
       return count;
    }
    void visible(View v){
       assertTrue("fixture scene attached",v.isAttachedToWindow());
       Object info=field(v,"mAttachInfo");org.robolectric.util.ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
       v.onVisibilityAggregated(true);
    }
    Bitmap picture(SkinScene scene){return (Bitmap)field(scene,"picture");}
    @Test public void sameKeyCurrentThemeAndTrimDelivery() throws Exception {
       Application app=RuntimeEnvironment.getApplication();
       SharedPreferences prefs=FocusStore.Companion.get(app).getPrefs();
       prefs.edit().putString("motion_quality","light").putBoolean("economy",false).commit();
       shadowOf(app.getSystemService(ActivityManager.class)).setIsLowRamDevice(false);
       shadowOf(app.getSystemService(PowerManager.class)).setIsPowerSaveMode(false);
       SceneCache cache=SceneCache.INSTANCE;Object lock=field(cache,"lock");
       SceneDecodeQueue<?> queue=(SceneDecodeQueue<?>)field(cache,"queue");
       LruCache<?,?> bitmaps=(LruCache<?,?>)field(cache,"cache");
       shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);cache.trim();
       ActivityController<Activity> ctrl=Robolectric.buildActivity(Activity.class).create().start().resume();
       Activity a=ctrl.get();FrameLayout root=new FrameLayout(a);
       a.setContentView(root);ctrl.visible().windowFocusChanged(true);
       Object info=field(root,"mAttachInfo");org.robolectric.util.ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
       try {
           UiKit paper=new UiKit(a,false,"paper");
           SkinScene cancelled=new SkinScene(a,paper,80,false),
             first=new SkinScene(a,paper,80,false),second=new SkinScene(a,paper,80,false);
           for(SkinScene scene:new SkinScene[]{cancelled,first,second}){
               root.addView(scene,new FrameLayout.LayoutParams(320,80));scene.layout(0,0,320,80);visible(scene);
           }
           awaitIdle(cache,lock);
           // Retire one target after decode but before main delivery, while same-key
           // siblings remain eligible. The ready batch must not discard their work.
           cancelled.setVisibility(View.GONE);cancelled.onVisibilityAggregated(false);
           root.removeView(cancelled);
           cache.trim(); // visible targets still need existing result.
           assertTrue("coalesced scene callbacks bounded while two same-key targets wait",pendingSceneCallbacks()<=1);
           shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
           Bitmap b1=picture(first),b2=picture(second);
           assertNull("canceled old generation never installs",picture(cancelled));
           assertNotNull("newer same-key visible sibling still delivered",b1);
           assertSame("same immutable decoded asset shared among current targets",b1,b2);
           assertEquals("light medium art sample=4",180,b1.getWidth());
           assertTrue("trim does not recycle currently displayed shared Bitmap",!b1.isRecycled());
           synchronized(lock){assertEquals("no active targets after full delivery",0,queue.targetCount());assertEquals("all completed keys released",0,queue.keyCount());assertEquals("background trim stayed in effect across ready callback",0,bitmaps.size());}
           System.out.println("SCENE PASS api="+Build.VERSION.SDK_INT+" two live fanout siblings share sample4; canceled sibling untouched; trim retained no cache");

           // A cancel before/during decode, then a distinct current theme+quality.
           SkinScene obsolete=new SkinScene(a,paper,80,false);
           cache.load(a,"paper_day",4,obsolete,99L);cache.cancel(obsolete);
           awaitIdle(cache,lock);
           root.removeView(first);root.removeView(second);cache.trim();
           assertNull("detaching first shared art releases its View reference",picture(first));
           assertNull("detaching second shared art releases its View reference",picture(second));
           assertFalse("shared bitmap not forcibly recycled while other holders might exist",b1.isRecycled());

           prefs.edit().putString("motion_quality","high").commit();
           UiKit koi=new UiKit(a,true,"koi");
           SkinScene latest=new SkinScene(a,koi,180,false);
           root.addView(latest,new FrameLayout.LayoutParams(320,180));latest.layout(0,0,320,180);visible(latest);
           awaitIdle(cache,lock);cache.trim();
           shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
           Bitmap high=picture(latest);assertNotNull("latest visible theme delivered after old cancellation/trim",high);
           assertEquals("high quality latest request correct sample1",720,high.getWidth());
           Bitmap expected;
           try(java.io.InputStream input=a.getAssets().open("scenes/koi_night.webp")){expected=BitmapFactory.decodeStream(input);}
           assertNotNull(expected);
           for(int[] v:new int[][]{{10,10},{120,210},{359,195},{703,380}})assertEquals("actual newest theme color",expected.getPixel(v[0],v[1]),high.getPixel(v[0],v[1]));
           assertNull("obsolete detached generation untouched",picture(obsolete));
           synchronized(lock){assertEquals(0,queue.keyCount());assertEquals(0,queue.targetCount());}
           System.out.println("SCENE PASS api="+Build.VERSION.SDK_INT+" current Koi night sample1 delivered after canceled work/trim; no worker starvation");
       }finally{ctrl.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idle();}
    }

    @Test public void awaitingDeliveryStillConsumesKeyCapacity() throws Exception {
       Application a=RuntimeEnvironment.getApplication();
       UiKit ui=new UiKit(a,false,"paper");
       SceneCache cache=SceneCache.INSTANCE;Object lock=field(cache,"lock");
       SceneDecodeQueue<?> q=(SceneDecodeQueue<?>)field(cache,"queue");
       shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);cache.trim();
       List<SkinScene> keep=new ArrayList<>();
       String[] files={"paper_day","koi_night","signal_day"};
       int[] samples={1,2,4};
       boolean heldCapacity;int callbacks,keys,targets,readyKeys;
       try {
           for(int i=0;i<40;i++){
               cache.trim();
               SkinScene v=new SkinScene(a,ui,80,false);keep.add(v);
               // 9 distinct immutable file/sample pairs, 40 live weak targets. The
               // synthetic main Looper deliberately withholds deliveries.
               int j=i%9;
               assertTrue(cache.load(a,files[j/3],samples[j%3],v,100L+i));
               awaitIdle(cache,lock);
           }
           callbacks=pendingSceneCallbacks();
           synchronized(lock){
               keys=q.keyCount();targets=q.targetCount();
               try{readyKeys=((Map<?,?>)field(cache,"ready")).size();}catch(RuntimeException absent){readyKeys=-1;}
           }
           heldCapacity=callbacks<=1&&keys==9&&targets==40&&readyKeys==9;
           System.out.println("SCENE awaiting-delivery shared keys="+keys+" targets="+targets+" ready keys="+readyKeys+" main callbacks="+callbacks);
       }finally{
           for(SkinScene v:keep)cache.cancel(v);
           cache.trim();shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
       }
       assertTrue("ready completion retains existing key capacity and one coalesced callback",heldCapacity);
       synchronized(lock){assertEquals(0,q.keyCount());assertEquals(0,q.targetCount());}
    }

    @Test public void exactKeyAndPerKeyCapacityVisibleBoundary() throws Exception {
       Application app=RuntimeEnvironment.getApplication();
       FocusStore.Companion.get(app).getPrefs().edit().putString("motion_quality","light").putBoolean("economy",false).commit();
       SceneCache cache=SceneCache.INSTANCE;Object lock=field(cache,"lock");
       SceneDecodeQueue<?> q=(SceneDecodeQueue<?>)field(cache,"queue");
       shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);cache.trim();
       ActivityController<Activity> ctrl=Robolectric.buildActivity(Activity.class).create().start().resume();
       Activity a=ctrl.get();FrameLayout root=new FrameLayout(a);
       a.setContentView(root);ctrl.visible().windowFocusChanged(true);
       Object info=field(root,"mAttachInfo");org.robolectric.util.ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
       UiKit paper=new UiKit(a,false,"paper"),pop=new UiKit(a,true,"pop");
       List<SkinScene> keep=new ArrayList<>();
       String[] families={"paper","koi","signal","after","pop"};
       String[] appearances={"day","night"};int[] samples={1,2,4};
       try {
           // All 30 valid file/sample combinations are the complete input domain.
           // Keep 29 real decoded results pending with a paused main Looper and
           // the LRU cache trimmed, so a new visible scene needs the last key.
           for(String family:families)for(String ap:appearances)for(int sample:samples){
               if(family.equals("pop")&&ap.equals("night")&&sample==4)continue;
               cache.trim();SkinScene dummy=new SkinScene(a,paper,80,false);keep.add(dummy);
               assertTrue(cache.load(a,family+"_"+ap,sample,dummy,500L+keep.size()));
               awaitIdle(cache,lock);
           }
           cache.trim();
           synchronized(lock){assertEquals("29 out of 30 supported distinct keys awaiting delivery",29,q.keyCount());}
           SkinScene thirtieth=new SkinScene(a,pop,56,false);
           root.addView(thirtieth,new FrameLayout.LayoutParams(320,56));thirtieth.layout(0,0,320,56);visible(thirtieth);
           awaitIdle(cache,lock);cache.trim();
           synchronized(lock){
               assertEquals("final supported different visible key accepted",30,q.keyCount());
               assertEquals(30,((Map<?,?>)field(cache,"ready")).size());
               assertEquals(30,q.targetCount());
           }
           // An additional visible target asks the already present last key.
           // It must join the ready job even though the distinct-key cap and
           // the LRU's zero-size state cannot admit another separate job.
           SkinScene sibling=new SkinScene(a,pop,56,false);
           root.addView(sibling,new FrameLayout.LayoutParams(320,56));sibling.layout(0,0,320,56);visible(sibling);
           awaitIdle(cache,lock);
           assertFalse("unsupported 31st name rejected",cache.load(a,"other_day",4,sibling,600L));
           assertFalse("unsupported sample rejected",cache.load(a,"pop_night",8,sibling,601L));
           synchronized(lock){
               assertEquals("no extra distinct key overflow",30,q.keyCount());
               assertEquals("same-key target joins ready job despite key cap",31,q.targetCount());
           }
           assertEquals(1,pendingSceneCallbacks());
           shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
           assertNotNull("last distinct visible request not lost",picture(thirtieth));
           assertSame("full-key-cap visible same-key sibling delivered",picture(thirtieth),picture(sibling));
           assertEquals(180,picture(thirtieth).getWidth());
           synchronized(lock){assertEquals(0,q.keyCount());assertEquals(0,q.targetCount());}
           root.removeView(thirtieth);root.removeView(sibling);
           for(SkinScene dummy:keep)cache.cancel(dummy);
           keep.clear();cache.trim();

           // The original cap of 32 live weak targets per key still applies.
           // Synthetic detached views occupy every slot until delivery. A
           // 33rd visible target cannot add a slot; no retry loop is introduced.
           for(int i=0;i<32;i++){
               cache.trim();SkinScene dummy=new SkinScene(a,pop,56,false);keep.add(dummy);
               assertTrue(cache.load(a,"pop_night",4,dummy,700L+i));
               awaitIdle(cache,lock);
           }
           cache.trim();
           synchronized(lock){assertEquals(1,q.keyCount());assertEquals(32,q.targetCount());}
           SkinScene current=new SkinScene(a,pop,56,false);
           root.addView(current,new FrameLayout.LayoutParams(320,56));current.layout(0,0,320,56);visible(current);
           assertNull("saturated artificial per-key case falls back without overflow",picture(current));
           assertFalse("failed offer clears pending, ordinary visibility event can retry",((Boolean)field(current,"pending")));
           synchronized(lock){assertEquals(1,q.keyCount());assertEquals(32,q.targetCount());}
           shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
           synchronized(lock){assertEquals(0,q.keyCount());assertEquals(0,q.targetCount());}
           // No automatic retry or extra work after saturation; preserve the
           // existing placeholder until an actual visibility event retries.
           assertNull("no hidden retry/poll after saturated offer",picture(current));
           assertEquals(0,pendingSceneCallbacks());
           current.setVisibility(View.GONE);current.onVisibilityAggregated(false);
           current.setVisibility(View.VISIBLE);visible(current);
           awaitIdle(cache,lock);
           shadowOf(Looper.getMainLooper()).idle();awaitIdle(cache,lock);
           assertNotNull("ordinary visibility re-entry retries successfully",picture(current));
           assertEquals(180,picture(current).getWidth());
           synchronized(lock){assertEquals(0,q.keyCount());assertEquals(0,q.targetCount());}
           System.out.println("SCENE CAPACITY api="+Build.VERSION.SDK_INT+" 29→30 visible last key delivered; same-key at full cap delivered; no overflow; forced 33rd same-key offer waits for visibility reentry and then delivers");
       }finally{
           for(SkinScene dummy:keep)cache.cancel(dummy);
           ctrl.pause().stop().destroy();cache.trim();shadowOf(Looper.getMainLooper()).idle();
           awaitIdle(cache,lock);
       }
    }
    Object field(Object owner,String n){return org.robolectric.util.ReflectionHelpers.getField(owner,n);}
    void awaitIdle(SceneCache cache,Object lock)throws Exception{
       long end=System.nanoTime()+8_000_000_000L;
       while(System.nanoTime()<end){
           synchronized(lock){if(!((Boolean)field(cache,"draining")))return;}
           Thread.sleep(4);
       }
       fail("synthetic wait for actual background decode completion");
    }
}
