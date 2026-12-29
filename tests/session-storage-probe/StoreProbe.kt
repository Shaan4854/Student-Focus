package com.shaanguard.studyfocus

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone
import kotlin.concurrent.thread

private val M=60_000L
private val D=24*60*M
private var passed=0
private fun expect(value:Boolean,label:String){check(value){label};passed++}
private fun field(owner:Any,name:String)=owner.javaClass.getDeclaredField(name).apply{isAccessible=true}
private fun reload(reboot:Boolean=false){
    (field(SessionStore,"ledger").get(SessionStore) as? SQLiteOpenHelper)?.close()
    field(SessionStore,"ledger").set(SessionStore,null)
    field(SessionStore,"cached").set(SessionStore,null)
    field(SessionStore,"loaded").set(SessionStore,false)
    field(SessionStore,"lastPrune").set(SessionStore,null)
    if(reboot){FixtureClock.bootCount++;FixtureClock.elapsed=2_000L;field(LocalRetention,"bootKey").set(LocalRetention,null)}
}
private fun saved():Pair<Long,Long> = SQLiteDatabase("study_ledger_v1.db").use{
    it.rawQuery("SELECT saved,anchor FROM live WHERE slot=1",null).use{q->check(q.moveToFirst());q.getLong(0) to q.getLong(1)}
}
private fun reset(c:Context,store:FocusStore,iso:String="2026-01-01T12:00:00Z"){
    SessionStore.clearAll(c);store.clearRules();store.clearInterventions()
    c.shared.edit().clear().apply()
    FixtureClock.wall=Instant.parse(iso).toEpochMilli();FixtureClock.elapsed=100_000L
    reload(true)
    field(store,"lastCounterPrune").set(store,null)
}
private fun recordSession(c:Context,mode:String="Countdown",subject:String="Maths",seconds:Long=10):FocusEntry {
    expect(SessionStore.start(c,mode,subject,5),"start fixture")
    val start=SessionStore.snapshot(c)!!
    FixtureClock.advance(seconds*1000)
    expect(SessionStore.endIfCurrent(c,start.id,start.sequence),"end exact fixture")
    return SessionStore.entryById(c,start.id)!!
}
private fun clockPolicy() {
    val start=Instant.parse("2026-01-01T23:30:00Z").toEpochMilli()
    val first=RetentionClock.Sample(start,100_000L,"boot:5","UTC")
    val seed=RetentionClock.decide(null,first)
    expect(seed.day==null&&seed.anchor==first,"bootstrap not authorized to erase")
    expect(RetentionClock.decide(first,first.copy(wall=start+59_999,elapsed=159_999)).day==null,"first stable minute required")
    val accepted=RetentionClock.decide(first,first.copy(wall=start+M,elapsed=160_000L))
    expect(accepted.day==LocalDate.parse("2026-01-01")&&accepted.anchor!!.established,"ordinary stable wall")
    val a=accepted.anchor!!
    val forward=a.copy(wall=a.wall+400*D,elapsed=a.elapsed+1000)
    val blocked=RetentionClock.decide(a,forward)
    expect(blocked.day==null&&blocked.anchor==a,"far-forward wall without elapsed evidence")
    expect(RetentionClock.decide(blocked.anchor,forward.copy(wall=forward.wall+D,elapsed=forward.elapsed+D)).day==null,
        "false future stays rejected over repeated observations")
    expect(RetentionClock.decide(a,a.copy(wall=a.wall-D,elapsed=a.elapsed+1000)).day==null,"backwards wall edit")
    expect(RetentionClock.decide(a,a.copy(wall=a.wall+1000,elapsed=a.elapsed-1000)).day==null,"monotonic rollback")
    expect(RetentionClock.decide(a,a.copy(wall=a.wall+D,elapsed=a.elapsed+D)).day==LocalDate.parse("2026-01-02"),"trusted midnight advance")
    expect(RetentionClock.decide(a,a.copy(wall=a.wall+400*D,elapsed=a.elapsed+400*D)).day==LocalDate.parse("2027-02-05"),"ordinary elapsed 400-day advance")
    val shifted=a.copy(wall=a.wall+1000,elapsed=a.elapsed+1000,zone="Pacific/Kiritimati")
    val shift=RetentionClock.decide(a,shifted)
    expect(shift.day==LocalDate.parse("2026-01-01"),"forward timezone retains earlier cutoff")
    expect(RetentionClock.decide(shift.anchor,shifted.copy(wall=shifted.wall+1000,elapsed=shifted.elapsed+1000)).day==shift.day,"repeated timezone read cannot bypass conservative cutoff")
    val priorMorning=a.copy(wall=start+D-(23*60*M),elapsed=100_000L)
    val back=priorMorning.copy(wall=priorMorning.wall+1000,elapsed=priorMorning.elapsed+1000,zone="Pacific/Honolulu")
    expect(RetentionClock.decide(priorMorning,back).day==LocalDate.parse("2026-01-01"),"backwards timezone crosses prior date")
    val reboot=a.copy(wall=a.wall+9*M,elapsed=2*M,boot="boot:6")
    val rebased=RetentionClock.decide(a,reboot)
    expect(rebased.day==null&&rebased.anchor==reboot.copy(established=false),"short plausible reboot initially defers")
    expect(RetentionClock.decide(rebased.anchor,reboot.copy(wall=reboot.wall+M,elapsed=reboot.elapsed+M)).day==LocalDate.parse("2026-01-01"),"plausible reboot re-establishes on stable interval")
    expect(RetentionClock.decide(a,reboot.copy(wall=a.wall+400*D)).anchor==a,"unknown long reboot gap retains prior anchor")
    expect(RetentionClock.decide(a,reboot.copy(wall=a.wall+M,elapsed=a.elapsed+M)).anchor==a,
        "different known boot cannot reuse apparent monotonic agreement with impossible reboot uptime")
    expect(RetentionClock.decide(a,reboot.copy(boot="process:unknown",wall=a.wall+400*D)).day==null,"unknown boot cannot authorize future jump")
    val fallback=a.copy(boot="process:old")
    val fallbackNew=fallback.copy(boot="process:new",wall=fallback.wall+M,elapsed=fallback.elapsed+M)
    expect(RetentionClock.decide(fallback,fallbackNew).anchor==fallbackNew.copy(established=false),"matching process fallback rebase is deferred")
    expect(FocusTimeline.elapsed(Long.MAX_VALUE,0,1,true,false)==null,"overflow never invents elapsed")
    expect(FocusTimeline.elapsed(-5,0,5,true,false)==null,"invalid saved negative is not active duration")
    expect(!FocusTimerIntent.matchesId("one",1,"two",1),"same-wall replacement cannot match by id")
    expect(!FocusTimerIntent.matchesId("",1,"",1),"blank identity is not commit authorization")
}
fun main(){
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    clockPolicy()
    val c=Context();val store=FocusStore.get(c)
    reset(c,store)
    expect(SessionStore.start(c,"Countdown"," Maths ",5),"first start")
    val first=SessionStore.snapshot(c)!!
    expect(first.subject=="Maths"&&first.id.isNotBlank(),"committed identity and subject")
    expect(!SessionStore.start(c,"Pomodoro","wrong",3,2,2),"duplicate start refuses replacement")
    expect(c.shared.getString("last_started_id",null)==first.id&&c.shared.getString("last_started_subject",null)=="Maths","failed start does not replace last used")
    FixtureClock.advance(30_000L)
    expect(SessionStore.pauseIfCurrent(c,first.id,first.sequence),"first pause")
    val paused=SessionStore.snapshot(c)!!
    expect(paused.paused&&paused.elapsed==30_000L,"saved exact 30 s")
    expect(paused.sequence!=first.sequence&&paused.id==first.id,"revision advances, identity stable")
    expect(!SessionStore.pauseIfCurrent(c,first.id,first.sequence),"duplicate stale pause")
    expect(!SessionStore.endIfCurrent(c,first.id,first.sequence),"stale end before pause rejected")
    FixtureClock.advance(10*M)
    expect(SessionStore.snapshot(c)!!.elapsed==30_000L,"paused time not study")
    expect(SessionStore.resumeIfCurrent(c,paused.id,paused.sequence),"resume exact")
    val resumed=SessionStore.snapshot(c)!!
    expect(!SessionStore.resumeIfCurrent(c,resumed.id,resumed.sequence),"duplicate resume no change")
    FixtureClock.advance(7_000L)
    expect(SessionStore.endIfCurrent(c,resumed.id,resumed.sequence),"save current")
    expect(!SessionStore.endIfCurrent(c,resumed.id,resumed.sequence),"duplicate save refused")
    val ended=SessionStore.entryById(c,first.id)!!
    expect(ended.study==37_000L&&ended.id==first.id&&ended.result=="Ended","exact archived duration and id")
    expect(SessionStore.entries(c).size==1,"one record after duplicate save")

    // Clock rollback: previous record sorts before the newly saved one. Exact id receipt still works.
    expect(SessionStore.start(c,"Countdown","Physics",5),"new session")
    val second=SessionStore.snapshot(c)!!
    FixtureClock.advance(11_000L);FixtureClock.wall-=D
    expect(SessionStore.endIfCurrent(c,second.id,second.sequence),"save during backwards clock")
    expect(SessionStore.entries(c,1).single().id==first.id,"baseline newest-by-wall would be wrong")
    val secondRecord=SessionStore.entryById(c,second.id)!!
    expect(secondRecord.id==second.id&&secondRecord.study==11_000L&&secondRecord.clockChanged,"id receipt preserves monotonic study despite wall inversion")

    reset(c,store)
    expect(SessionStore.start(c,"Stopwatch","Process",1),"start stopwatch")
    val live=SessionStore.snapshot(c)!!
    FixtureClock.advance(42_123L)
    c.shared.edit().putString("last_started_id","stale").putString("last_started_subject","Wrong").apply()
    reload()
    val recovered=SessionStore.snapshot(c)!!
    expect(recovered.id==live.id&&recovered.elapsed==42_123L,"same-boot reload keeps exact elapsed")
    expect(c.shared.getString("last_started_id",null)==live.id&&c.shared.getString("last_started_subject",null)=="Process",
        "reloaded live SQL row restores committed configuration if preference edit was lost")
    FixtureClock.wall+=400*D
    expect(SessionStore.snapshot(c)!!.elapsed==42_123L,"manual wall date does not advance timer")
    FixtureClock.wall-=400*D
    FixtureClock.advance(17_876L)
    SessionStore.checkpointVisible(c)
    expect(saved().first==0L,"no checkpoint under minute")
    FixtureClock.advance(1)
    SessionStore.checkpointVisible(c)
    val cp=saved()
    expect(cp.first==60_000L,"visible 60 second checkpoint")
    FixtureClock.advance(59_999L)
    SessionStore.checkpointVisible(c)
    expect(saved()==cp,"no duplicate write before next minute")
    reload(true)
    FixtureClock.wall+=3*D
    expect(SessionStore.snapshot(c)==null,"reboot interrupts unknown running segment")
    expect(SessionStore.entryById(c,live.id)!!.study==60_000L&&SessionStore.entryById(c,live.id)!!.result=="Interrupted","only durable known work archived after reboot")
    expect(SessionStore.snapshot(c)==null&&SessionStore.entries(c).size==1,"repeated reload does not duplicate interrupted record")

    reset(c,store)
    expect(SessionStore.start(c,"Countdown","Paused",5),"start paused recovery")
    val p0=SessionStore.snapshot(c)!!
    FixtureClock.advance(6_777L)
    expect(SessionStore.pauseIfCurrent(c,p0.id,p0.sequence),"pause before reboot")
    reload(true);FixtureClock.wall+=D
    val p1=SessionStore.snapshot(c)!!
    expect(p1.paused&&p1.elapsed==6_777L&&p1.id==p0.id,"paused survives reboot without invented elapsed")
    expect(SessionStore.resumeIfCurrent(c,p1.id,p1.sequence),"resume on new boot")
    FixtureClock.advance(3_000L)
    val p2=SessionStore.snapshot(c)!!
    expect(p2.elapsed==9_777L,"new monotonic segment starts from saved pause")

    reset(c,store)
    expect(SessionStore.start(c,"Pomodoro","Break",1,1,2),"start pomodoro")
    val pom=SessionStore.snapshot(c)!!
    FixtureClock.advance(M)
    expect(SessionStore.snapshot(c)!!.phase.rest,"rest boundary exact")
    SessionStore.checkpointVisible(c)
    expect(saved().first==0L,"visible work checkpoint does not write during rest")
    SessionStore.checkpoint(c)
    expect(saved().first==M,"explicit phase transition checkpoint")
    FixtureClock.advance(30_000L);reload(true)
    expect(SessionStore.snapshot(c)==null&&SessionStore.entryById(c,pom.id)!!.study==M,"reboot during rest preserves work only")

    reset(c,store,"2026-01-01T23:59:30Z")
    expect(SessionStore.start(c,"Countdown","Midnight",1),"start before midnight")
    val midnight=SessionStore.snapshot(c)!!
    FixtureClock.advance(M)
    expect(SessionStore.snapshot(c)==null,"natural completion")
    val record=SessionStore.entryById(c,midnight.id)!!
    expect(record.day=="2026-01-02"&&record.study==M&&record.result=="Completed","finish-day semantics preserved")
    expect(SessionStore.lastWeek(c,FixtureClock.day())[FixtureClock.day()]==M&&SessionStore.dayCount(c,FixtureClock.day())==1L,"midnight totals once")
    expect(SessionStore.resultCounts(c,FixtureClock.day(),FixtureClock.day())==mapOf("Completed" to 1),"actual completion count")

    reset(c,store)
    expect(SessionStore.start(c,"Countdown","Lifecycle boundary",1),"start lifecycle completion")
    val nearDone=SessionStore.snapshot(c)!!
    FixtureClock.advance(M-500);SessionStore.checkpoint(c)
    expect(saved().first==M-500,"checkpoint just before completion")
    FixtureClock.advance(500);SessionStore.checkpoint(c)
    expect(SessionStore.entryById(c,nearDone.id)!!.study==M,"lifecycle checkpoint archives exact completion even under one second elapsed since prior write")

    reset(c,store)
    val subj="O'Brien); DROP TABLE journal;--"
    val injected=recordSession(c,subject=subj)
    recordSession(c,subject="English")
    expect(SessionStore.filteredEntries(c,subj,null,null,null).single().id==injected.id,"bound subject filter literal")
    expect(SessionStore.filteredEntries(c,null,"Countdown",FixtureClock.day(),FixtureClock.day()).size==2,"bounded date/mode intersection")
    expect(SessionStore.filteredEntries(c,null,null,null,null,1,1).size==1,"bounded offset")
    expect(SessionStore.entries(c).size==2,"history remains intact after literal SQL text")

    reset(c,store)
    val starts=java.util.Collections.synchronizedList(mutableListOf<Boolean>())
    val competitors=(1..12).map{thread{starts+=SessionStore.start(c,"Countdown","Subject $it",5)}};competitors.forEach{it.join()}
    expect(starts.count{it}==1,"twelve concurrent starts accepted exactly once")
    val one=SessionStore.snapshot(c)!!
    FixtureClock.advance(5000)
    val saves=java.util.Collections.synchronizedList(mutableListOf<Boolean>())
    val endings=(1..12).map{thread{saves+=SessionStore.endIfCurrent(c,one.id,one.sequence)}};endings.forEach{it.join()}
    expect(saves.count{it}==1&&SessionStore.entries(c).size==1,"twelve concurrent saves archive exactly once")

    reset(c,store)
    expect(SessionStore.start(c,"Countdown","Rollback",5),"start transaction failure fixture")
    val rollback=SessionStore.snapshot(c)!!
    FixtureClock.advance(8_000L)
    SQLiteDatabase("study_ledger_v1.db").use{
        it.execSQL("CREATE TRIGGER injected_archive_failure BEFORE DELETE ON live BEGIN SELECT RAISE(ABORT,'synthetic transaction failure'); END")
    }
    expect(runCatching{SessionStore.endIfCurrent(c,rollback.id,rollback.sequence)}.isFailure,"injected SQLite failure propagates")
    expect(SessionStore.snapshot(c)!!.id==rollback.id&&SessionStore.entries(c).isEmpty(),"failed archive rolls insert back and retains live row")
    SQLiteDatabase("study_ledger_v1.db").use{it.execSQL("DROP TRIGGER injected_archive_failure")}
    expect(SessionStore.endIfCurrent(c,rollback.id,rollback.sequence)&&SessionStore.entries(c).size==1,"retry archives exact timer once")
    expect(SessionStore.entryById(c,rollback.id)!!.study==8_000L,"transaction retry retains actual work")

    // Seed retention, then ordinary elapsed passage vs a wall-only jump.
    reset(c,store)
    val known=recordSession(c)
    store.prefs.edit().putBoolean("consented",true).putBoolean("protection_enabled",true).apply()
    store.recordIntervention("com.example.fixture","BLOCK")
    val origDay=FixtureClock.day()
    FixtureClock.advance(M);SessionStore.entries(c);store.interventionCountToday()
    val correctWall=FixtureClock.wall
    FixtureClock.wall+=400*D
    expect(SessionStore.retentionDeferred(c),"future date expiry is deferred")
    expect(SessionStore.entryById(c,known.id)!=null,"future date retains journal")
    reload()
    expect(SessionStore.retentionDeferred(c)&&SessionStore.entryById(c,known.id)!=null,"persisted evidence still rejects jump after cache/process reload")
    store.recordIntervention("com.example.fixture","BLOCK")
    FixtureClock.wall=correctWall
    expect(store.interventionHistory(90)[origDay]==1,"future date retains old intervention day")
    expect(!SessionStore.retentionDeferred(c),"restored clock resumes normal expiry")
    FixtureClock.advance(90*D)
    store.interventionCountToday()
    SQLiteDatabase("focus_private.db").use{
        expect(it.rawQuery("SELECT COUNT(*) FROM interventions WHERE day=?",arrayOf(origDay.toString())).use{q->q.moveToFirst();q.getInt(0)==0},"normal 90-day expiry remains")
    }
    expect(SessionStore.entryById(c,known.id)!=null,"journal retained before 365 days")
    FixtureClock.advance(275*D)
    c.shared.failCommits=true
    expect(SessionStore.retentionDeferred(c),"failed durable clock evidence write defers deletion")
    expect(SessionStore.entryById(c,known.id)!=null&&SessionStore.retentionDeferred(c),
        "failed commit's in-memory anchor cannot authorize expiry on repeated read")
    c.shared.failCommits=false
    expect(SessionStore.entryById(c,known.id)==null,"normal 365-day expiry remains after durable evidence")
    // Source-QA upgrade: legacy records exist but no prior retention preference. A
    // stable wrong absolute date at first launch must not authorize destructive expiry.
    reset(c,store)
    val legacyDay=FixtureClock.day()
    val legacyWall=FixtureClock.wall
    SQLiteDatabase("study_ledger_v1.db").use{
        it.execSQL("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",arrayOf("legacy",legacyWall,legacyWall,legacyDay.toString(),"Legacy","Countdown",M,"Completed"))
    }
    SQLiteDatabase("focus_private.db").use{
        it.execSQL("INSERT INTO interventions VALUES(?,?)",arrayOf(legacyDay.toString(),7))
    }
    FixtureClock.wall+=400*D;reload()
    expect(SessionStore.retentionDeferred(c)&&store.retentionDeferred(),"untrusted initial absolute date defers both legacy stores")
    FixtureClock.advance(M)
    expect(SessionStore.entryById(c,"legacy")!=null&&SessionStore.retentionDeferred(c),"stable erroneous migration date cannot erase old journal")
    store.prefs.edit().putBoolean("consented",true).putBoolean("protection_enabled",true).apply()
    store.recordIntervention("com.example.fixture","BLOCK")
    recordSession(c,subject="Incorrect wall new record")
    FixtureClock.advance(M)
    expect(SessionStore.entryById(c,"legacy")!=null&&store.retentionDeferred(),"new future-day rows cannot lift bootstrap ceiling")
    FixtureClock.wall=legacyWall+3*M
    expect(store.interventionHistory(90)[legacyDay]==7,"legacy intervention survives corrected date")
    SessionStore.entries(c);FixtureClock.advance(M)
    expect(!SessionStore.retentionDeferred(c)&&!store.retentionDeferred(),"plausible restored date can establish again")
    println("SESSION STORE ADVERSARIAL PASS: $passed assertions using actual Kotlin entry points + host SQLite")
}
