package com.shaanguard.studyfocus

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import android.os.Process
import android.os.UserManager
import java.time.LocalDate
import java.time.ZonedDateTime

class FocusStore private constructor(context: Context) {
    private val app = context.applicationContext
    val prefs: SharedPreferences = app.getSharedPreferences("focus_settings", Context.MODE_PRIVATE)
    private val helper = object : SQLiteOpenHelper(app, "focus_private.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE rules(
                id INTEGER PRIMARY KEY AUTOINCREMENT, pkg TEXT NOT NULL, label TEXT NOT NULL,
                mode TEXT NOT NULL, minutes INTEGER NOT NULL, delay_secs INTEGER NOT NULL,
                start_min INTEGER NOT NULL, end_min INTEGER NOT NULL, days INTEGER NOT NULL,
                enabled INTEGER NOT NULL, during_focus INTEGER NOT NULL, target TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX rules_pkg ON rules(pkg)")
            // Counts per local calendar date only; no raw browsing, app launches or screen content.
            db.execSQL("CREATE TABLE interventions(day TEXT PRIMARY KEY NOT NULL, n INTEGER NOT NULL CHECK(n>=0))")
        }
        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            pruneCounters(db)
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            throw IllegalStateException("Missing database migration from v$oldVersion to v$newVersion")
        }
    }

    companion object {
        @Volatile private var INSTANCE: FocusStore? = null
        fun get(context: Context): FocusStore = INSTANCE ?: synchronized(this) {
            INSTANCE ?: FocusStore(context).also { INSTANCE = it }
        }
        const val RULES_REVISION = "rules_revision"
    }

    private val cols = arrayOf("id","pkg","label","mode","minutes","delay_secs","start_min","end_min","days","enabled","during_focus","target")
    fun rules(): List<Rule> = helper.readableDatabase.query("rules", cols, null, null, null, null, "id ASC").use { c ->
        val result = mutableListOf<Rule>()
        while (c.moveToNext()) result += Rule(c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
            c.getInt(4), c.getInt(5), c.getInt(6), c.getInt(7), c.getInt(8), c.getInt(9) != 0,
            c.getInt(10) != 0, c.getString(11))
        result
    }

    private fun changed() {
        prefs.edit().putLong(RULES_REVISION, prefs.getLong(RULES_REVISION, 0L) + 1L).apply()
    }

    @Synchronized fun saveRule(rule: Rule): Long {
        Rules.validate(rule, app.packageName)
        val v = ContentValues(11).apply {
            put("pkg", rule.packageName); put("label", rule.label.trim()); put("mode", rule.mode)
            put("minutes", rule.minutes); put("delay_secs", rule.delaySeconds)
            put("start_min", rule.startMinute); put("end_min", rule.endMinute); put("days", rule.daysMask)
            put("enabled", if (rule.enabled) 1 else 0); put("during_focus", if (rule.duringFocus) 1 else 0)
            put("target", rule.target.trim())
        }
        val db = helper.writableDatabase
        val id = if (rule.id == 0L) db.insertOrThrow("rules", null, v) else {
            require(db.update("rules", v, "id=?", arrayOf(rule.id.toString())) == 1) { "Rule no longer exists" }
            rule.id
        }
        changed()
        return id
    }

    /**
     * Release only an exact previously saved enabled field rule. Old rule formats may now
     * be invalid, but removing an existing opt-in must not require revalidating or editing it.
     * The single SQLite UPDATE compares every persisted field and cannot enable/replace a rule.
     */
    @Synchronized fun turnOffSavedRule(expected: Rule): Boolean {
        if(expected.id <= 0L || !expected.enabled || expected.mode !in ContentRules.fields) return false
        val count=helper.writableDatabase.update("rules",ContentValues(1).apply{put("enabled",0)},
            "id=? AND enabled=1 AND pkg=? AND label=? AND mode=? AND minutes=? AND delay_secs=? AND "+
                "start_min=? AND end_min=? AND days=? AND during_focus=? AND target=?",
            arrayOf(expected.id.toString(),expected.packageName,expected.label,expected.mode,
                expected.minutes.toString(),expected.delaySeconds.toString(),expected.startMinute.toString(),
                expected.endMinute.toString(),expected.daysMask.toString(),if(expected.duringFocus) "1" else "0",expected.target))
        if(count!=1)return false
        changed()
        return true
    }

    @Synchronized fun deleteRule(id: Long) {
        if (id > 0 && helper.writableDatabase.delete("rules","id=?", arrayOf(id.toString())) > 0) changed()
    }
    @Synchronized fun clearRules() {
        if (helper.writableDatabase.delete("rules", null, null) > 0) changed()
    }

    // Process-local generation is enough: queued tasks do not survive process death.
    // Capture BEFORE enqueueing an asynchronous count, so it cannot revive erased history.
    private val interventionEpoch = InterventionEpoch()
    fun interventionGeneration(): Long = interventionEpoch.current

    /** Neither argument is persisted. Count only real, consented interventions. */
    @Synchronized fun recordIntervention(pkg: String, category: String, generation: Long = interventionGeneration()) {
        if (!interventionEpoch.accepts(generation, prefs.getBoolean("consented", false),
                prefs.getBoolean("protection_enabled", false))) return
        if (Rules.isEssential(pkg, app.packageName) || category.isBlank()) return
        val now = LocalDate.now()
        val db = countersDb(true)
        db.beginTransaction()
        try {
            val arg = arrayOf<Any>(now.toString())
            db.execSQL("INSERT OR IGNORE INTO interventions(day,n) VALUES(?,0)", arg)
            db.execSQL("UPDATE interventions SET n=min(n+1,2147483647) WHERE day=?", arg)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // Pruning is a date observation, not an enforcement decision. Shared clock
    // fence also protects 365-day timer history against irreversible future jumps.
    @Volatile private var lastCounterPrune:LocalDate?=null
    private fun counterRetentionDay(db:SQLiteDatabase):LocalDate?=LocalRetention.day(app,prefs,"interventions",90){
        db.rawQuery("SELECT (SELECT day FROM interventions ORDER BY day ASC LIMIT 1),(SELECT day FROM interventions ORDER BY day DESC LIMIT 1)",null).use{q->
            check(q.moveToFirst())
            (if(q.isNull(0))null else LocalDate.parse(q.getString(0))) to (if(q.isNull(1))null else LocalDate.parse(q.getString(1)))
        }
    }
    fun retentionDeferred():Boolean=counterRetentionDay(helper.readableDatabase)==null
    private fun pruneCounters(db:SQLiteDatabase) {
        val day=counterRetentionDay(db)
        if(day!=null&&!db.isReadOnly&&day!=lastCounterPrune){
            db.execSQL("DELETE FROM interventions WHERE day < ?",arrayOf<Any>(day.minusDays(89).toString()))
            lastCounterPrune=day
        }
    }
    private fun countersDb(writable:Boolean=false):SQLiteDatabase {
        val db=if(writable)helper.writableDatabase else helper.readableDatabase
        pruneCounters(db)
        return db
    }
    fun interventionCountToday(): Int = countersDb().rawQuery(
        "SELECT n FROM interventions WHERE day=?", arrayOf(LocalDate.now().toString())
    ).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Sparse local counts for up to 90 days. No invented historical rows. */
    fun interventionHistory(days: Int = 7): Map<LocalDate, Int> {
        require(days in 1..90)
        val end = LocalDate.now()
        val out = linkedMapOf<LocalDate, Int>()
        countersDb().rawQuery("SELECT day,n FROM interventions WHERE day BETWEEN ? AND ? ORDER BY day",
            arrayOf(end.minusDays(days.toLong()-1).toString(), end.toString())).use {
            while (it.moveToNext()) out[LocalDate.parse(it.getString(0))] = it.getInt(1)
        }
        return out
    }
    @Synchronized fun clearInterventions() {
        interventionEpoch.invalidate()
        helper.writableDatabase.delete("interventions", null, null)
    }
}

/** On-demand Android usage evidence; no network, cached screen data, alarm or observer.
 * Empty/unavailable observation streams are reported as null rather than manufactured zeroes.
 * When possible, a pre-midnight window seeds open activities. As Android retains limited events,
 * these are estimates; simultaneous apps can each accrue time. */
object UsageReader {
    @Suppress("DEPRECATION")
    fun hasAccess(context: Context): Boolean = try {
        val ops = context.getSystemService(AppOpsManager::class.java)
        if (ops == null) false else {
            val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            ) else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            mode == AppOpsManager.MODE_ALLOWED
        }
    } catch (_: RuntimeException) { false }

    fun today(context: Context): Map<String, Long>? = read(context, null)
    fun usedTodayMs(context: Context, pkg: String): Long? {
        if (pkg.isBlank()) return null
        val obs = read(context, pkg) ?: return null
        return obs[pkg] ?: 0L
    }

    private fun read(context: Context, target: String?): Map<String, Long>? {
        if (!hasAccess(context)) return null
        return try {
            if (context.getSystemService(UserManager::class.java)?.isUserUnlocked != true) return null
            val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
            val now = ZonedDateTime.now()
            val midnight = now.toLocalDate().atStartOfDay(now.zone)
            val end = now.toInstant().toEpochMilli()
            val start = midnight.toInstant().toEpochMilli()
            val since=midnight.minusHours(6).toInstant().toEpochMilli()
            // Filter at source on Android 15+. Keep screen, keyguard and boot events
            // from all packages, including those outside the target application.
            val events = (if(Build.VERSION.SDK_INT>=35){
                val query=android.app.usage.UsageEventsQuery.Builder(since,end)
                    .setEventTypes(1,2,23,15,16,17,18,26,27).build()
                manager.queryEvents(query)
            }else manager.queryEvents(since,end))?:return null
            val evidence = UsageAccumulator(start, end)
            val event = UsageEvents.Event()
            var usable = false
            while (events.hasNextEvent() && events.getNextEvent(event)) {
                val kind = event.eventType
                if (kind == 1 || kind == 2 || kind == 23) {
                    // Unrelated activity records prove the OS answer is reachable, not that
                    // this package had zero use. A delayed/missing target record remains unknown.
                    if (target != null && event.packageName != target) continue
                    // For enforcement, a lone PAUSED/STOPPED record with no observed
                    // start cannot establish zero duration. Positive reconstructed
                    // intervals are accepted below as estimates.
                    if ((target == null || kind == 1) && event.timeStamp >= start &&
                        event.timeStamp < end && !event.packageName.isNullOrEmpty()) usable = true
                }
                evidence.step(event.timeStamp, kind, event.packageName, event.className)
            }
            val data = evidence.finish()
            if (usable || data.isNotEmpty()) data
            else if (target != null && evidence.atDayStartInForeground(target)) mapOf(target to 0L)
            else null
        } catch (_: RuntimeException) { null }
    }
}
