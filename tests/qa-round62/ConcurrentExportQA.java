import android.app.Activity;import android.content.Intent;import android.net.Uri;import android.os.Looper;
import java.io.*;import java.util.*;import java.util.concurrent.*;import java.nio.charset.StandardCharsets;import java.time.*;
import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import static org.junit.Assert.*;
import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ConcurrentExportQA{
 final ExportPickerJourneyQA f=new ExportPickerJourneyQA();
 final Uri one=Uri.parse("content://qa.synthetic/documents/one"),two=Uri.parse("content://qa.synthetic/documents/two");
 static final String success="Study records exported.",failure="Export failed.",busy="in progress";
 @Before public void setup(){f.setup();ShadowToast.reset();}
 @After public void done(){f.done();}
 // Model two independent output streams with their own offsets pointing at one byte store.
 // Each stream truncates on its first write; writes from another handle do not share its offset.
 static class FileBytes {byte[] bytes={};synchronized void truncate(){bytes=new byte[0];}
  synchronized void put(int at,byte[] b,int start,int len){if(at+len>bytes.length)bytes=Arrays.copyOf(bytes,at+len);System.arraycopy(b,start,bytes,at,len);}
  synchronized String text(){return new String(bytes,StandardCharsets.UTF_8);}}
 static class Sink extends OutputStream {final FileBytes file;final boolean gate,broken; volatile byte[] wanted;
  CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1),closed=new CountDownLatch(1);
  Sink(FileBytes f,boolean hold,boolean fail){file=f;gate=hold;broken=fail;}
  public void write(int x){throw new AssertionError("expected archive bytes");}
  public void write(byte[] bytes,int off,int len)throws IOException{wanted=Arrays.copyOfRange(bytes,off,off+len);file.truncate();
   int cut=Math.min(18,len);file.put(0,bytes,off,cut);started.countDown();
   if(gate)try{if(!release.await(15,TimeUnit.SECONDS))throw new IOException("fixture wait expired");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
   if(broken)throw new IOException("fixture write fault");file.put(cut,bytes,off+cut,len-cut);}
  public void close(){closed.countDown();}}
 void export(Uri u,Sink s,int code)throws Exception{Shadows.shadowOf(f.app.getContentResolver()).registerOutputStream(u,s);f.click(f.button());int req=f.checkOne(f.a).requestCode;f.result(f.a,req,code,new Intent().setData(u));}
 void issue(Uri u,Sink s)throws Exception{export(u,s,Activity.RESULT_OK);}
 void waitStart(Sink s)throws Exception{assertTrue(s.started.await(6,TimeUnit.SECONDS));}
 void waitClose(Sink s)throws Exception{assertTrue(s.closed.await(6,TimeUnit.SECONDS));}
 String toast()throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
  do{f.idle();String text=ShadowToast.getTextOfLatestToast();if(text!=null&&!text.isEmpty())return text;Thread.sleep(7);}while(System.nanoTime()<end);throw new AssertionError("missing user feedback");}
 void extra(){f.s.addPlan(f.app,"Added while writing",LocalDate.now().plusDays(10),60);}
 JSONObject json(FileBytes file)throws Exception{String raw=file.text();JSONTokener tok=new JSONTokener(raw);JSONObject doc=(JSONObject)tok.nextValue();assertEquals("unexpected trailing bytes",0,tok.nextClean());assertFalse(raw.contains("Private live"));assertFalse(raw.contains("Private preference"));return doc;}
 void preserved(int plans){assertEquals(1,f.s.entries(f.app,100,0).size());assertEquals(1,f.s.timetable(f.app).size());assertEquals(plans,f.s.plans(f.app).size());assertEquals("Private live",f.s.snapshot(f.app).getSubject());}
 void sameDestination(boolean recreate)throws Exception{
  FileBytes file=new FileBytes();Sink first=new Sink(file,true,false),second=new Sink(file,false,false);
  issue(one,first);waitStart(first);String secondMessage;
  try{extra();if(recreate){f.ctl.recreate().windowFocusChanged(true);f.a=f.ctl.get();f.a.navigate("insights");f.idle();}
   ShadowToast.reset();issue(one,second);secondMessage=toast();}
  finally{first.release.countDown();waitClose(first);}
  // On the unfixed build the second writer reported success, then the older stream overwrote its prefix.
  if(second.wanted!=null)assertEquals("second export acknowledged, but later bytes do not match the acknowledged archive",new String(second.wanted,StandardCharsets.UTF_8),file.text());
  assertTrue(secondMessage.toLowerCase(Locale.ROOT).contains(busy));assertNull(second.wanted);
  assertEquals(1,json(file).getJSONArray("exam_plans").length());preserved(2);}
 @Test public void sameFileCannotHaveTwoWriters()throws Exception{sameDestination(false);}
 @Test public void recreatedActivityCannotStartSecondWriterForSameFile()throws Exception{sameDestination(true);}
 @Test public void independentDestinationGetsFreshSnapshot()throws Exception{FileBytes a=new FileBytes(),b=new FileBytes();Sink first=new Sink(a,true,false),second=new Sink(b,false,false);
  issue(one,first);waitStart(first);try{extra();issue(two,second);waitClose(second);assertEquals(success,toast());assertEquals(2,json(b).getJSONArray("exam_plans").length());}
  finally{first.release.countDown();waitClose(first);}assertEquals(1,json(a).getJSONArray("exam_plans").length());preserved(2);}
 @Test public void completedDestinationCanBeExplicitlyReused()throws Exception{FileBytes file=new FileBytes();Sink first=new Sink(file,false,false);issue(one,first);waitClose(first);assertEquals(success,toast());
  extra();ShadowToast.reset();Sink second=new Sink(file,false,false);issue(one,second);waitClose(second);assertEquals(success,toast());assertEquals(2,json(file).getJSONArray("exam_plans").length());preserved(2);}
 @Test public void failedWriterReleasesSameDestinationForRetry()throws Exception{FileBytes file=new FileBytes();Sink bad=new Sink(file,false,true);issue(one,bad);waitClose(bad);assertTrue(toast().contains(failure));assertTrue(file.text().length()<30);
  ShadowToast.reset();Sink second=new Sink(file,false,false);issue(one,second);waitClose(second);assertEquals(success,toast());assertEquals(1,json(file).getJSONArray("sessions").length());preserved(1);}
 @Test public void canceledPickerDoesNotRefillOrAbortPendingWrite()throws Exception{FileBytes file=new FileBytes();Sink first=new Sink(file,true,false),second=new Sink(file,false,false);issue(one,first);waitStart(first);
  try{export(one,second,Activity.RESULT_CANCELED);assertNull(second.wanted);}finally{first.release.countDown();waitClose(first);}assertEquals(success,toast());assertEquals(1,json(file).getJSONArray("sessions").length());preserved(1);}
 @Test public void localDeletionDuringProviderWriteIsNotReinserted()throws Exception{FileBytes file=new FileBytes();Sink first=new Sink(file,true,false);issue(one,first);waitStart(first);
  try{f.s.clearHistory(f.app);assertEquals(0,f.s.entries(f.app,100,0).size());}finally{first.release.countDown();waitClose(first);}assertEquals(success,toast());assertEquals(1,json(file).getJSONArray("sessions").length());assertEquals(0,f.s.entries(f.app,100,0).size());assertEquals("Private live",f.s.snapshot(f.app).getSubject());}
}
