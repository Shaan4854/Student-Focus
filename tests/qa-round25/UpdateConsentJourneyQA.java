import android.app.*;import android.content.*;import android.os.*;import android.view.*;import android.widget.*;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;import org.robolectric.shadows.*;
import javax.net.ssl.HttpsURLConnection;import java.net.*;import java.io.*;import java.util.concurrent.*;
import java.security.cert.Certificate;import static org.junit.Assert.*;

/** Offline simulated transport at the URL connection boundary. Real updater worker, parse, main queue and Settings UI. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class UpdateConsentJourneyQA {
 static final String REPO="Shaan4854/Student-Focus", ORIGINAL="com.shaanguard.studyfocus", PREVIEW=ORIGINAL+".themes";
 static final String TAG="v0.4.6",PAGE="https://github.com/"+REPO+"/releases/tag/"+TAG;
 static final class Gate{
  final CountDownLatch entered=new CountDownLatch(1), release=new CountDownLatch(1);
  volatile int status=200,opens,disconnected;volatile String body,endpoint,method,accept;volatile boolean redirects;volatile Thread worker;
 }
 static volatile Gate wire;
 @BeforeClass public static void installInMemoryTransport(){URL.setURLStreamHandlerFactory(protocol->{
  if(!"https".equals(protocol))return null;
  return new URLStreamHandler(){protected URLConnection openConnection(URL u)throws IOException{
   if(!u.getHost().equals("api.github.com") || !u.getPath().startsWith("/repos/"+REPO+"/releases"))throw new IOException("Unexpected URL rejected by offline fixture");
   Gate g=wire;if(g==null)throw new IOException("No fixture configured");g.worker=Thread.currentThread();g.opens++;g.endpoint=u.toString();
   return new HttpsURLConnection(u){
    public void connect(){} public boolean usingProxy(){return false;}
    public void disconnect(){g.disconnected++;}
    public String getCipherSuite(){return null;}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    public int getResponseCode()throws IOException{g.method=getRequestMethod();g.accept=getRequestProperty("Accept");g.redirects=getInstanceFollowRedirects();g.entered.countDown();try{if(!g.release.await(10,TimeUnit.SECONDS))throw new IOException("Fixture timeout");}catch(InterruptedException e){throw new IOException(e);}return g.status;}
    public int getContentLength(){return g.body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;}
    public InputStream getInputStream(){return new ByteArrayInputStream(g.body.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
   };
  }};
 });}
 Application app;MainActivity a;ActivityController<MainActivity> ctl;SharedPreferences prefs;
 String pkg;Switch toggle;boolean closed;
 @Before public void setup()throws Exception{
  app=RuntimeEnvironment.getApplication();pkg=app.getPackageName();assertTrue(pkg,pkg.equals(ORIGINAL)||pkg.equals(PREVIEW));assertEquals("0.4.5",app.getPackageManager().getPackageInfo(pkg,0).versionName);
  assertEquals(System.getProperty("timer.qa.locale","en-rUS").substring(0,2),app.getResources().getConfiguration().getLocales().get(0).getLanguage());
  wire=new Gate();wire.body=release(pkg,true);
  prefs=FocusStore.Companion.get(app).getPrefs();prefs.edit().clear().commit();
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();
  a.navigate("settings");idle();toggle=(Switch)find(root(),"Automatic update checks");assertNotNull("accessibility-labelled updater toggle",toggle);assertFalse(toggle.isChecked());
 }
 String release(String assetTrack,boolean shapeFromThisTrack){
  String name=(assetTrack.equals(ORIGINAL)?"Student-Focus-"+TAG+".apk":"Student-Focus-Themes-"+TAG+"-preview.apk");
  String row="{\"tag_name\":\""+TAG+"\",\"draft\":false,\"prerelease\":false,\"html_url\":\""+PAGE+"\",\"assets\":[{\"state\":\"uploaded\",\"size\":1024,\"name\":\""+name+"\",\"browser_download_url\":\"https://github.com/"+REPO+"/releases/download/"+TAG+"/"+name+"\"}]}";
  return shapeFromThisTrack&&pkg.equals(PREVIEW)?"["+row+"]":row;
 }
 @After public void tear()throws Exception{wire.release.countDown();if(wire.worker!=null)wire.worker.join(2000);idle();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();if(d!=null&&d.isShowing())d.dismiss();if(!closed)ctl.pause().stop().destroy();wire=null;}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 View root(){return a.getWindow().getDecorView();}
 View find(View v,String t){if(t.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()) || v instanceof TextView&&t.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),t);if(x!=null)return x;}}return null;}
 void tap(View v){assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());v.performClick();}
 AlertDialog dialog(String title){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull("dialog "+title,d);assertTrue("showing "+title,d.isShowing());assertNotNull("visible title: "+title,find(d.getWindow().getDecorView(),title));return d;}
 void none(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue("stale result must not show a dialog",d==null||!d.isShowing());}
 void enable(){tap(toggle);idle();AlertDialog d=dialog("Enable optional update checks?");tap(d.getButton(-1));idle();assertTrue(prefs.getBoolean("updates_on_open",false));assertEquals(0,wire.opens);}
 void startAutomatic()throws Exception{enable();ctl.pause().resume();assertTrue("automatic transport reached",wire.entered.await(4,TimeUnit.SECONDS));}
 void manual()throws Exception{tap(find(root(),"Check for updates"));assertTrue("manual transport reached",wire.entered.await(4,TimeUnit.SECONDS));}
 void complete()throws Exception{wire.release.countDown();wire.worker.join(4000);assertFalse("worker completed before delivering callback",wire.worker.isAlive());assertEquals(1,wire.disconnected);}
 void browserNotOpened(){assertNull("no browser or installer without click",Shadows.shadowOf(app).getNextStartedActivity());}
 @Test public void optionalCheckDefaultsOffAndCancelCreatesNoRequest(){tap(toggle);idle();tap(dialog("Enable optional update checks?").getButton(-2));idle();assertFalse(toggle.isChecked());assertFalse(prefs.getBoolean("updates_on_open",false));ctl.pause().resume();idle();assertEquals(0,wire.opens);none();}
 @Test public void manualWithOptOutCanShowReleaseButLaterDoesNotOpenBrowser()throws Exception{manual();complete();idle();tap(dialog("Update available · "+TAG).getButton(-2));idle();browserNotOpened();none();assertFalse(prefs.getBoolean("updates_on_open",false));assertEquals("GET",wire.method);assertEquals("application/vnd.github+json",wire.accept);assertFalse(wire.redirects);}
 @Test public void openReleaseHandsOnlyMatchingTagToBrowser()throws Exception{manual();complete();idle();AlertDialog d=dialog("Update available · "+TAG);browserNotOpened();tap(d.getButton(-1));idle();Intent out=Shadows.shadowOf(app).getNextStartedActivity();assertNotNull(out);assertEquals(Intent.ACTION_VIEW,out.getAction());assertTrue(out.hasCategory(Intent.CATEGORY_BROWSABLE));assertEquals(PAGE,out.getDataString());browserNotOpened();}
 @Test public void pendingUserOptOutWinsBeforeAutomaticSuggestionOnMainQueue()throws Exception{
  startAutomatic();new Handler(Looper.getMainLooper()).post(()->tap((Switch)find(root(),"Automatic update checks")));
  // User input is queued first; the worker finishes before either queued UI event is delivered.
  complete();idle();assertFalse(prefs.getBoolean("updates_on_open",true));none();browserNotOpened();
 }
 @Test public void optOutDuringFetchSuppressesSuggestion()throws Exception{startAutomatic();tap((Switch)find(root(),"Automatic update checks"));idle();assertFalse(prefs.getBoolean("updates_on_open",true));complete();idle();none();browserNotOpened();}
 @Test public void automaticConsumedOnceOnReopenAndPreservesChoice()throws Exception{startAutomatic();complete();idle();tap(dialog("Update available · "+TAG).getButton(-2));idle();ctl.pause().resume();idle();assertEquals(1,wire.opens);assertTrue(prefs.getBoolean("updates_on_open",false));none();}
 @Test public void finishPendingManualCheckCannotLaunchAnything()throws Exception{manual();a.finish();ctl.pause().stop().destroy();closed=true;complete();idle();none();browserNotOpened();}
 @Test public void automaticFailureSilentManualFailureRecoverable()throws Exception{
  wire.status=503;startAutomatic();complete();idle();none();browserNotOpened();assertTrue(prefs.getBoolean("updates_on_open",false));
  wire=new Gate();wire.status=503;wire.body="offline";manual();complete();idle();AlertDialog d=dialog("Update check");
  assertNotNull(find(d.getWindow().getDecorView(),"Couldn't check GitHub. Your timer and rules still work offline. Try again later."));tap(d.getButton(-1));idle();
  wire=new Gate();wire.body=release(pkg,true);manual();complete();idle();dialog("Update available · "+TAG);browserNotOpened();
 }
 @Test public void sameNamedReleaseOtherTrackCannotOfferDownload()throws Exception{wire.body=release(pkg.equals(ORIGINAL)?PREVIEW:ORIGINAL,true);manual();complete();idle();AlertDialog d=dialog("Update check");assertNotNull(find(d.getWindow().getDecorView(),"No published APK matches this install track yet."));browserNotOpened();}
 @Test public void pausedAutomaticDoesNotInterruptAnotherActivity()throws Exception{startAutomatic();ctl.pause().stop();complete();idle();none();browserNotOpened();ctl.restart().start().resume();idle();none();assertEquals(1,wire.opens);}
}
