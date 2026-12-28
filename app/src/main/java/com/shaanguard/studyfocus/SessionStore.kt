package com.shaanguard.studyfocus

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Pure duration arithmetic. Intervals are half open: at 25:00 a rest starts, not one tick later. */
object FocusTimeline {
    const val MINUTE = 60_000L
    const val STOP_CAP = 12L * 60 * MINUTE
    /** Only monotonic time from the same known boot can advance an active segment. */
    fun elapsed(saved:Long, anchor:Long, now:Long, sameBoot:Boolean, paused:Boolean):Long? =
        when { paused -> saved; !sameBoot||now<anchor -> null; else -> saved+(now-anchor) }
    data class Phase(val round:Int, val rest:Boolean, val completed:Boolean, val remaining:Long,
                     val study:Long, val length:Long, val total:Long)
    fun at(mode:String, work:Long, rest:Long, rounds:Int, elapsed:Long):Phase {
        require(mode in setOf("Countdown","Pomodoro","Stopwatch") && work>0 && rest>0 && rounds in 1..8)
        val n=if(mode=="Pomodoro") rounds else 1
        val w=if(mode=="Stopwatch") STOP_CAP else work
        val all=w*n + rest*(n-1)
        val e=elapsed.coerceIn(0,all)
        if(e==all) return Phase(n,false,true,0,w*n,w,all)
        val cycle=w+rest
        val index=(e/cycle).toInt().coerceAtMost(n-1)
        val offset=e-index*cycle
        val isRest=offset>=w
        return Phase(index+1,isRest,false,if(isRest) cycle-offset else w-offset,
            index*w + minOf(w,offset),if(isRest) rest else w,all)
    }
}

data class FocusSnapshot(val mode:String,val subject:String,val paused:Boolean,val elapsed:Long,
    val phase:FocusTimeline.Phase,val rounds:Int,val startWall:Long)
data class FocusEntry(val start:Long,val end:Long,val day:String,val subject:String,val mode:String,
    val study:Long,val result:String)
data class ExamPlan(val id:Long,val subject:String,val day:LocalDate,val goalMinutes:Int)

data class WeeklyBlock(val id:Long,val subject:String,val weekday:Int,val atMinute:Int,val length:Int)

object SessionStore {
    private data class Live(val id:String,val mode:String,val subject:String,val work:Long,val brk:Long,
        val rounds:Int,val start:Long,val saved:Long,val anchor:Long,val boot:String,val paused:Boolean)
    private class Ledger(c:Context):SQLiteOpenHelper(c,"study_ledger_v1.db",null,2) {
        override fun onCreate(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE live(slot INTEGER PRIMARY KEY CHECK(slot=1),id TEXT,mode TEXT,subject TEXT,work INTEGER,brk INTEGER,rounds INTEGER,start INTEGER,saved INTEGER,anchor INTEGER,boot TEXT,paused INTEGER)")
            db.execSQL("CREATE TABLE journal(id TEXT PRIMARY KEY,start INTEGER,ended INTEGER,day TEXT,subject TEXT,mode TEXT,study INTEGER,result TEXT)")
            db.execSQL("CREATE INDEX journal_days ON journal(day)")
            db.execSQL("CREATE INDEX journal_ends ON journal(ended)")
            db.execSQL("CREATE TABLE plans(id INTEGER PRIMARY KEY,subject TEXT NOT NULL,day TEXT NOT NULL,goal INTEGER NOT NULL)")
            addTimetable(db)
        }
        private fun addTimetable(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE weekly(id INTEGER PRIMARY KEY,subject TEXT NOT NULL,weekday INTEGER NOT NULL CHECK(weekday BETWEEN 1 AND 7),at_min INTEGER NOT NULL CHECK(at_min BETWEEN 0 AND 1439),length INTEGER NOT NULL CHECK(length BETWEEN 1 AND 180))")
        }
        override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
            if(oldVersion==1 && newVersion==2) addTimetable(db) else error("Unknown focus ledger migration: $oldVersion to $newVersion")
        }
    }
    private var ledger:Ledger?=null
    private var lastPrune:LocalDate?=null
    private fun db(c:Context):SQLiteDatabase {
        val db=(ledger?:Ledger(c.applicationContext).also{ledger=it}).writableDatabase
        val today=LocalDate.now()
        if(lastPrune!=today) {
            db.execSQL("DELETE FROM journal WHERE day < ?",arrayOf<Any>(today.minusDays(364).toString()))
            lastPrune=today
        }
        return db
    }
    private var cached:Live?=null
    private var loaded=false
    private val process=UUID.randomUUID().toString()
    private var bootKey:String?=null
    private fun boot(c:Context):String = bootKey ?: run {
        val count=runCatching { Settings.Global.getInt(c.contentResolver,Settings.Global.BOOT_COUNT) }.getOrNull()
        (if(count==null||count<0) "process:$process" else "boot:$count").also{bootKey=it}
    }
    private fun read(c:Context):Live? {
        if(!loaded) {
            cached=db(c).rawQuery("SELECT id,mode,subject,work,brk,rounds,start,saved,anchor,boot,paused FROM live WHERE slot=1",null).use { x ->
                if(!x.moveToFirst()) null else Live(x.getString(0),x.getString(1),x.getString(2),x.getLong(3),x.getLong(4),x.getInt(5),x.getLong(6),x.getLong(7),x.getLong(8),x.getString(9),x.getInt(10)!=0)
            }
            loaded=true
        }
        return cached
    }
    private fun notifyChange(c:Context) {
        val p=FocusStore.get(c).prefs
        p.edit().putLong("session_seq",p.getLong("session_seq",0)+1).apply()
    }
    private fun write(c:Context,l:Live,notify:Boolean=true) {
        val v=ContentValues().apply {
            put("slot",1);put("id",l.id);put("mode",l.mode);put("subject",l.subject);put("work",l.work);put("brk",l.brk)
            put("rounds",l.rounds);put("start",l.start);put("saved",l.saved);put("anchor",l.anchor);put("boot",l.boot);put("paused",if(l.paused)1 else 0)
        }
        db(c).insertWithOnConflict("live",null,v,SQLiteDatabase.CONFLICT_REPLACE).also{check(it!=-1L)}
        cached=l; loaded=true; if(notify)notifyChange(c)
    }
    private fun phase(l:Live,amount:Long)=FocusTimeline.at(l.mode,l.work,l.brk,l.rounds,amount)
    private fun archive(c:Context,l:Live,spent:Long,ended:Long,reason:String) {
        val db=db(c)
        val date=Instant.ofEpochMilli(ended).atZone(ZoneId.systemDefault()).toLocalDate()
        val v=ContentValues().apply {
            put("id",l.id);put("start",l.start);put("ended",ended);put("day",date.toString());put("subject",l.subject)
            put("mode",l.mode);put("study",phase(l,spent).study);put("result",reason)
        }
        db.beginTransaction()
        try {
            if(!date.isBefore(LocalDate.now().minusDays(364))) db.insertOrThrow("journal",null,v)
            db.delete("live","slot=1",null)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        cached=null; loaded=true; notifyChange(c)
    }
    @Synchronized fun snapshot(c:Context):FocusSnapshot? {
        val l=read(c)?:return null
        val now=SystemClock.elapsedRealtime()
        val e=FocusTimeline.elapsed(l.saved,l.anchor,now,l.boot==boot(c),l.paused)
        if(e==null){
            // Do not invent study time while rebooted. Keep only previously saved work, fail open.
            archive(c,l,l.saved,System.currentTimeMillis(),"Interrupted");return null
        }
        val p=phase(l,e)
        if(p.completed) {
            val finishWall=System.currentTimeMillis()-(e-p.total).coerceAtLeast(0L)
            archive(c,l,p.total,finishWall,if(l.mode=="Stopwatch")"Time cap" else "Completed");return null
        }
        return FocusSnapshot(l.mode,l.subject,l.paused,e,p,l.rounds,l.start)
    }
    fun active(c:Context):Boolean=snapshot(c)?.let{!it.paused&&!it.phase.rest}?:false
    fun remainingMs(c:Context):Long=snapshot(c)?.let{if(it.paused)0L else if(it.mode=="Stopwatch") -1L else it.phase.remaining}?:0L
    fun nextBoundaryMs(c:Context):Long?=snapshot(c)?.let{if(it.paused)null else it.phase.remaining}
    fun summary(c:Context):String=snapshot(c)?.let { "${it.subject} · ${if(it.paused)"paused" else if(it.phase.rest)"break" else it.mode}" }?:"No session running"
    @Synchronized fun start(c:Context,mode:String,subject:String,workMinutes:Int=25,restMinutes:Int=5,rounds:Int=4):Boolean {
        require(mode in setOf("Countdown","Pomodoro","Stopwatch"))
        require(workMinutes in 1..180 && restMinutes in 1..30 && rounds in 1..8)
        require(mode!="Pomodoro" || workMinutes*rounds+restMinutes*(rounds-1)<=1440)
        require(subject.trim().length<=72)
        if(snapshot(c)!=null) return false
        write(c,Live(UUID.randomUUID().toString(),mode,subject.trim().ifEmpty{"Independent study"},
            workMinutes*FocusTimeline.MINUTE,restMinutes*FocusTimeline.MINUTE,if(mode=="Pomodoro")rounds else 1,System.currentTimeMillis(),0,SystemClock.elapsedRealtime(),boot(c),false))
        return true
    }
    /** Once when the user leaves the visible dial; never a periodic disk write. */
    @Synchronized fun checkpoint(c:Context){
        val l=read(c)?:return
        if(l.paused)return
        val now=SystemClock.elapsedRealtime()
        val e=FocusTimeline.elapsed(l.saved,l.anchor,now,l.boot==boot(c),false)
        if(e==null || phase(l,e).completed){snapshot(c);return}
        if(e-l.saved>=1000L)write(c,l.copy(saved=e,anchor=now),false)
    }
    @Synchronized fun pause(c:Context) {
        val s=snapshot(c)?:return
        val l=read(c)?:return
        if(!l.paused)write(c,l.copy(saved=s.elapsed,paused=true))
    }
    @Synchronized fun resume(c:Context) {
        val l=read(c)?:return
        if(l.paused)write(c,l.copy(anchor=SystemClock.elapsedRealtime(),boot=boot(c),paused=false))
    }
    @Synchronized fun end(c:Context) {
        val s=snapshot(c)?:return
        val l=read(c)?:return
        archive(c,l,s.elapsed,System.currentTimeMillis(),"Ended")
    }
    /** A study day earns one minute or more. Give the current day until midnight. */
    @Synchronized fun streak(c:Context,today:LocalDate):Int =
        db(c).rawQuery("SELECT day FROM journal WHERE day BETWEEN ? AND ? GROUP BY day HAVING SUM(study)>=60000 ORDER BY day DESC",
            arrayOf(today.minusDays(364).toString(),today.toString())).use{q->
            var n=0
            var expected=today
            while(q.moveToNext()){
                val day=LocalDate.parse(q.getString(0))
                if(n==0&&day==today.minusDays(1))expected=day
                if(day!=expected)break
                n++;expected=expected.minusDays(1)
            }
            n
        }

    @Synchronized fun dayCount(c:Context,day:LocalDate):Long =
        android.database.DatabaseUtils.longForQuery(db(c),"SELECT COUNT(*) FROM journal WHERE day=?",arrayOf(day.toString()))

    /** A bounded result even for journals containing thousands of distinct subjects. */
    @Synchronized fun subjects(c:Context,from:LocalDate,through:LocalDate):List<Pair<String,Long>> =
        db(c).rawQuery("SELECT subject,SUM(study) AS minutes_ms FROM journal WHERE day BETWEEN ? AND ? GROUP BY subject ORDER BY minutes_ms DESC,subject LIMIT 10",
            arrayOf(from.toString(),through.toString())).use{q ->
            buildList {while(q.moveToNext())add(q.getString(0) to q.getLong(1))}
        }

    @Synchronized fun entries(c:Context,limit:Int=20,offset:Int=0):List<FocusEntry> {
        snapshot(c)
        val max=limit.coerceIn(1,10_000)
        return db(c).rawQuery("SELECT start,ended,day,subject,mode,study,result FROM journal ORDER BY ended DESC, rowid DESC LIMIT $max OFFSET ${offset.coerceAtLeast(0)}",null).use { q ->
            val a=mutableListOf<FocusEntry>()
            while(q.moveToNext())a+=FocusEntry(q.getLong(0),q.getLong(1),q.getString(2),q.getString(3),q.getString(4),q.getLong(5),q.getString(6))
            a
        }
    }
    /** Daily attribution is explicitly by finish date in the local zone at the time we filed it. */
    @Synchronized fun lastWeek(c:Context,today:LocalDate=LocalDate.now()):Map<LocalDate,Long> {
        snapshot(c)
        val date=today.minusDays(6)
        val totals=(0..6).associate{date.plusDays(it.toLong()) to 0L}.toMutableMap()
        db(c).rawQuery("SELECT day,SUM(study) FROM journal WHERE day BETWEEN ? AND ? GROUP BY day",arrayOf(date.toString(),today.toString())).use{
            while(it.moveToNext())totals[LocalDate.parse(it.getString(0))]=it.getLong(1)
        }
        return totals
    }
    @Synchronized fun plans(c:Context):List<ExamPlan> = db(c).rawQuery("SELECT id,subject,day,goal FROM plans ORDER BY day,id",null).use {
        val a=mutableListOf<ExamPlan>();while(it.moveToNext())a+=ExamPlan(it.getLong(0),it.getString(1),LocalDate.parse(it.getString(2)),it.getInt(3));a
    }
    @Synchronized fun addPlan(c:Context,subject:String,day:LocalDate,goal:Int):Long {
        require(subject.trim().length in 1..72 && goal in 1..180)
        require(plans(c).size<50){"Keep up to 50 exam plans; remove a finished one first."}
        return db(c).insertOrThrow("plans",null,ContentValues().apply{put("subject",subject.trim());put("day",day.toString());put("goal",goal)})
    }
    @Synchronized fun removePlan(c:Context,id:Long){db(c).delete("plans","id=?",arrayOf(id.toString()))}
    @Synchronized fun timetable(c:Context):List<WeeklyBlock> = db(c).rawQuery("SELECT id,subject,weekday,at_min,length FROM weekly ORDER BY weekday,at_min,id",null).use {
        val a=mutableListOf<WeeklyBlock>();while(it.moveToNext())a+=WeeklyBlock(it.getLong(0),it.getString(1),it.getInt(2),it.getInt(3),it.getInt(4));a
    }
    @Synchronized fun addBlock(c:Context,subject:String,weekday:Int,atMinute:Int,length:Int):Long {
        require(subject.trim().length in 1..72 && weekday in 1..7 && atMinute in 0..1439 && length in 1..180)
        require(timetable(c).size<50){"Keep up to 50 weekly blocks; remove one first."}
        return db(c).insertOrThrow("weekly",null,ContentValues().apply{put("subject",subject.trim());put("weekday",weekday);put("at_min",atMinute);put("length",length)})
    }
    @Synchronized fun removeBlock(c:Context,id:Long){db(c).delete("weekly","id=?",arrayOf(id.toString()))}
    @Synchronized fun clearHistory(c:Context){snapshot(c);db(c).delete("journal",null,null)}
    @Synchronized fun clearAll(c:Context){
        val db=db(c);db.beginTransaction()
        try{for(t in listOf("live","journal","plans","weekly"))db.delete(t,null,null);db.setTransactionSuccessful()}finally{db.endTransaction()}
        loaded=true;cached=null;notifyChange(c)
    }
    /** Export completed timer records and plans; deliberately no system app usage or app rules. */
    @Synchronized fun exportJson(c:Context):String {
        snapshot(c)
        val j=JSONArray()
        db(c).rawQuery("SELECT start,ended,day,subject,mode,study,result FROM journal ORDER BY ended,rowid",null).use{
            while(it.moveToNext())j.put(JSONObject().put("started_epoch_ms",it.getLong(0)).put("ended_epoch_ms",it.getLong(1))
                .put("finish_local_day",it.getString(2)).put("subject",it.getString(3)).put("mode",it.getString(4))
                .put("work_timer_ms",it.getLong(5)).put("result",it.getString(6)))
        }
        val p=JSONArray()
        plans(c).forEach{p.put(JSONObject().put("subject",it.subject).put("exam_day",it.day.toString()).put("study_block_minutes",it.goalMinutes))}
        val w=JSONArray()
        timetable(c).forEach{w.put(JSONObject().put("subject",it.subject).put("iso_weekday",it.weekday).put("start_local_minute",it.atMinute).put("duration_minutes",it.length))}
        return JSONObject().put("weekly_blocks",w).put("format","study-focus-ledger-v2").put("exported_at",Instant.now().toString()).put("sessions",j).put("exam_plans",p).toString(2)
    }
}
