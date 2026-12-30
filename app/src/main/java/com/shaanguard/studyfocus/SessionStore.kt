package com.shaanguard.studyfocus

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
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
        when {
            saved<0L -> null
            paused -> saved
            !sameBoot||anchor<0L||now<anchor -> null
            else -> runCatching { Math.addExact(saved,now-anchor) }.getOrNull()
        }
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

/**
 * Local retention clock, separate from timer duration. Never use a future wall-date jump
 * as sole evidence for irreversible deletion. A powered-off interval is not measurable
 * offline; a large unobserved gap is deferred until the clock is consistent again.
 */
internal object RetentionClock {
    const val STABLE_MS=60_000L
    private const val DRIFT_MS=120_000L // normal small wall corrections are tolerated
    private const val MAX_UNOBSERVED_MS=24*60*60_000L
    data class Sample(val wall:Long,val elapsed:Long,val boot:String,val zone:String,val established:Boolean=false)
    data class Decision(val day:LocalDate?,val anchor:Sample?)
    private fun local(wall:Long,zone:String)=Instant.ofEpochMilli(wall).atZone(ZoneId.of(zone)).toLocalDate()
    private fun difference(a:Long,b:Long)=runCatching{Math.subtractExact(a,b)}.getOrNull()
    private fun close(a:Long,b:Long):Boolean {
        val delta=difference(a,b)?:return false
        return delta in -DRIFT_MS..DRIFT_MS
    }
    fun decide(old:Sample?,now:Sample):Decision = runCatching {
        if(now.elapsed<0L || now.boot.isBlank())return Decision(null,old)
        val currentDay=local(now.wall,now.zone)
        if(old==null)return Decision(null,now.copy(established=false))
        val wallDelta=difference(now.wall,old.wall)?:return Decision(null,old)
        val elapsedDelta=difference(now.elapsed,old.elapsed)?:return Decision(null,old)
        val agrees=elapsedDelta>=0L&&close(wallDelta,elapsedDelta)
        if(now.boot!=old.boot) {
            // A reboot may include unavailable powered-off time. Rebase only a bounded,
            // plausible gap (or matching monotonic evidence in process-key fallback).
            // This is not an independent wall-clock verification; large gaps stay deferred.
            val bound=runCatching{Math.addExact(now.elapsed,MAX_UNOBSERVED_MS)}.getOrNull()
            val minimum=(now.elapsed-DRIFT_MS).coerceAtLeast(0L)
            val knownBoot=now.boot.startsWith("boot:")&&old.boot.startsWith("boot:")
            val plausibleReboot=knownBoot&&bound!=null&&wallDelta in minimum..bound
            if(if(knownBoot)!plausibleReboot else !agrees)return Decision(null,old)
            return Decision(null,now.copy(established=false))
        }
        if(!agrees)return Decision(null,old)
        if(!old.established&&elapsedDelta<STABLE_MS)return Decision(null,old)
        val projected=Math.addExact(old.wall,elapsedDelta)
        // Use the earlier projected/observed dates, also in the previous time zone.
        // A normal zone change must not expire an extra day on the transition.
        val priorZoneDay=local(projected,old.zone)
        val projectedDay=local(projected,now.zone)
        val day=minOf(currentDay,projectedDay,priorZoneDay)
        val baseDay=local(old.wall,old.zone)
        // Keep the older zone's cutoff until both local dates actually agree.
        // Repeated reads immediately after a timezone jump cannot lift the guard.
        val anchorZone=if(currentDay==projectedDay&&currentDay==priorZoneDay)now.zone else old.zone
        val refresh=!old.established || day>baseDay || anchorZone!=old.zone
        Decision(day,if(refresh)now.copy(wall=minOf(now.wall,projected),zone=anchorZone,established=true)else old)
    }.getOrElse{Decision(null,old)}
}

/** Shared, preference-backed observation for the two local retention windows.
 * No scheduling, network, added permission or per-tick writes. Clock evidence affects expiry
 * only: not app protection, timer elapsed time, explicit reset, or the current day's totals. */
internal object LocalRetention {
    private const val KEY="local_retention_clock_v1_"
    private const val BOOTSTRAP="local_retention_bootstrap_day_v1_"
    private val process=UUID.randomUUID().toString()
    private var bootKey:String?=null
    @Synchronized fun boot(c:Context):String = bootKey ?: run {
        val count=runCatching { Settings.Global.getInt(c.contentResolver,Settings.Global.BOOT_COUNT) }.getOrNull()
        (if(count==null||count<0) "process:$process" else "boot:$count").also{bootKey=it}
    }
    private fun decode(value:String?):RetentionClock.Sample? = runCatching {
        val parts=value?.split('|')?:return null
        require(parts.size==5&&parts[2].isNotBlank()&&parts[4] in setOf("0","1"))
        val result=RetentionClock.Sample(parts[0].toLong(),parts[1].toLong(),parts[2],ZoneId.of(parts[3]).id,parts[4]=="1")
        require(result.elapsed>=0L);result
    }.getOrNull()
    private data class Failed(val value:String,val before:RetentionClock.Sample?)
    private val failures=mutableMapOf<String,Failed>()
    /** Each dataset bootstraps independently from the same policy; reading counters cannot
     * certify the absolute date for an older, not-yet-opened study ledger (or vice versa). */
    @Synchronized fun day(c:Context,prefs:SharedPreferences,domain:String,days:Int,
        existingRange:()->Pair<LocalDate?,LocalDate?>):LocalDate? {
        require(domain=="journal"||domain=="interventions")
        val key=KEY+domain
        val raw=runCatching{prefs.getString(key,null)}.getOrNull()
        // Android commit failure may still have changed the process-local map.
        val failure=failures[key]?.takeIf{it.value==raw}
        if(failure==null)failures.remove(key)
        val before=if(failure!=null)failure.before else decode(raw)
        val sample=RetentionClock.Sample(System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot(c),ZoneId.systemDefault().id)
        if(before==null) {
            // Older releases did not carry a retention anchor. A stable but initially
            // erroneous future date cannot prove that already-existing records expired.
            val (oldest,newest)=runCatching{existingRange()}.getOrElse{return null}
            val today=Instant.ofEpochMilli(sample.wall).atZone(ZoneId.of(sample.zone)).toLocalDate()
            val capKey=BOOTSTRAP+domain
            val previousCap=runCatching{prefs.getString(capKey,null)?.let(LocalDate::parse)}.getOrNull()
            val cap=previousCap?:newest
            if(previousCap==null&&cap!=null) {
                if(!runCatching{prefs.edit().putString(capKey,cap.toString()).commit()}.getOrDefault(false))return null
            }
            // New records made on an incorrect future date cannot lift the original
            // bootstrap ceiling. Do not seed from an absolute date that would erase
            // pre-existing old rows, even after a minute of otherwise stable uptime.
            if(cap!=null&&today>cap.plusDays(1))return null
            if(oldest!=null&&oldest<today.minusDays((days-1).toLong()))return null
        }
        val decision=RetentionClock.decide(before,sample)
        val anchor=decision.anchor
        if(anchor!=null&&anchor!=before) {
            // Rare durable metadata checkpoint. If it fails, defer destructive expiry.
            val encoded="${anchor.wall}|${anchor.elapsed}|${anchor.boot}|${anchor.zone}|${if(anchor.established)1 else 0}"
            if(!runCatching{prefs.edit().putString(key,encoded).commit()}.getOrDefault(false)){
                failures[key]=Failed(encoded,before)
                return null
            }
            failures.remove(key)
        }
        return decision.day
    }
}

data class FocusSnapshot(val mode:String,val subject:String,val paused:Boolean,val elapsed:Long,
    val phase:FocusTimeline.Phase,val rounds:Int,val startWall:Long,val id:String="",val sequence:Long=0L)
data class FocusEntry(val start:Long,val end:Long,val day:String,val subject:String,val mode:String,
    val study:Long,val result:String,val id:String="") {
    // Absolute timestamps use device wall time; a backwards adjustment is not negative study.
    val clockChanged:Boolean get()=end<start
}
data class ExamPlan(val id:Long,val subject:String,val day:LocalDate,val goalMinutes:Int)

data class WeeklyBlock(val id:Long,val subject:String,val weekday:Int,val atMinute:Int,val length:Int)

object SessionStore {
    private data class Live(val id:String,val mode:String,val subject:String,val work:Long,val brk:Long,
        val rounds:Int,val start:Long,val saved:Long,val anchor:Long,val boot:String,val paused:Boolean)
    private class Ledger(c:Context):SQLiteOpenHelper(c,"study_ledger_v1.db",null,3) {
        override fun onCreate(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE live(slot INTEGER PRIMARY KEY CHECK(slot=1),id TEXT,mode TEXT,subject TEXT,work INTEGER,brk INTEGER,rounds INTEGER,start INTEGER,saved INTEGER,anchor INTEGER,boot TEXT,paused INTEGER)")
            db.execSQL("CREATE TABLE journal(id TEXT PRIMARY KEY,start INTEGER,ended INTEGER,day TEXT,subject TEXT,mode TEXT,study INTEGER,result TEXT)")
            db.execSQL("CREATE INDEX journal_days ON journal(day)")
            db.execSQL("CREATE INDEX journal_ends ON journal(ended)")
            addPlans(db)
            addTimetable(db)
        }
        // Never recycle deleted planner row IDs: a stale edit/action checks the identity
        // and its old contents. AUTOINCREMENT makes delete/recreate a new record even
        // when the user retypes the same values. No study record is stored in the sequence.
        private fun addPlans(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE plans(id INTEGER PRIMARY KEY AUTOINCREMENT,subject TEXT NOT NULL,day TEXT NOT NULL,goal INTEGER NOT NULL)")
        }
        private fun addTimetable(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE weekly(id INTEGER PRIMARY KEY AUTOINCREMENT,subject TEXT NOT NULL,weekday INTEGER NOT NULL CHECK(weekday BETWEEN 1 AND 7),at_min INTEGER NOT NULL CHECK(at_min BETWEEN 0 AND 1439),length INTEGER NOT NULL CHECK(length BETWEEN 1 AND 180))")
        }
        override fun onUpgrade(db: SQLiteDatabase,oldVersion:Int,newVersion:Int) {
            if(newVersion!=3 || oldVersion !in 1..2)error("Unknown focus ledger migration: $oldVersion to $newVersion")
            // SQLiteOpenHelper wraps onUpgrade and user_version in one transaction.
            // Keep existing explicit IDs, move every planner row, leave live/journal
            // tables untouched. If any step fails, SQLite rolls back the upgrade.
            db.execSQL("ALTER TABLE plans RENAME TO plans_identity_legacy")
            addPlans(db)
            db.execSQL("INSERT INTO plans(id,subject,day,goal) SELECT id,subject,day,goal FROM plans_identity_legacy")
            db.execSQL("DROP TABLE plans_identity_legacy")
            if(oldVersion==2) {
                db.execSQL("ALTER TABLE weekly RENAME TO weekly_identity_legacy")
                addTimetable(db)
                db.execSQL("INSERT INTO weekly(id,subject,weekday,at_min,length) SELECT id,subject,weekday,at_min,length FROM weekly_identity_legacy")
                db.execSQL("DROP TABLE weekly_identity_legacy")
            } else addTimetable(db)
        }
    }
    // Keep unreadable legacy dates recoverable instead of guessing a filing day
    // from ended_epoch_ms in the current time zone. SQL checks only run after an
    // indexed range comparison. +0 days normalizes values such as April 31.
    private const val CALENDAR_DAY="(length(day)=10 AND date(day,'+0 days')=day)"
    private fun datedRange(from:LocalDate?,through:LocalDate?):String =
        if((from==null||from.year in 0..9999)&&(through==null||through.year in 0..9999))
            " AND $CALENDAR_DAY" else ""
    internal fun storedDay(text:String?):LocalDate? = if(text==null)null else try {
        LocalDate.parse(text).takeIf{it.toString()==text}
    } catch(_:java.time.format.DateTimeParseException){null}
    private var ledger:Ledger?=null
    private var lastPrune:LocalDate?=null
    private fun ledgerDb(c:Context):SQLiteDatabase=(ledger?:Ledger(c.applicationContext).also{ledger=it}).writableDatabase
    private fun retentionDay(c:Context,db:SQLiteDatabase):LocalDate?=LocalRetention.day(c,FocusStore.get(c).prefs,"journal",365){
        db.rawQuery("SELECT (SELECT day FROM journal ORDER BY day ASC LIMIT 1),(SELECT day FROM journal ORDER BY day DESC LIMIT 1)",null).use{q->
            check(q.moveToFirst())
            (if(q.isNull(0))null else LocalDate.parse(q.getString(0))) to (if(q.isNull(1))null else LocalDate.parse(q.getString(1)))
        }
    }
    private fun db(c:Context):SQLiteDatabase {
        val db=ledgerDb(c)
        val trustedDay=retentionDay(c,db)
        if(trustedDay!=null&&lastPrune!=trustedDay) {
            db.execSQL("DELETE FROM journal WHERE day < ? AND $CALENDAR_DAY",arrayOf<Any>(trustedDay.minusDays(364).toString()))
            lastPrune=trustedDay
        }
        return db
    }
    private var cached:Live?=null
    private var loaded=false
    private fun boot(c:Context)=LocalRetention.boot(c)
    @Synchronized fun retentionDeferred(c:Context):Boolean=retentionDay(c,ledgerDb(c))==null
    private fun read(c:Context):Live? {
        if(!loaded) {
            cached=db(c).rawQuery("SELECT id,mode,subject,work,brk,rounds,start,saved,anchor,boot,paused FROM live WHERE slot=1",null).use { x ->
                if(!x.moveToFirst()) null else Live(x.getString(0),x.getString(1),x.getString(2),x.getLong(3),x.getLong(4),x.getInt(5),x.getLong(6),x.getLong(7),x.getLong(8),x.getString(9),x.getInt(10)!=0)
            }
            loaded=true
            // A kill between the live SQL commit and the noncritical repeat-plan edit
            // still leaves the exact configuration in the durable live row.
            cached?.let{l->
                if(FocusStore.get(c).prefs.getString("last_started_id",null)!=l.id)rememberStart(c,l)
            }
        }
        return cached
    }
    private fun rememberStart(c:Context,l:Live) {
        val prefs=FocusStore.get(c).prefs
        prefs.edit().putString("last_started_id",l.id).putString("last_started_mode",l.mode).putString("last_started_subject",l.subject)
            .putInt("last_started_work",(l.work/FocusTimeline.MINUTE).toInt()).putInt("last_started_rest",(l.brk/FocusTimeline.MINUTE).toInt())
            .putInt("last_started_rounds",l.rounds).putLong("session_seq",prefs.getLong("session_seq",0L)+1).apply()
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
            // Preserve the just-finished record even when wall time is uncertain.
            // Normal expiration occurs on a subsequent validated local-date boundary.
            db.insertOrThrow("journal",null,v)
            check(db.delete("live","slot=1 AND id=?",arrayOf(l.id))==1)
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
        return FocusSnapshot(l.mode,l.subject,l.paused,e,p,l.rounds,l.start,l.id,
            FocusStore.get(c).prefs.getLong("session_seq",0L))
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
        val live=Live(UUID.randomUUID().toString(),mode,subject.trim().ifEmpty{"Independent study"},
            workMinutes*FocusTimeline.MINUTE,restMinutes*FocusTimeline.MINUTE,if(mode=="Pomodoro")rounds else 1,System.currentTimeMillis(),0,SystemClock.elapsedRealtime(),boot(c),false)
        write(c,live,false)
        // A repeat plan means the last committed start, never an unsaved edit/failed start.
        rememberStart(c,live)
        return true
    }
    private fun checkpoint(c:Context,minimum:Long,workOnly:Boolean,includeEarnedWorkAtRest:Boolean=false){
        val l=read(c)?:return
        if(l.paused)return
        val now=SystemClock.elapsedRealtime()
        val e=FocusTimeline.elapsed(l.saved,l.anchor,now,l.boot==boot(c),false)
        if(e==null){snapshot(c);return}
        if(workOnly&&e-l.saved<minimum)return
        val p=phase(l,e)
        if(p.completed){snapshot(c);return}
        if(e-l.saved<minimum)return
        if(workOnly&&((p.rest&&!includeEarnedWorkAtRest)||p.study-phase(l,l.saved).study<minimum))return
        write(c,l.copy(saved=e,anchor=now),false)
    }
    /** Lifecycle/phase transition; no scheduled background work. */
    @Synchronized fun checkpoint(c:Context)=checkpoint(c,1000L,false)
    /** Existing visible 1 Hz display tick only, at most one write per minute of advancing work.
     * Abrupt reboot still cannot restore uncheckpointed or powered-off time. */
    @Synchronized fun checkpointVisible(c:Context)=checkpoint(c,FocusTimeline.MINUTE,true)

    /** Today already refreshes at visible minute/phase boundaries. Its refresh may
     * first observe earned work after a rest begins; a pure rest never earns a write. */
    @Synchronized fun checkpointDashboard(c:Context)=checkpoint(c,FocusTimeline.MINUTE,true,true)

    private fun current(c:Context,id:String,sequence:Long):FocusSnapshot?=
        snapshot(c)?.takeIf{id.isNotBlank()&&it.id==id&&it.sequence==sequence}
    // Recheck identity and revision inside the same monitor as mutation; a stale
    // dialog/callback cannot pause, resume or save a different newly started timer.
    @Synchronized fun pauseIfCurrent(c:Context,id:String,sequence:Long):Boolean {
        val s=current(c,id,sequence)?:return false
        val l=read(c)?:return false
        if(l.paused)return false
        write(c,l.copy(saved=s.elapsed,paused=true))
        return true
    }
    @Synchronized fun resumeIfCurrent(c:Context,id:String,sequence:Long):Boolean {
        current(c,id,sequence)?:return false
        val l=read(c)?:return false
        if(!l.paused)return false
        write(c,l.copy(anchor=SystemClock.elapsedRealtime(),boot=boot(c),paused=false))
        return true
    }
    @Synchronized fun endIfCurrent(c:Context,id:String,sequence:Long):Boolean {
        val s=current(c,id,sequence)?:return false
        val l=read(c)?:return false
        archive(c,l,s.elapsed,System.currentTimeMillis(),"Ended")
        return true
    }
    @Synchronized fun pause(c:Context) { snapshot(c)?.let{pauseIfCurrent(c,it.id,it.sequence)} }
    @Synchronized fun resume(c:Context) { snapshot(c)?.let{resumeIfCurrent(c,it.id,it.sequence)} }
    @Synchronized fun end(c:Context) { snapshot(c)?.let{endIfCurrent(c,it.id,it.sequence)} }
    /** A study day earns one minute or more. Give the current day until midnight. */
    @Synchronized fun streak(c:Context,today:LocalDate):Int =
        db(c).rawQuery("SELECT day FROM journal WHERE day BETWEEN ? AND ? GROUP BY day HAVING SUM(study)>=60000 ORDER BY day DESC",
            arrayOf(today.minusDays(364).toString(),today.toString())).use{q->
            var n=0
            var expected=today
            while(q.moveToNext()){
                val day=storedDay(q.getString(0))?:continue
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
        db(c).rawQuery("SELECT subject,SUM(study) AS minutes_ms FROM journal WHERE day BETWEEN ? AND ?${datedRange(from,through)} GROUP BY subject ORDER BY minutes_ms DESC,subject LIMIT 10",
            arrayOf(from.toString(),through.toString())).use{q ->
            buildList {while(q.moveToNext())add(q.getString(0) to q.getLong(1))}
        }

    private fun entry(q:android.database.Cursor)=FocusEntry(q.getLong(0),q.getLong(1),q.getString(2).orEmpty(),
        q.getString(3),q.getString(4),q.getLong(5),q.getString(6),q.getString(7))
    /** Receipt is the exact archived timer, not "newest" by potentially changed wall clock. */
    @Synchronized fun entryById(c:Context,id:String):FocusEntry? {
        if(id.isBlank())return null
        return db(c).rawQuery("SELECT start,ended,day,subject,mode,study,result,id FROM journal WHERE id=?",arrayOf(id)).use{
            if(it.moveToFirst())entry(it)else null
        }
    }
    @Synchronized fun entries(c:Context,limit:Int=20,offset:Int=0):List<FocusEntry> {
        snapshot(c)
        val max=limit.coerceIn(1,10_000)
        return db(c).rawQuery("SELECT start,ended,day,subject,mode,study,result,id FROM journal ORDER BY ended DESC, rowid DESC LIMIT $max OFFSET ${offset.coerceAtLeast(0)}",null).use { q ->
            buildList{while(q.moveToNext())add(entry(q))}
        }
    }
    /** Bounded filter, with data values bound separately from its fixed SQL clauses. */
    @Synchronized fun filteredEntries(c:Context,subject:String?,mode:String?,from:LocalDate?,through:LocalDate?,
        limit:Int=13,offset:Int=0):List<FocusEntry> {
        snapshot(c)
        val clauses=mutableListOf<String>();val args=mutableListOf<String>()
        if(!subject.isNullOrBlank()){clauses+="subject=?";args+=subject}
        if(!mode.isNullOrBlank()){clauses+="mode=?";args+=mode}
        if(from!=null){clauses+="day>=?";args+=from.toString()}
        if(through!=null){clauses+="day<=?";args+=through.toString()}
        val where=(if(clauses.isEmpty())"" else " WHERE "+clauses.joinToString(" AND "))+
            (if(from!=null||through!=null)datedRange(from,through) else "")
        args+=limit.coerceIn(1,100).toString();args+=offset.coerceAtLeast(0).toString()
        return db(c).rawQuery("SELECT start,ended,day,subject,mode,study,result,id FROM journal$where ORDER BY ended DESC,rowid DESC LIMIT ? OFFSET ?",args.toTypedArray()).use{
            buildList{while(it.moveToNext())add(entry(it))}
        }
    }
    @Synchronized fun resultCounts(c:Context,from:LocalDate,through:LocalDate):Map<String,Int> {
        snapshot(c)
        return db(c).rawQuery("SELECT result,COUNT(*) FROM journal WHERE day BETWEEN ? AND ?${datedRange(from,through)} GROUP BY result",
            arrayOf(from.toString(),through.toString())).use{
            buildMap{while(it.moveToNext())put(it.getString(0),it.getInt(1))}
        }
    }
    /** Daily attribution is explicitly by finish date in the local zone at the time we filed it. */
    @Synchronized fun lastWeek(c:Context,today:LocalDate=LocalDate.now()):Map<LocalDate,Long> {
        snapshot(c)
        val date=today.minusDays(6)
        val totals=(0..6).associate{date.plusDays(it.toLong()) to 0L}.toMutableMap()
        db(c).rawQuery("SELECT day,SUM(study) FROM journal WHERE day BETWEEN ? AND ? GROUP BY day",arrayOf(date.toString(),today.toString())).use{
            while(it.moveToNext()){val day=storedDay(it.getString(0))?:continue;if(day in totals)totals[day]=it.getLong(1)}
        }
        return totals
    }
    internal data class UndatedExam(val id:Long,val subject:String,val rawDay:String,val goal:Int)
    internal data class ExamRows(val dated:List<ExamPlan>,val undated:List<UndatedExam>)
    // The database permits arbitrary non-null TEXT. Quarantine only the individual
    // unparseable date; a database/schema read failure is not an empty dataset.
    @Synchronized internal fun examRows(c:Context):ExamRows =
        db(c).rawQuery("SELECT id,subject,day,goal FROM plans ORDER BY day,id",null).use { q ->
            val dated=mutableListOf<ExamPlan>();val undated=mutableListOf<UndatedExam>()
            while(q.moveToNext()){
                val id=q.getLong(0);val subject=q.getString(1);val raw=q.getString(2);val goal=q.getInt(3)
                val day=try{LocalDate.parse(raw)}catch(_:java.time.format.DateTimeParseException){null}
                if(day==null)undated+=UndatedExam(id,subject,raw,goal) else dated+=ExamPlan(id,subject,day,goal)
            }
            ExamRows(dated,undated)
        }
    @Synchronized fun plans(c:Context):List<ExamPlan> = examRows(c).dated
    // Explicit picker confirmation is the only recovery write. A stale editor
    // cannot overwrite a concurrently changed/recreated record or another field.
    @Synchronized internal fun correctExamDate(c:Context,expected:UndatedExam,day:LocalDate) {
        val changed=db(c).update("plans",ContentValues().apply{put("day",day.toString())},
            "id=? AND subject=? AND day=? AND goal=?",arrayOf(expected.id.toString(),expected.subject,expected.rawDay,expected.goal.toString()))
        check(changed==1){"This exam plan changed. Refresh and try again."}
    }
    @Synchronized fun addPlan(c:Context,subject:String,day:LocalDate,goal:Int):Long {
        require(subject.trim().length in 1..72 && goal in 1..180)
        val data=db(c)
        val count=data.rawQuery("SELECT COUNT(*) FROM plans",null).use{check(it.moveToFirst());it.getLong(0)}
        require(count<50){"Keep up to 50 exam plans; remove a finished one first."}
        return data.insertOrThrow("plans",null,ContentValues().apply{put("subject",subject.trim());put("day",day.toString());put("goal",goal)})
    }
    /** Edit one existing row without replacing its identity or touching timer history. */
    @Synchronized fun updatePlan(c:Context,expected:ExamPlan,subject:String,day:LocalDate,goal:Int) {
        require(expected.id>0 && subject.trim().length in 1..72 && goal in 1..180)
        val changed=db(c).update("plans",ContentValues().apply{put("subject",subject.trim());put("day",day.toString());put("goal",goal)},
            "id=? AND subject=? AND day=? AND goal=?",arrayOf(expected.id.toString(),expected.subject,expected.day.toString(),expected.goalMinutes.toString()))
        check(changed==1){"This exam plan changed. Refresh and try again."}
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
    /** Preserve the existing slot id (including when its day/time changes). */
    @Synchronized fun updateBlock(c:Context,expected:WeeklyBlock,subject:String,weekday:Int,atMinute:Int,length:Int) {
        require(expected.id>0 && subject.trim().length in 1..72 && weekday in 1..7 && atMinute in 0..1439 && length in 1..180)
        val changed=db(c).update("weekly",ContentValues().apply{put("subject",subject.trim());put("weekday",weekday);put("at_min",atMinute);put("length",length)},
            "id=? AND subject=? AND weekday=? AND at_min=? AND length=?",arrayOf(expected.id.toString(),expected.subject,expected.weekday.toString(),expected.atMinute.toString(),expected.length.toString()))
        check(changed==1){"This weekly slot changed. Refresh and try again."}
    }
    @Synchronized fun removeBlock(c:Context,id:Long){db(c).delete("weekly","id=?",arrayOf(id.toString()))}
    @Synchronized fun clearHistory(c:Context){snapshot(c);db(c).delete("journal",null,null)}
    @Synchronized fun clearAll(c:Context){
        val db=db(c);db.beginTransaction()
        try{for(t in listOf("live","journal","plans","weekly"))db.delete(t,null,null);db.setTransactionSuccessful()}finally{db.endTransaction()}
        loaded=true;cached=null;notifyChange(c)
    }
    /** Export completed timer records and plans; deliberately no system app usage or app rules. */
    @Synchronized fun exportJson(c:Context):String = exportRecords(c).json

    internal data class ExportedRecords(val json:String,val hasWarnings:Boolean)
    /** Recovery must not depend on parsing an otherwise readable stored date. */
    @Synchronized internal fun exportRecords(c:Context):ExportedRecords {
        snapshot(c)
        val j=JSONArray()
        var invalidSessionDays=0
        db(c).rawQuery("SELECT start,ended,day,subject,mode,study,result FROM journal ORDER BY ended,rowid",null).use{
            while(it.moveToNext()){
                val rawDay=it.getString(2)
                if(storedDay(rawDay)==null)invalidSessionDays++
                j.put(JSONObject().put("started_epoch_ms",it.getLong(0)).put("ended_epoch_ms",it.getLong(1))
                .put("finish_local_day",rawDay ?: JSONObject.NULL).put("subject",it.getString(3)).put("mode",it.getString(4))
                .put("work_timer_ms",it.getLong(5)).put("result",it.getString(6)))
            }
        }
        val p=JSONArray()
        var invalidExamDays=0
        // The legacy schema accepts non-null date TEXT. Validate for a warning,
        // but keep the exact recorded value even when it cannot form a LocalDate.
        // Do not rewrite/drop a stored plan or hide unreadable database errors.
        db(c).rawQuery("SELECT subject,day,goal FROM plans ORDER BY day,id",null).use {
            while(it.moveToNext()){
                val day=it.getString(1)
                try{LocalDate.parse(day)}catch(_:java.time.format.DateTimeParseException){invalidExamDays++}
                p.put(JSONObject().put("subject",it.getString(0)).put("exam_day",day).put("study_block_minutes",it.getInt(2)))
            }
        }
        val w=JSONArray()
        timetable(c).forEach{w.put(JSONObject().put("subject",it.subject).put("iso_weekday",it.weekday).put("start_local_minute",it.atMinute).put("duration_minutes",it.length))}
        val archive=JSONObject().put("weekly_blocks",w).put("format","study-focus-ledger-v2").put("exported_at",Instant.now().toString()).put("sessions",j).put("exam_plans",p)
        // The usual v2 payload is unchanged. Add recovery information only
        // for abnormal, readable values; no record identifiers or private text.
        val warnings=JSONArray()
        if(invalidExamDays>0)warnings.put(JSONObject()
            .put("code","invalid_exam_day").put("count",invalidExamDays)
            .put("message","Some stored exam dates are invalid. Original values were kept."))
        if(invalidSessionDays>0)warnings.put(JSONObject()
            .put("code","invalid_session_day").put("count",invalidSessionDays)
            .put("message","Some session study days are missing or invalid. Original values were kept; these rows cannot be assigned to a day."))
        if(warnings.length()>0)archive.put("warnings",warnings)
        return ExportedRecords(archive.toString(2),warnings.length()>0)
    }
}
