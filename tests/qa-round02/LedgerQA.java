import android.app.Application;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import android.provider.Settings;
import android.os.Build;
import android.os.SystemClock;
import com.shaanguard.studyfocus.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowSystemClock;
import java.util.*;
import java.time.*;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class LedgerQA {
  final SessionStore s=SessionStore.INSTANCE;
  Application app(){return RuntimeEnvironment.getApplication();}
  void tick(long millis){ShadowSystemClock.advanceBy(Duration.ofMillis(millis));}
  int count=0, bad=0;
  void check(boolean ok,String name){
    count++;
    if(!ok)bad++;
    System.out.println("LEDGER "+(ok?"PASS":"FAIL")+" api="+Build.VERSION.SDK_INT+" "+name);
  }
  boolean rejected(Runnable body){try{body.run();return false;}catch(IllegalStateException|IllegalArgumentException expected){return true;}}
  ExamPlan plan(long id){for(ExamPlan p:s.plans(app()))if(p.getId()==id)return p;return null;}
  WeeklyBlock week(long id){for(WeeklyBlock p:s.timetable(app()))if(p.getId()==id)return p;return null;}
  SharedPreferences prefs(){return app().getSharedPreferences("focus_settings",0);}
  void summary(){System.out.println("LEDGER RESULT "+(count-bad)+"/"+count+" api="+Build.VERSION.SDK_INT);assertEquals("failed checks",0,bad);}
  @Test public void plannerIdentityAndLedgerExport() throws Exception {
    s.clearAll(app());
    LocalDate date=LocalDate.now().plusDays(7);
    long a=s.addPlan(app(),"Physics",date,25);
    long b=s.addPlan(app(),"Maths",date.plusDays(1),45);
    ExamPlan stale=plan(b);
    s.updatePlan(app(),stale,"Maths II",date.plusDays(1),47);
    check(rejected(()->s.updatePlan(app(),stale,"stale edit",date,12)),"edit must reject changed current row");
    ExamPlan same=plan(b);
    s.removePlan(app(),b);
    long replacement=s.addPlan(app(),same.getSubject(),same.getDay(),same.getGoalMinutes());
    check(b!=replacement,"highest deleted exam row identity cannot be recycled");
    check(rejected(()->s.updatePlan(app(),same,"must not rewrite recreated plan",date,10)),"delete/readd same values rejects stale edit");
    check(plan(a)!=null,"another exam retained");
    long x=s.addBlock(app(),"Boundary",7,1439,2), y=s.addBlock(app(),"Language",1,10,10);
    WeeklyBlock staleBlock=week(y);
    s.updateBlock(app(),staleBlock,"Language II",1,12,10);
    check(rejected(()->s.updateBlock(app(),staleBlock,"stale",2,22,10)),"changed weekly row rejected");
    WeeklyBlock sameBlock=week(y);
    s.removeBlock(app(),y);
    long replacementBlock=s.addBlock(app(),sameBlock.getSubject(),sameBlock.getWeekday(),sameBlock.getAtMinute(),sameBlock.getLength());
    check(y!=replacementBlock,"highest deleted weekly row identity cannot be recycled");
    check(rejected(()->s.updateBlock(app(),sameBlock,"must not rewrite recreated slot",2,22,10)),"delete/readd same slot rejects stale edit");
    check(week(x)!=null,"overnight weekly slot retained");
    // A valid subject with embedded linebreak, emoji, Devanagari and SQL-like chars.
    final String special="Quotes \" ; -- हिंदी 🪐";
    check(s.start(app(),"Pomodoro",special,1,1,2),"timer start with Unicode/literal SQL text");
    FocusSnapshot before=s.snapshot(app());tick(35_411);
    check(s.pauseIfCurrent(app(),before.getId(),before.getSequence()),"pause durable");
    FocusSnapshot paused=s.snapshot(app());tick(111_333);
    check(s.resumeIfCurrent(app(),paused.getId(),paused.getSequence()),"resume durable");
    FocusSnapshot resumed=s.snapshot(app());tick(124_610);
    check(s.endIfCurrent(app(),resumed.getId(),resumed.getSequence()),"end after resuming into second work round");
    FocusEntry receipt=s.entryById(app(),before.getId());
    check(receipt!=null&&receipt.getStudy()==100_021&&receipt.getSubject().equals(special),"receipt precise work (subtract entire one-minute break)");
    check(s.filteredEntries(app(),special,"Pomodoro",null,null,20,0).size()==1,"UTF-8/literal predicate roundtrip");
    s.addPlan(app(),special,date.plusDays(2),90);
    s.addBlock(app(),special,4,540,40);
    check(s.start(app(),"Stopwatch","Must not export live",2,5,1),"running session for export exclusion");
    FocusStore store=FocusStore.Companion.get(app());
    store.saveRule(new com.shaanguard.studyfocus.Rule(0L,"com.example.distract","FixtureLocalLabel","BLOCK",30,10,0,0,127,true,false,""));
    prefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).putString("private_qa","Must not export secret").commit();
    store.recordIntervention("com.example.distract","BLOCK",store.interventionGeneration());
    String json=s.exportJson(app()); JSONObject out=new JSONObject(json);
    check(out.getString("format").equals("study-focus-ledger-v2"),"documented partial export schema");
    JSONArray sessions=out.getJSONArray("sessions"), plans=out.getJSONArray("exam_plans"), weekly=out.getJSONArray("weekly_blocks");
    check(sessions.length()==1&&sessions.getJSONObject(0).getString("subject").equals(special)&&sessions.getJSONObject(0).getLong("work_timer_ms")==100_021,"finished-only, lossless Unicode/ms export");
    check(plans.length()==3&&weekly.length()==3,"export includes saved plans and timetable");
    check(out.length()==5&&!json.contains("Must not export")&&!json.contains("com.example.distract")&&!json.contains("FixtureLocalLabel")&&!json.contains(before.getId()),"export excludes current session, rules, diagnostic, private preferences and internal timer ID");
    FocusSnapshot live=s.snapshot(app());s.clearHistory(app());
    check(s.entries(app(),20,0).isEmpty()&&s.plans(app()).size()==3&&s.timetable(app()).size()==3&&s.snapshot(app()).getId().equals(live.getId()),"history deletion preserves current timer and plans");
    check(store.rules().size()==1&&store.interventionCountToday()==1,"history deletion does not clear separate protection data");
    check(!s.endIfCurrent(app(),before.getId(),before.getSequence()),"stale prior session receipt can't end replacement live");
    long priorMax=s.plans(app()).stream().mapToLong(ExamPlan::getId).max().getAsLong();
    long slotMax=s.timetable(app()).stream().mapToLong(WeeklyBlock::getId).max().getAsLong();
    s.clearAll(app());
    check(s.snapshot(app())==null&&s.entries(app(),20,0).isEmpty()&&s.plans(app()).isEmpty()&&s.timetable(app()).isEmpty(),"explicit all-ledger erase removes live, history, exams, weekly");
    if(!previous()){
      try(SQLiteDatabase db=app().openOrCreateDatabase(DB,0,null)){
        check(scalar(db,"SELECT COUNT(*) FROM sqlite_sequence").equals("2"),"after explicit data erase only two planner allocator counters remain");
        check(scalar(db,"SELECT COUNT(*) FROM sqlite_sequence WHERE name NOT IN ('plans','weekly')").equals("0"),"no study record or subject in allocator rows");
      }
    }
    check(s.addPlan(app(),"New",date,20)>priorMax,"new post-reset plan cannot reuse identity");
    check(s.addBlock(app(),"New",2,600,20)>slotMax,"new post-reset slot cannot reuse identity");
    summary();
  }
  boolean previous(){return "previous".equals(System.getProperty("studentfocus.test.contract","candidate"));}
  void candidateOnly(){org.junit.Assume.assumeFalse(previous());}
  @Before public void isolate() throws Exception {
    closeStore();
    Field instance=FocusStore.class.getDeclaredField("INSTANCE");instance.setAccessible(true);
    Object fs=instance.get(null);
    if(fs!=null){
      Field helper=FocusStore.class.getDeclaredField("helper");helper.setAccessible(true);
      ((android.database.sqlite.SQLiteOpenHelper)helper.get(fs)).close();
    }
    instance.set(null,null);
    Field key=LocalRetention.class.getDeclaredField("bootKey");key.setAccessible(true);key.set(null,null);
    Field failures=LocalRetention.class.getDeclaredField("failures");failures.setAccessible(true);
    ((Map<?,?>)failures.get(null)).clear();
    app().deleteDatabase(DB);app().deleteDatabase("focus_private.db");prefs().edit().clear().commit();
  }
  final String DB="study_ledger_v1.db";
  String scalar(SQLiteDatabase db,String sql) {
    try(Cursor q=db.rawQuery(sql,null)){assertTrue(q.moveToFirst());return q.getString(0);}
  }
  void closeStore() throws Exception {
    // Fixture-only, simulates reopening persisted DB. No app code modified or reflection
    // against actual handset; Android helper and data live only in the Robolectric sandbox.
    Field f=SessionStore.class.getDeclaredField("ledger");f.setAccessible(true);
    Object helper=f.get(s);
    if(helper!=null)((android.database.sqlite.SQLiteOpenHelper)helper).close();
    f.set(s,null);
    for(String name:new String[]{"cached","lastPrune"}){Field g=SessionStore.class.getDeclaredField(name);g.setAccessible(true);g.set(s,null);}
    Field loaded=SessionStore.class.getDeclaredField("loaded");loaded.setAccessible(true);loaded.setBoolean(s,false);
  }
  String archivedSubject="Exam 古 हिन्दी 🪐";
  String liveSubject="Running Maths";
  long anchor;
  long saved=42_500;
  String lastDay;
  void seed(int version,boolean collision) throws Exception {
    closeStore();
    app().deleteDatabase(DB);
    prefs().edit().clear().commit();
    Settings.Global.putInt(app().getContentResolver(),Settings.Global.BOOT_COUNT,77);
    tick(30_000);
    anchor=SystemClock.elapsedRealtime()-7_000;
    lastDay=LocalDate.now().toString();
    try(SQLiteDatabase db=app().openOrCreateDatabase(DB,0,null)){
      String resource="/legacy-ledger-v"+(version==1?1:2)+".sql";
      try(java.io.InputStream in=LedgerQA.class.getResourceAsStream(resource)){
        assertNotNull(resource,in);
        String schema=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        for(String stmt:schema.split(";"))if(!stmt.isBlank())db.execSQL(stmt.trim());
      }
      db.execSQL("INSERT INTO live VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",new Object[]{1,"old-live","Countdown",liveSubject,300000L,300000L,1,System.currentTimeMillis()-49_500L,saved,anchor,"boot:77",0});
      db.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",new Object[]{"old-1",1L,2L,lastDay,archivedSubject,"Stopwatch",67_890L,"Ended"});
      db.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",new Object[]{"old-2",3L,4L,lastDay,"Other","Pomodoro",300_000L,"Completed"});
      for(int i=0;i<50;i++){
        db.execSQL("INSERT INTO plans VALUES(?,?,?,?)",new Object[]{101L+i*11,"Old Plan "+i+" हिन्दी",LocalDate.now().plusDays(i+1).toString(),i%180+1});
        if(version>=2)db.execSQL("INSERT INTO weekly VALUES(?,?,?,?,?)",new Object[]{201L+i*13,"Old Slot "+i+" 🪐",i%7+1,1439-i,i+1});
      }
      if(collision)db.execSQL("CREATE TABLE weekly_identity_legacy(dummy TEXT)");
      db.setVersion(version);
    }
  }
  void assertLegacyRows(int version){
    try(SQLiteDatabase db=app().openOrCreateDatabase(DB,0,null)){
      check(db.getVersion()==version,"legacy user_version retained");
      check(scalar(db,"SELECT sql FROM sqlite_master WHERE name='plans'").indexOf("AUTOINCREMENT")==-1,"old plan schema unchanged");
      check(scalar(db,"SELECT COUNT(*) FROM plans").equals("50")&&scalar(db,"SELECT COUNT(*) FROM journal").equals("2")&&scalar(db,"SELECT id FROM live").equals("old-live"),"legacy rows and live still intact");
      if(version>=2)check(scalar(db,"SELECT COUNT(*) FROM weekly").equals("50"),"legacy weekly rows intact");
    }
  }
  void migrated(int old) throws Exception {
    List<ExamPlan> plans=s.plans(app());List<WeeklyBlock> slots=s.timetable(app());
    check(plans.size()==50&&plans.get(49).getId()==640L,"all exam IDs/row count preserved");
    boolean exact=true;
    for(int i=0;i<50;i++){
      ExamPlan p=plan(101L+i*11);
      exact&=p!=null&&p.getSubject().equals("Old Plan "+i+" हिन्दी")&&p.getDay().equals(LocalDate.now().plusDays(i+1))&&p.getGoalMinutes()==i%180+1;
    }
    check(exact,"all 50 exam subjects/dates/goals preserved");
    if(old==2){
      boolean weekly=slots.size()==50;
      for(int i=0;i<50;i++){WeeklyBlock w=week(201L+i*13);weekly&=w!=null&&w.getSubject().equals("Old Slot "+i+" 🪐")&&w.getWeekday()==i%7+1&&w.getAtMinute()==1439-i&&w.getLength()==i+1;}
      check(weekly,"all 50 weekly IDs, Unicode, local times and durations preserved");
    }else check(slots.isEmpty(),"v1 upgrade gains empty weekly table, no fabricated plans");
    try(SQLiteDatabase db=app().openOrCreateDatabase(DB,0,null)){
      check(db.getVersion()==3,"user_version migrates atomically to 3");
      check(scalar(db,"SELECT sql FROM sqlite_master WHERE name='plans'").contains("AUTOINCREMENT")&&scalar(db,"SELECT sql FROM sqlite_master WHERE name='weekly'").contains("AUTOINCREMENT"),"both planner identity columns upgraded");
      check(scalar(db,"SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name IN('journal_days','journal_ends')").equals("2"),"journal indices preserved");
      check(scalar(db,"SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE '%_identity_legacy'").equals("0"),"no leftover backup tables");
      check(scalar(db,"PRAGMA integrity_check").equals("ok"),"SQLite integrity check");
      boolean constraint=false;
      try {db.execSQL("INSERT INTO weekly(subject,weekday,at_min,length) VALUES('bad',0,1440,181)");}
      catch(SQLiteException expected){constraint=true;}
      check(constraint,"weekly boundary constraints remain enforced");
      check(scalar(db,"SELECT saved FROM live").equals(Long.toString(saved))&&scalar(db,"SELECT anchor FROM live").equals(Long.toString(anchor)),"live stored time anchors byte-equivalent logically");
    }
    FocusSnapshot focus=s.snapshot(app());
    check(focus!=null&&focus.getId().equals("old-live")&&focus.getSubject().equals(liveSubject)&&focus.getElapsed()>=49_500&&focus.getElapsed()<50_500,"same-boot active timer preserves known elapsed");
    check(s.entryById(app(),"old-1").getStudy()==67_890&&s.entryById(app(),"old-1").getSubject().equals(archivedSubject)&&s.entryById(app(),"old-2").getStudy()==300_000,"archived journal rows preserved exactly");
    JSONObject output=new JSONObject(s.exportJson(app()));
    check(output.getJSONArray("sessions").length()==2&&output.getJSONArray("exam_plans").length()==50&&output.getJSONArray("weekly_blocks").length()==(old==1?0:50)&&!output.toString().contains("old-live"),"complete existing export; live deliberately excluded");
    // Non-reuse after upgrade, including deletion of its former high water mark.
    ExamPlan last=plan(640L);s.removePlan(app(),last.getId());
    long next=s.addPlan(app(),last.getSubject(),last.getDay(),last.getGoalMinutes());
    check(next>640L&&rejected(()->s.updatePlan(app(),last,"stale",LocalDate.now(),2)),"migration seeds plan allocator above existing max and rejects stale row");
    if(old==2){
      WeeklyBlock w=week(838L);s.removeBlock(app(),w.getId());
      long nextWeek=s.addBlock(app(),w.getSubject(),w.getWeekday(),w.getAtMinute(),w.getLength());
      check(nextWeek>838L&&rejected(()->s.updateBlock(app(),w,"stale",1,10,20)),"migration seeds weekly allocator above existing max");
    }
    closeStore();
    check(s.snapshot(app()).getId().equals("old-live")&&s.entryById(app(),"old-1")!=null,"reopen after upgrade preserves live and history");
  }
  @Test public void upgradesFromV1() throws Exception {candidateOnly();seed(1,false);migrated(1);summary();}
  @Test public void upgradesFromV2() throws Exception {candidateOnly();seed(2,false);migrated(2);summary();}
  @Test public void rollbackAndRetryV2() throws Exception {
    candidateOnly();seed(2,true);
    boolean failed=false;
    try{s.plans(app());}catch(RuntimeException expected){failed=true;}
    check(failed,"injected schema collision rejects upgrade");
    if(!failed){summary();return;}
    closeStore();
    assertLegacyRows(2);
    try(SQLiteDatabase db=app().openOrCreateDatabase(DB,0,null)){
      check(scalar(db,"SELECT COUNT(*) FROM sqlite_master WHERE name='weekly_identity_legacy'").equals("1"),"injected collision remains; transaction did not delete arbitrary table");
      check(scalar(db,"SELECT COUNT(*) FROM sqlite_master WHERE name='plans_identity_legacy'").equals("0"),"failed second-table migration rolled back the first rename/copy/drop");
      db.execSQL("DROP TABLE weekly_identity_legacy"); // fixture-owned injected fault only
    }
    migrated(2);summary();
  }

  @Test public void legacyRetentionRemainsConservative() throws Exception {
    candidateOnly();
    seed(2,false);
    String past=LocalDate.now().minusDays(410).toString();
    try(SQLiteDatabase db=app().openOrCreateDatabase(DB,0,null)){
      db.execSQL("UPDATE journal SET day=? WHERE id='old-1'",new Object[]{past});
    }
    check(s.plans(app()).size()==50,"upgrade with old retained records");
    check(s.retentionDeferred(app())&&s.entryById(app(),"old-1")!=null,"old history without trustworthy retention anchor must not be pruned by upgrade");
    tick(61_000);closeStore();
    check(s.retentionDeferred(app())&&s.entryById(app(),"old-1")!=null,"stable current uptime alone cannot erase legacy old history");
    summary();
  }
  @Test public void futureVersionFailsClosed() throws Exception {
    seed(4,false);
    boolean failed=false;
    try{s.plans(app());}catch(RuntimeException expected){failed=true;}
    check(failed,"future version refusing unsupported downgrade");
    closeStore();assertLegacyRows(4);summary();
  }

}
