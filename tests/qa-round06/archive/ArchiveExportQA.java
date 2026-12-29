import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import com.shaanguard.studyfocus.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ArchiveExportQA {
    static final String DB="study_ledger_v1.db",FORMAT="study-focus-ledger-v2";
    Application app;MainActivity a;ActivityController<MainActivity> ctrl;
    final SessionStore s=SessionStore.INSTANCE;
    int good=0,total=0;
    void check(boolean ok,String label){total++;if(ok)good++;System.out.println("EXPORT "+(ok?"PASS":"FAIL")+" api="+Build.VERSION.SDK_INT+" "+label);}
    void finish(){System.out.println("EXPORT SUMMARY "+good+"/"+total+" api="+Build.VERSION.SDK_INT);assertEquals(total,good);}
    @Before public void setup()throws Exception{
        app=RuntimeEnvironment.getApplication();
        // The JVM may preserve application singletons while creating a new fixture sandbox.
        // Explicit reset is test-only; all rows in this fixture are generated in seed().
        java.lang.reflect.Field ledger=SessionStore.class.getDeclaredField("ledger");
        ledger.setAccessible(true);
        Object previous=ledger.get(s);if(previous!=null)((android.database.sqlite.SQLiteOpenHelper)previous).close();
        ledger.set(s,null);
        for(String field:new String[]{"cached","lastPrune"}){java.lang.reflect.Field f=SessionStore.class.getDeclaredField(field);f.setAccessible(true);f.set(s,null);}
        java.lang.reflect.Field loaded=SessionStore.class.getDeclaredField("loaded");loaded.setAccessible(true);loaded.setBoolean(s,false);
        app.deleteDatabase(DB);
        ctrl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);
        a=ctrl.get();
        s.clearAll(app);
        app.getSharedPreferences("focus_settings",0).edit().putString("private_fixture", "MustNeverLeave").commit();
    }
    @After public void teardown(){ctrl.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idle();}
    void seed(){
        assertTrue(s.start(app,"Stopwatch","Journal हिंदी 🪐",1,5,1));
        ShadowSystemClock.advanceBy(Duration.ofMillis(2345));
        s.end(app);
        s.addPlan(app,"Valid Plan",LocalDate.now().plusDays(4),50);
        s.addBlock(app,"Weekly Plan",2,630,45);
        assertTrue(s.start(app,"Countdown","ActivePrivateSession",5,5,1));
    }
    void assertPreserved(String label){
        assertNotNull(s.snapshot(app));assertEquals("ActivePrivateSession",s.snapshot(app).getSubject());
        assertEquals(1,s.entries(app,10,0).size());assertEquals(2345L,s.entries(app,10,0).get(0).getStudy());
        assertEquals(1,s.timetable(app).size());
        check(true,label);
    }
    String scalar(String sql){
        try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null);android.database.Cursor q=db.rawQuery(sql,null)){
            assertTrue(q.moveToFirst());return q.getString(0);
        }
    }
    void injectBadExam(){
        long id=s.addPlan(app,"Legacy damaged date",LocalDate.now().plusDays(5),31);
        // Native SQLite schema really accepts this non-null TEXT; synthetic corruption only.
        try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null)){
            ContentValues v=new ContentValues();v.put("day","2025-02-30");
            assertEquals(1,db.update("plans",v,"id=?",new String[]{Long.toString(id)}));
        }
    }
    JSONObject directExport(){
        try{return new JSONObject(s.exportJson(app));}catch(RuntimeException|JSONException e){System.out.println("EXPORT direct exception="+e.getClass().getSimpleName());return null;}
    }
    void checkPayload(JSONObject j,int plans)throws JSONException {
        check(j!=null,"lossless JSON obtained");
        check(j!=null&&FORMAT.equals(j.getString("format")),"document version retained");
        check(j!=null&&j.getJSONArray("sessions").length()==1&&j.getJSONArray("sessions").getJSONObject(0).getLong("work_timer_ms")==2345L&&j.getJSONArray("sessions").getJSONObject(0).getString("subject").equals("Journal हिंदी 🪐"),"finished record exact Unicode/time");
        check(j!=null&&j.getJSONArray("exam_plans").length()==plans&&j.getJSONArray("weekly_blocks").length()==1,"entire archive groups retained, no dropped malformed plan");
        check(j!=null&&!j.toString().contains("ActivePrivateSession")&&!j.toString().contains("MustNeverLeave"),"no live timer or private prefs exported");
    }
    static class FixtureStream extends OutputStream {
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        final CountDownLatch closed=new CountDownLatch(1);
        final AtomicInteger writes=new AtomicInteger();
        final boolean broken,closeBroken;
        FixtureStream(boolean broken,boolean closeBroken){this.broken=broken;this.closeBroken=closeBroken;}
        @Override public void write(int b) throws IOException {
            writes.incrementAndGet();
            if(broken&&bytes.size()>=18)throw new IOException("synthetic provider write rejection");
            bytes.write(b);
        }
        @Override public void close() throws IOException {closed.countDown();if(closeBroken)throw new IOException("synthetic provider close failure");}
    }
    void register(Uri uri,OutputStream stream)throws Exception {
        Object resolver=shadowOf(app.getContentResolver());
        try {resolver.getClass().getMethod("registerOutputStream",Uri.class,OutputStream.class).invoke(resolver,uri,stream);}
        catch(NoSuchMethodException no){
            for(java.lang.reflect.Method m:resolver.getClass().getMethods())if(m.getName().toLowerCase(Locale.ROOT).contains("output"))System.out.println(m);
            throw no;
        }
    }
    void result(Uri uri,int code){
        assertTrue(FocusPages.INSTANCE.finishExport(a,FocusPages.EXPORT_REQUEST,code,new Intent().setData(uri)));
    }
    String toastAfter(FixtureStream stream)throws Exception{
        if(stream!=null)stream.closed.await(5,TimeUnit.SECONDS);
        long until=System.nanoTime()+5_000_000_000L;
        while(System.nanoTime()<until){
            shadowOf(Looper.getMainLooper()).idle();
            String msg=ShadowToast.getTextOfLatestToast();
            if(msg!=null&&!msg.isEmpty())return msg;
            Thread.sleep(8);
        }
        return "";
    }
    @Test public void normalArchiveAndWriteError()throws Exception{
        seed();
        JSONObject expected=directExport();checkPayload(expected,1);
        check(expected!=null&&expected.length()==5,"ordinary export has unchanged 5 root fields");
        Uri goodUri=Uri.parse("content://fixture.documents/ok");
        FixtureStream goodStream=new FixtureStream(false,false);register(goodUri,goodStream);
        ShadowToast.reset();
        result(goodUri,Activity.RESULT_OK);
        String message=toastAfter(goodStream);
        JSONObject actual=goodStream.bytes.size()>0?new JSONObject(goodStream.bytes.toString(StandardCharsets.UTF_8)):null;
        checkPayload(actual,1);
        check("Study records exported.".equals(message),"actual content URI output acknowledged only after successful close ("+message+")");
        assertPreserved("successful file export does not mutate history or active session");

        Uri cancelUri=Uri.parse("content://fixture.documents/cancel");
        FixtureStream cancel=new FixtureStream(false,false);register(cancelUri,cancel);ShadowToast.reset();
        result(cancelUri,Activity.RESULT_CANCELED);shadowOf(Looper.getMainLooper()).idle();
        check(cancel.writes.get()==0&&cancel.closed.getCount()==1,"cancelled result never opens/writes output");
        result(Uri.parse("file:///tmp/fixture-forbidden"),Activity.RESULT_OK);
        check("Choose a file via Android’s document picker.".equals(toastAfter(null)),"non-content URI refused");
        Uri partialUri=Uri.parse("content://fixture.documents/partial");
        FixtureStream partial=new FixtureStream(true,false);register(partialUri,partial);ShadowToast.reset();
        result(partialUri,Activity.RESULT_OK);
        message=toastAfter(partial);
        check(partial.bytes.size()==18&&partial.closed.getCount()==0&&message.contains("Export failed."),"partial write error closes stream and honestly reports failure");
        assertPreserved("partial provider write leaves all study data and live timer intact");
        Uri closeUri=Uri.parse("content://fixture.documents/close-fail");
        FixtureStream close=new FixtureStream(false,true);register(closeUri,close);ShadowToast.reset();
        result(closeUri,Activity.RESULT_OK);message=toastAfter(close);
        check(close.bytes.size()>0&&message.contains("Export failed."),"provider close failure not treated as exported");
        assertPreserved("close failure preserves data");
        finish();
    }

    @Test public void structuralReadFailureAndWarningWriteFailure()throws Exception{
        seed();injectBadExam();
        Uri warningUri=Uri.parse("content://fixture.documents/recovery-write-error");
        FixtureStream broken=new FixtureStream(true,false);register(warningUri,broken);ShadowToast.reset();
        result(warningUri,Activity.RESULT_OK);
        String message=toastAfter(null);
        check(message.contains("Export failed."),"malformed-readable export never claims success if provider rejects write");
        assertPreserved("warning export write error preserves all remaining records");
        check("2".equals(scalar("SELECT COUNT(*) FROM plans")),"warning write failure preserves both plans");
        // Explicit disposable fixture fault: a structurally unreadable planner
        // table is not the same as a readable malformed date. Do not synthesize
        // an empty plan array, or claim a complete archive.
        try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null)){db.execSQL("ALTER TABLE plans RENAME TO fixture_unreadable_plans");}
        try{
            check(directExport()==null,"structural table-read failure is not silently treated as successful recovery");
            Uri uri=Uri.parse("content://fixture.documents/missing-table");FixtureStream untouched=new FixtureStream(false,false);register(uri,untouched);ShadowToast.reset();
            result(uri,Activity.RESULT_OK);
            message=toastAfter(null);
            check(message.contains("Export failed.")&&untouched.writes.get()==0&&untouched.closed.getCount()==1,"structural failure reports failure and never opens provider output");
            assertPreserved("structural read failure preserves live, journal and weekly records");
            check("2".equals(scalar("SELECT COUNT(*) FROM fixture_unreadable_plans")),"both unreadable planner table rows remain unchanged");
        }finally{try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null)){db.execSQL("ALTER TABLE fixture_unreadable_plans RENAME TO plans");}}
        check("2025-02-30".equals(scalar("SELECT day FROM plans WHERE subject='Legacy damaged date'")),"fixture table restored; raw unreadable date unchanged");
        finish();
    }
    @Test public void failedArchiveTransactionAndRetryExport()throws Exception{
        assertTrue(s.start(app,"Stopwatch","Retryable archive",1,5,1));FocusSnapshot live=s.snapshot(app);
        ShadowSystemClock.advanceBy(Duration.ofMillis(4321));
        // Cause deletion of the active row to fail AFTER the journal insertion.
        // This is native SQLite transaction-failure injection on synthetic data.
        try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null)){db.execSQL("CREATE TRIGGER fixture_reject_live_archive BEFORE DELETE ON live BEGIN SELECT RAISE(ABORT,'fixture deletion fault'); END");}
        boolean rejected=false;
        try{s.end(app);}catch(RuntimeException expected){rejected=true;}
        check(rejected,"second half of archive transaction fault detected");
        check("0".equals(scalar("SELECT COUNT(*) FROM journal")),"journal insert rolled back when deletion failed");
        check(live.getId().equals(scalar("SELECT id FROM live"))&&live.getId().equals(s.snapshot(app).getId()),"same live timer persisted and cached after rollback");
        try(SQLiteDatabase db=app.openOrCreateDatabase(DB,0,null)){db.execSQL("DROP TRIGGER fixture_reject_live_archive");}
        check(s.endIfCurrent(app,live.getId(),live.getSequence()),"retry after rollback archives same session explicitly");
        check(s.snapshot(app)==null&&"1".equals(scalar("SELECT COUNT(*) FROM journal")),"exactly one archived receipt with no leftover live record");
        check(s.entryById(app,live.getId()).getStudy()==4321L,"retry preserves precise elapsed work");
        Uri failedUri=Uri.parse("content://fixture.documents/retry-partial");FixtureStream broken=new FixtureStream(true,false);register(failedUri,broken);ShadowToast.reset();
        result(failedUri,Activity.RESULT_OK);String msg=toastAfter(broken);
        check(msg.contains("Export failed."),"first output partial write fails honestly");
        Uri retryUri=Uri.parse("content://fixture.documents/retry-good");FixtureStream goodStream=new FixtureStream(false,false);register(retryUri,goodStream);ShadowToast.reset();
        result(retryUri,Activity.RESULT_OK);msg=toastAfter(goodStream);
        JSONObject actual=new JSONObject(goodStream.bytes.toString(StandardCharsets.UTF_8));
        check(msg.equals("Study records exported.")&&actual.getJSONArray("sessions").length()==1&&actual.getJSONArray("sessions").getJSONObject(0).getLong("work_timer_ms")==4321L,"choosing new URI and retrying succeeds with one unchanged record");
        check("1".equals(scalar("SELECT COUNT(*) FROM journal"))&&s.entryById(app,live.getId()).getStudy()==4321L,"repeat export never duplicates or removes journal");
        finish();
    }
    @Test public void malformedPersistedPlanRecovery()throws Exception{
        seed();injectBadExam();
        check("2025-02-30".equals(scalar("SELECT day FROM plans WHERE subject='Legacy damaged date'")),"malformed legacy text actually persisted in native SQLite");
        // Live timer, exact completed record and valid weekly/plan rows must be kept.
        JSONObject recovery=directExport();checkPayload(recovery,2);
        boolean raw=false,warning=false;
        if(recovery!=null){
            JSONArray plans=recovery.getJSONArray("exam_plans");
            for(int i=0;i<plans.length();i++){
                JSONObject p=plans.getJSONObject(i);
                raw|="Legacy damaged date".equals(p.getString("subject"))&&"2025-02-30".equals(p.getString("exam_day"))&&p.getInt("study_block_minutes")==31;
            }
            warning=recovery.has("warnings")&&recovery.getJSONArray("warnings").length()==1&&"invalid_exam_day".equals(recovery.getJSONArray("warnings").getJSONObject(0).getString("code"))&&recovery.getJSONArray("warnings").getJSONObject(0).getInt("count")==1;
        }
        check(raw,"malformed date preserved literally, not normalized or removed");
        check(warning,"recovery archive flags invalid date");
        Uri uri=Uri.parse("content://fixture.documents/recovery");FixtureStream stream=new FixtureStream(false,false);register(uri,stream);
        ShadowToast.reset();result(uri,Activity.RESULT_OK);
        String message=toastAfter(null);
        JSONObject written=stream.bytes.size()>0?new JSONObject(stream.bytes.toString(StandardCharsets.UTF_8)):null;
        check(written!=null&&written.has("warnings")&&stream.closed.getCount()==0,"actual resolver writes complete recovery archive");
        check(message.toLowerCase(Locale.ROOT).contains("warning"),"recovery output explicitly warns user ("+message+")");
        assertPreserved("malformed export attempt preserves live, journal, weekly");
        check("2025-02-30".equals(scalar("SELECT day FROM plans WHERE subject='Legacy damaged date'"))&&"2".equals(scalar("SELECT COUNT(*) FROM plans")),"malformed and valid planner rows retained without migration or destructive fix");
        finish();
    }
}
