package com.shaanguard.studyfocus

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import android.text.format.DateFormat
import java.util.Date
import java.util.UUID

/**
 * An explicit, temporary, app-owned quiet rule. It does not read notifications,
 * modify global DND configuration or change other applications' rules.
 * Android 15 provides owned-rule state; older devices use system DND controls.
 */
internal data class QuietRecord(
    val token: String, val id: String?, val boot: Int, val started: Long,
    val targetElapsed: Long, val targetWall: Long
)
internal data class QuietRule(val id: String, val token: String?, val active: Boolean?)
internal data class QuietStatus(
    val supported: Boolean, val access: Boolean, val readable: Boolean,
    val record: QuietRecord? = null, val rules: List<QuietRule> = emptyList(),
    val accessKnown: Boolean = true
) {
    val marked get() = rules.filter { it.token != null }
    val hasRule get() = record != null || marked.isNotEmpty()
    val actual get() = record?.let { r -> marked.firstOrNull { it.id == r.id && it.token == r.token }?.active }
    val canStart get() = supported && access && readable && !hasRule
}

/** The real controller uses this port; deterministic host tests exercise the same decisions. */
internal interface QuietPort {
    fun supported(): Boolean
    fun access(): Boolean
    fun record(): QuietRecord?
    fun save(record: QuietRecord?): Boolean
    fun rules(): List<QuietRule>
    fun create(token: String): String?
    fun activate(id: String, token: String): Boolean
    fun remove(id: String, token: String): Boolean
    fun schedule(record: QuietRecord): Boolean
    fun cancel(token: String)
    fun boot(): Int
    fun elapsed(): Long
    fun wall(): Long
}

internal class QuietControl(private val p: QuietPort) {
    companion object {
        const val DURATION = 25L * 60 * 1000
        // Session identity is only a random non-personal identifier, never notification data.
        fun tokenValid(token: String) = runCatching { UUID.fromString(token).toString() == token }.getOrDefault(false)
        /** Some legacy Android Modes implementations report only condition state,
         * ignoring a user override; don't assert activation on those builds. */
        fun readActivation(enabled: Boolean, userManaged: Boolean, state: Int): Boolean? =
            if (!enabled) false else if (!userManaged) null else when (state) {
                Condition.STATE_TRUE -> true
                Condition.STATE_FALSE -> false
                else -> null
            }
        // The 25-minute contract and non-wakeup alarm both use the same-boot elapsed
        // clock. A change to civil time must not shorten or extend a live rule.
        fun remaining(r: QuietRecord, boot: Int, elapsed: Long): Long? {
            if (boot < 0 || boot != r.boot || r.started < 0 || elapsed < r.started ||
                r.started > Long.MAX_VALUE - DURATION || r.targetElapsed != r.started + DURATION) return null
            return if (elapsed >= r.targetElapsed) 0 else r.targetElapsed - elapsed
        }
        private fun expired(r: QuietRecord, boot: Int, elapsed: Long): Boolean =
            (remaining(r, boot, elapsed) ?: 0L) == 0L
    }

    fun status(): QuietStatus {
        val supported = p.supported()
        val record = p.record()
        if (!supported) return QuietStatus(false, false, false, record)
        val access = runCatching { p.access() }.getOrNull()
            ?: return QuietStatus(true, false, false, record, accessKnown = false)
        if (!access) return QuietStatus(true, false, false, record)
        val rules = runCatching { p.rules() }.getOrNull()
        return QuietStatus(true, true, rules != null, record, rules.orEmpty())
    }

    /** Clear only our temporary rule(s), not the device's DND or another rule. */
    fun stop(expected: QuietStatus? = null): Boolean {
        val s = status()
        if (!s.supported || !s.access || !s.readable) return false
        // A Stop dialog describes a snapshot. An alarm, another activity or Android Modes
        // can change that snapshot before the user taps. Compare only temporary identities,
        // not activation or list order; unrelated modes must never invalidate a valid Stop.
        if (expected != null) {
            fun identities(status: QuietStatus) = status.marked.map { it.id to it.token }.toSet()
            if (!expected.readable || !expected.hasRule || expected.record != s.record ||
                identities(expected) != identities(s)) return false
        }
        // If a remembered id is visible but its ownership marker is not, never mutate it
        // and retain recovery information instead of claiming success.
        if (s.record?.id != null && s.rules.any { it.id == s.record.id && it.token != s.record.token }) return false
        for (r in s.marked) {
            val token = r.token ?: continue
            if (!p.remove(r.id, token)) return false
            p.cancel(token)
        }
        val remaining = runCatching { p.rules() }.getOrNull() ?: return false
        if (remaining.any { it.token != null || it.id == s.record?.id }) return false
        s.record?.let { p.cancel(it.token) }
        return p.save(null)
    }

    /** The local reset leaves these independent recovery prefs intact on failure. */
    fun stopForReset(): Boolean {
        val s = status()
        if (!s.supported) return true
        if (!s.access) return !s.hasRule
        if (!s.readable) return false
        return !s.hasRule || stop()
    }

    /** Automatic recovery must identify exactly one temporary token. Never turn a
     * stale alarm, lost record, edited marker or duplicate into broad rule deletion. */
    private fun recoverToken(s: QuietStatus, token: String): Boolean {
        if (!s.supported || !s.access || !s.readable || !tokenValid(token)) return false
        val record = s.record
        if (record != null && record.token != token) return false
        val matches = s.marked.filter { it.token == token }
        if (matches.size > 1) return false
        val match = matches.singleOrNull()
        val expectedId = record?.id
        if (expectedId != null && ((match != null && match.id != expectedId) ||
                s.rules.any { it.id == expectedId && it.token != token })) return false
        if (record == null && match == null) return false
        if (match != null && !p.remove(match.id,token)) return false
        val remaining = runCatching { p.rules() }.getOrNull() ?: return false
        if (remaining.any { it.token == token || it.id == expectedId || it.id == match?.id }) return false
        p.cancel(token)
        return record == null || p.save(null)
    }

    fun reconcile() {
        val s = status()
        if (!s.supported || !s.access || !s.readable) return
        val record = s.record
        if (record == null) {
            // One identifiable orphan may be recovered; several are ambiguous and
            // require the user's explicit Stop action or Android Modes.
            s.marked.singleOrNull()?.token?.let { recoverToken(s,it) }
            return
        }
        if (record.id == null || expired(record, p.boot(), p.elapsed()) ||
            s.rules.none { it.id == record.id && it.token == record.token })
            recoverToken(s,record.token)
        // A valid current rule is untouched, including when the user deactivates it.
    }

    fun expiry(token: String) {
        val s = status()
        val r = s.record
        // An older alarm cannot end a newer session. If the record was lost, the
        // immutable unexported alarm's exact token can still recover its one orphan.
        // Inexact alarms may be late; never attempt another activation or schedule.
        if (r == null || (token == r.token && expired(r,p.boot(),p.elapsed())))
            recoverToken(s,token)
    }

    fun start(token: String): Boolean {
        if (!tokenValid(token) || !status().canStart) return false
        val now = p.elapsed()
        val wall = p.wall()
        val boot = p.boot()
        if (boot < 0 || now < 0 || now > Long.MAX_VALUE - DURATION ||
            wall <= 0 || wall > Long.MAX_VALUE - DURATION) return false
        var r = QuietRecord(token, null, boot, now, now+DURATION, wall+DURATION)
        // Durable intent precedes creating a system rule; its exact id is recorded before
        // activation. An interrupted start stays inactive or has verifiable recovery metadata.
        if (!p.save(r)) return false
        val id = runCatching { p.create(token) }.getOrNull()
        if (id.isNullOrBlank()) {
            recoverToken(status(),token)
            return false
        }
        r = r.copy(id=id)
        if (!p.save(r) || !p.schedule(r) || !p.activate(id,token)) {
            // If access was revoked mid-operation, preserve the record for native recovery.
            recoverToken(status(),token)
            return false
        }
        return true
    }
}

internal class AndroidQuietPort(private val c: Context) : QuietPort {
    private val prefs = c.getSharedPreferences("notification_quiet_v1", Context.MODE_PRIVATE)
    private val nm get() = c.getSystemService(NotificationManager::class.java)
    private val config get() = ComponentName(c, MainActivity::class.java)
    private val alarm get() = c.getSystemService(AlarmManager::class.java)

    override fun supported() = Build.VERSION.SDK_INT >= 35
    override fun access() = supported() && checkNotNull(nm).isNotificationPolicyAccessGranted
    override fun elapsed() = SystemClock.elapsedRealtime()
    override fun wall() = System.currentTimeMillis()
    override fun boot(): Int = runCatching {
        Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT)
    }.getOrDefault(-1)

    private fun uri(token: String): Uri = Uri.Builder().scheme("condition").authority(c.packageName)
        .appendPath("student-focus-quiet-v1").appendPath(token).build()
    private fun token(rule: AutomaticZenRule): String? {
        val u = rule.conditionId ?: return null
        val t = u.lastPathSegment ?: return null
        return t.takeIf { QuietControl.tokenValid(it) && u == uri(it) && rule.configurationActivity == config }
    }

    override fun record(): QuietRecord? = runCatching {
        val token = prefs.getString("token", null)?.takeIf(QuietControl::tokenValid) ?: return null
        QuietRecord(token, prefs.getString("id", null), prefs.getInt("boot",-1),
            prefs.getLong("started",-1),prefs.getLong("target_elapsed",-1),prefs.getLong("target_wall",-1))
    }.getOrNull()

    override fun save(record: QuietRecord?): Boolean = runCatching {
        prefs.edit().clear().apply {
            if (record != null) {
                putString("token",record.token); putString("id",record.id)
                putInt("boot",record.boot); putLong("started",record.started)
                putLong("target_elapsed",record.targetElapsed); putLong("target_wall",record.targetWall)
            }
        }.commit()
    }.getOrDefault(false)

    override fun rules(): List<QuietRule> {
        check(supported() && access())
        val n = checkNotNull(nm)
        return n.automaticZenRules.map { (id, rule) ->
            val t = token(rule)
            // The system returns only this app's own rules. Inspect activation for our
            // specific temporary rule only; treat unknown or inaccessible state as unknown.
            val state = if (t == null) null else if (!rule.isEnabled) false else runCatching {
                QuietControl.readActivation(rule.isEnabled, n.areAutomaticZenRulesUserManaged(),
                    n.getAutomaticZenRuleState(id))
            }.getOrNull()
            QuietRule(id,t,state)
        }
    }

    // The exact disclosed policy, not the device's potentially more restrictive DND
    // settings. Compare the returned rule before requesting activation.
    private fun quietPolicy(): ZenPolicy = ZenPolicy.Builder()
        .allowAlarms(true).allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).allowRepeatCallers(true)
        .allowMessages(ZenPolicy.PEOPLE_TYPE_STARRED)
        .allowConversations(ZenPolicy.CONVERSATION_SENDERS_IMPORTANT)
        .allowMedia(true).allowSystem(true).allowPriorityChannels(true)
        .allowReminders(true).allowEvents(true).showAllVisualEffects().build()

    override fun create(token: String): String? = runCatching {
        check(supported() && access() && QuietControl.tokenValid(token))
        val rule = AutomaticZenRule.Builder("Student Focus · Quiet time",uri(token))
            .setConfigurationActivity(config).setEnabled(true).setManualInvocationAllowed(false)
            .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            .setZenPolicy(quietPolicy()).build()
        nm?.addAutomaticZenRule(rule)
    }.getOrNull()

    override fun activate(id: String, token: String): Boolean = runCatching {
        check(supported() && access())
        val n = checkNotNull(nm)
        val rule = n.getAutomaticZenRule(id) ?: return false
        // A system/user edit or an unrecognized policy between create and activate
        // must never be activated as if it were the disclosed calls/alarms policy.
        check(token(rule) == token && rule.isEnabled &&
            rule.interruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY &&
            rule.zenPolicy == quietPolicy())
        n.setAutomaticZenRuleState(id,Condition(uri(token),"Student Focus quiet time",
            Condition.STATE_TRUE,Condition.SOURCE_USER_ACTION))
        true // Request accepted does not establish global DND state or notification delivery.
    }.getOrDefault(false)

    override fun remove(id: String, token: String): Boolean = runCatching {
        check(supported() && access())
        val n = checkNotNull(nm)
        val rule = n.getAutomaticZenRule(id) ?: return true
        check(token(rule) == token)
        if (!n.removeAutomaticZenRule(id)) return false
        n.getAutomaticZenRule(id) == null
    }.getOrDefault(false)

    private fun expiryIntent(token: String) = Intent(c,QuietExpiryReceiver::class.java)
        .setAction(c.packageName+".QUIET_EXPIRE_V1").setData(uri(token))

    override fun schedule(record: QuietRecord): Boolean = runCatching {
        val a = checkNotNull(alarm)
        val pi = PendingIntent.getBroadcast(c,0,expiryIntent(record.token),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // One best-effort, inexact non-wakeup alarm. No exact-alarm access, no periodic
        // work, no boot receiver. Android can postpone/cancel this alarm.
        a.set(AlarmManager.ELAPSED_REALTIME,record.targetElapsed,pi)
        true
    }.getOrDefault(false)

    override fun cancel(token: String) {
        runCatching {
            val pi = PendingIntent.getBroadcast(c,0,expiryIntent(token),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) { alarm?.cancel(pi); pi.cancel() }
        }
    }

    internal fun intentToken(intent: Intent): String? {
        if (intent.action != c.packageName+".QUIET_EXPIRE_V1") return null
        val u = intent.data ?: return null
        return u.lastPathSegment?.takeIf { QuietControl.tokenValid(it) && u == uri(it) }
    }
}

/** Only an explicit immutable PendingIntent can reach this unexported receiver. */
class QuietExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationFocus.expiry(context,intent)
    }
}

object NotificationFocus {
    private fun control(c: Context) = QuietControl(AndroidQuietPort(c.applicationContext))

    @Synchronized fun reconcile(c: Context) {
        if (Build.VERSION.SDK_INT >= 35) runCatching { control(c).reconcile() }
    }

    @Synchronized fun stopForReset(c: Context): Boolean =
        runCatching { control(c).stopForReset() }.getOrDefault(false)

    @Synchronized internal fun expiry(c: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT < 35) return
        runCatching {
            val port = AndroidQuietPort(c.applicationContext)
            port.intentToken(intent)?.let { QuietControl(port).expiry(it) }
        }
        // No retry loop. If access or removal fails, recovery metadata remains; a
        // foreground reopen or the user's own Android Modes controls can resolve it.
    }

    private fun summary(c: Context,s: QuietStatus): String {
        if (!s.supported) return "Open Android Do Not Disturb and choose its timer."
        if (!s.accessKnown) return "Android DND access unverified · check Android Modes. Student Focus cannot confirm quiet status."
        if (!s.access) return if (s.hasRule) "Access revoked · check Android Modes to end quiet time." else "Optional Android access required. Quiet status is unverified; check Android Modes. No notification contents read."
        if (!s.readable) return "Rule status unverified · use Android Modes."
        if (!s.hasRule) return "Quiet now · 25-minute target. Requested rule allows calls and alarms; user edits and other Android modes may apply."
        // Reproject the remaining duration when the controls are opened; do not show
        // the civil-time snapshot from before a manual or automatic clock correction.
        val target = s.record?.let { record ->
            val port = AndroidQuietPort(c)
            val remaining = QuietControl.remaining(record, port.boot(), port.elapsed()) ?: return@let null
            val wall = port.wall()
            if (remaining <= 0 || wall <= 0 || wall > Long.MAX_VALUE - remaining) null
            else DateFormat.getTimeFormat(c).format(Date(wall + remaining))
        }
        val state = when (s.actual) { true -> "Quiet rule active"; false -> "Quiet rule inactive"; null -> "Rule state unverified" }
        return if (target != null) "$state · target $target. Stop anytime." else "$state · check Android Modes."
    }

    @Synchronized fun settingsSummary(c: Context): String =
        summary(c,control(c).status())

    private fun launch(a: Activity, i: Intent) = runCatching { a.startActivity(i); true }.getOrDefault(false)
    private fun nativeSettings(a: Activity, s: QuietStatus) {
        val id = s.marked.singleOrNull()?.id
        val opened = if (Build.VERSION.SDK_INT >= 35 && id != null) launch(a,
            Intent(Settings.ACTION_AUTOMATIC_ZEN_RULE_SETTINGS).putExtra(Settings.EXTRA_AUTOMATIC_ZEN_RULE_ID,id)) else false
        if (!opened && !launch(a,Intent("android.settings.ZEN_MODE_SETTINGS")) &&
            !launch(a,Intent(Settings.ACTION_SOUND_SETTINGS))) {
            AlertDialog.Builder(a).setTitle("Android settings").setMessage("Open Android Quick Settings or Modes / Do Not Disturb. You can end Student Focus quiet time there.").setPositiveButton("OK",null).show()
        }
    }

    fun showControls(a: Activity, changed: () -> Unit = {}) {
        val s = control(a).status()
        val dialog = AlertDialog.Builder(a).setTitle("Quiet notifications")
            .setNegativeButton("Close",null)
        fun result(ok: Boolean, success: String, failure: String) {
            changed()
            AlertDialog.Builder(a).setTitle(if (ok) "Quiet notifications" else "Check Android settings")
                .setMessage(if (ok) success else failure)
                .setNeutralButton("Android settings") { _,_ -> nativeSettings(a,control(a).status()) }
                .setPositiveButton("OK",null).show()
        }
        when {
            !s.supported -> dialog.setMessage(
                "Use Android's own Do Not Disturb controls and timer. Student Focus does not change global DND on this Android version.")
                .setPositiveButton("Android settings") { _,_ -> nativeSettings(a,s) }
            !s.accessKnown -> dialog.setMessage(summary(a,s))
                .setPositiveButton("Android settings") { _,_ -> nativeSettings(a,s) }
            !s.access -> dialog.setMessage(summary(a,s)+"\n\nDND access is optional. Granting it does not start quiet time. " +
                "You can revoke it in Android Settings. Check Android Modes to end any previous rule.")
                .setPositiveButton("Grant access") { _,_ ->
                    if (!launch(a,Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))) nativeSettings(a,s)
                }.setNeutralButton("Android settings") { _,_ -> nativeSettings(a,s) }
            !s.readable -> dialog.setMessage(summary(a,s))
                .setPositiveButton("Android settings") { _,_ -> nativeSettings(a,s) }
            s.canStart -> dialog.setMessage(
                "Start a temporary Android priority rule for quieter app notifications. The requested rule allows calls, alarms, starred contacts, important conversations, reminders and priority channels. User edits and other Android modes can still apply.\n\n" +
                "Target: 25 minutes. Android may postpone or cancel the automatic stop, including after force stop or restart. Return here to stop, or remove Student Focus quiet time in Android Modes anytime.")
                .setPositiveButton("Quiet now") { _,_ ->
                    val ok = synchronized(this) { control(a).start(UUID.randomUUID().toString()) }
                    result(ok,
                        "Quiet rule requested. Check its actual status here or in Android Modes. This is not a guarantee that all notifications are silent.",
                        "Could not confirm creation or activation. If a rule remains, stop it here or in Android Modes.")
                }.setNeutralButton("Android settings") { _,_ -> nativeSettings(a,s) }
            else -> dialog.setMessage(summary(a,s)+"\n\n"+
                (if (s.marked.size > 1) "Stop removes all ${s.marked.size} Student Focus temporary quiet rules shown by Android."
                 else "Stopping removes only Student Focus's temporary quiet rule.")+
                " Other Android modes may stay on. Android may delay automatic ending; use Stop or Android Modes anytime.")
                .setPositiveButton("Stop quiet time") { _,_ ->
                    val ok = synchronized(this) { control(a).stop(s) }
                    result(ok,"Student Focus quiet time stopped. Other Android modes were not changed.",
                        "The quiet rule may have changed, or removal could not be confirmed. Reopen Quiet notifications to review its current state, or use Android Modes.")
                }.setNeutralButton("Android settings") { _,_ -> nativeSettings(a,s) }
        }
        dialog.show()
    }
}
