import android.app.*;import android.content.*;import android.content.pm.*;import android.os.*;import android.graphics.Rect;import android.view.*;import android.widget.*;import android.text.Layout;
import com.shaanguard.studyfocus.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w320dp-h533dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class BuildIdentityQA {
 final String label=System.getProperty("build.qa.label"),version=System.getProperty("build.qa.version"),pkg=System.getProperty("build.qa.package"),code=System.getProperty("build.qa.code");
 final String prefix="Installed build: ";
 MainActivity a; Application app;ActivityController<MainActivity> ctl;
 @Before public void setup() throws Exception {
  RuntimeEnvironment.setFontScale(2f);app=RuntimeEnvironment.getApplication();
  ctl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);a=ctl.get();idle();GuardDiagnosticProbe.INSTANCE.clear();
  assertEquals(pkg,a.getPackageName());assertEquals(label,a.getApplicationInfo().loadLabel(a.getPackageManager()).toString());PackageInfo info=a.getPackageManager().getPackageInfo(pkg,0);
  assertEquals("version from linked APK",version,info.versionName);assertEquals(Long.parseLong(code),info.getLongVersionCode());
 }
 @After public void done(){GuardDiagnosticProbe.INSTANCE.clear();if(ctl!=null)ctl.pause().stop().destroy();RuntimeEnvironment.setFontScale(1f);}
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 String expected(){return prefix+label+" · "+version+" (code "+code+")";}
 View root(){return a.getWindow().getDecorView();}
 View root(AlertDialog d){return d.getWindow().getDecorView();}
 TextView find(View v,String text,boolean starts){if(v instanceof TextView){String s=((TextView)v).getText().toString();if(starts?s.startsWith(text):s.equals(text))return (TextView)v;}
 if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int j=0;j<g.getChildCount();j++){TextView n=find(g.getChildAt(j),text,starts);if(n!=null)return n;}}return null;}
 void click(View v){assertNotNull(v);while(!v.isClickable())v=(View)v.getParent();assertTrue(v.isEnabled());assertTrue(v.performClick());idle();}
 AlertDialog open(){assertNull("no build label on Today",find(root(),prefix,true));click(find(root(),"Protection · ",true));AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());assertNotNull(find(root(d),"Android App info",false));return d;}
 void expectBuild(AlertDialog d,String expected){TextView t=find(root(d),prefix,true);assertNotNull("Today → Protection dialog has no Installed build line",t);assertEquals(expected,t.getText().toString());}
 @Test public void todayEntryShowsInstalledArtifact(){AlertDialog d=open();expectBuild(d,expected());d.dismiss();}
 @Test public void probeStaysOffUnlessStartedAndKeepsOnlyLastReason(){
  AlertDialog d=open();assertNotNull(find(root(d),"Entry test off",false));assertNull(GuardDiagnosticProbe.INSTANCE.getLatest());
  click(find(root(d),"Start local test",false));assertNotNull(find(root(d),"Waiting for a configured-app entry",false));
  GuardDiagnosticProbe.INSTANCE.record(GuardProbeReason.NO_WINDOWS,true);click(d.getButton(AlertDialog.BUTTON_POSITIVE));assertNotNull(find(root(d),"Android window list unavailable",false));assertNotNull(find(root(d),"No current interruption is verified.",true));
  d.dismiss();d=open();assertNotNull(find(root(d),"Android window list unavailable",false));
  click(find(root(d),"Stop and clear test",false));assertNull(GuardDiagnosticProbe.INSTANCE.getLatest());assertNotNull(find(root(d),"Entry test off",false));d.dismiss();
 }
 @Test public void appInfoUsesExactlyThisPackage(){AlertDialog d=open();Shadows.shadowOf(app).checkActivities(false);click(find(root(d),"Android App info",false));Intent i=Shadows.shadowOf(a).getNextStartedActivity();assertNotNull(i);assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,i.getAction());assertEquals("package:"+pkg,i.getDataString());assertFalse(d.isShowing());}
 @Test public void unavailableSettingsFallbackUsesThisLabel(){
  AlertDialog d=open();Shadows.shadowOf(app).checkActivities(true);click(find(root(d),"Android App info",false));AlertDialog err=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(d,err);
  TextView message=err.findViewById(android.R.id.message);assertNotNull(message);assertTrue(message.getText().toString(),message.getText().toString().contains("Apps → "+label+" → App info"));err.dismiss();
 }
 @Test public void actualDialogTextWrapsWithinScrollableBody(){
  AlertDialog d=open();View dr=root(d);assertEquals(320,a.getResources().getConfiguration().screenWidthDp);assertEquals(2f,a.getResources().getConfiguration().fontScale,.001f);
  TextView id=find(dr,prefix,true);assertNotNull("no installed build to inspect at 200% in dialog",id);
   ScrollView sc=null;for(ViewParent p=id.getParent();p!=null;p=p.getParent())if(p instanceof ScrollView){sc=(ScrollView)p;break;}
   assertNotNull("identity in scrollable dialog",sc);int width=dr.getWidth();assertTrue("measured modal width "+width,width>0&&width<=320);
   assertTrue(id.getWidth()>0&&id.getWidth()<width);Layout l=id.getLayout();assertNotNull(l);int n=l.getLineCount();assertTrue("real native layout wraps the full identity",n>=2);assertEquals(expected().length(),l.getLineEnd(n-1));for(int j=0;j<n;j++)assertEquals(0,l.getEllipsisCount(j));
   assertTrue("entire last line fits",l.getLineBottom(n-1)<=id.getHeight());assertFalse(id.isClickable());assertFalse(id.isFocusable());
   Rect r=new Rect(0,0,id.getWidth(),id.getHeight());sc.offsetDescendantRectToMyCoords(id,r);sc.scrollTo(0,Math.max(0,r.bottom-sc.getHeight()));assertTrue(r.bottom<=sc.getScrollY()+sc.getHeight()&&r.top>=sc.getScrollY());
   System.out.println("Identity layout "+pkg+" sdk "+Build.VERSION.SDK_INT+" modal "+width+" label "+id.getWidth()+"x"+id.getHeight()+" lines "+n);
  d.dismiss();
 }
 @Test public void alteredInstalledMetadataIsNotHardcodedAndRefreshDoesNotResample(){
  ApplicationInfo ai=a.getApplicationInfo();ai.nonLocalizedLabel="Test Study Build";ai.labelRes=0;PackageInfo pi=Shadows.shadowOf(a.getPackageManager()).getInternalMutablePackageInfo(pkg);pi.versionName="7.4-test";pi.setLongVersionCode(0x100000002L);
  AlertDialog d=open();String e=prefix+"Test Study Build · 7.4-test (code 4294967298)";expectBuild(d,e);
  ai.nonLocalizedLabel="Next Study Build";pi.versionName="7.5";pi.setLongVersionCode(3);
  click(d.getButton(AlertDialog.BUTTON_POSITIVE));expectBuild(d,e);d.dismiss();
  d=open();expectBuild(d,prefix+"Next Study Build · 7.5 (code 3)");d.dismiss();
 }
 @Test public void missingVersionAndPackageNameLabelDoNotFabricateOrDisclose(){
  ApplicationInfo ai=a.getApplicationInfo();ai.nonLocalizedLabel=pkg;ai.labelRes=0;
  PackageInfo pi=Shadows.shadowOf(a.getPackageManager()).getInternalMutablePackageInfo(pkg);pi.versionName=" ";pi.setLongVersionCode(0);
  AlertDialog d=open();expectBuild(d,prefix+"App label unavailable · Version unavailable (code unavailable)");
  Shadows.shadowOf(app).checkActivities(true);click(find(root(d),"Android App info",false));AlertDialog err=ShadowAlertDialog.getLatestAlertDialog();
  TextView m=err.findViewById(android.R.id.message);assertNotNull(m);assertTrue(m.getText().toString().contains("Apps → this app → App info"));assertFalse(m.getText().toString().contains(pkg));err.dismiss();
 }
 @Test public void classFallbackIsNotALabelAndKnownCodeSurvivesMissingName(){
  ApplicationInfo ai=a.getApplicationInfo();ai.nonLocalizedLabel=null;ai.labelRes=0;ai.name=pkg+".StudyApplication";
  PackageInfo pi=Shadows.shadowOf(a.getPackageManager()).getInternalMutablePackageInfo(pkg);pi.versionName=null;
  AlertDialog d=open();expectBuild(d,prefix+"App label unavailable · Version unavailable (code "+code+")");d.dismiss();
 }
 @Test public void relabeledSettingsFailureUsesSameLabelAsDiagnosticWithoutSavingIt(){
  FocusStore store=FocusStore.Companion.get(a);java.util.Map<String,?> before=new java.util.HashMap<>(store.getPrefs().getAll());
  ApplicationInfo ai=a.getApplicationInfo();ai.nonLocalizedLabel="Offline Class";ai.labelRes=0;
  AlertDialog d=open();Shadows.shadowOf(app).checkActivities(true);click(find(root(d),"Android App info",false));AlertDialog err=ShadowAlertDialog.getLatestAlertDialog();
  TextView m=err.findViewById(android.R.id.message);assertNotNull(m);assertTrue(m.getText().toString(),m.getText().toString().contains("Apps → Offline Class → App info"));
  assertEquals("no metadata or probe writes to prefs",before,store.getPrefs().getAll());err.dismiss();
 }
 @Test public void missingOwnPackageInfoStillShowsIndependentLabelAndControls(){
  Shadows.shadowOf(a.getPackageManager()).removePackage(pkg);AlertDialog d=open();
  expectBuild(d,prefix+label+" · Version unavailable (code unavailable)");assertNotNull(find(root(d),"Start local test",false));d.dismiss();
 }
}
