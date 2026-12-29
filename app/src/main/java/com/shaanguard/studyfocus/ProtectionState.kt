package com.shaanguard.studyfocus

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.CopyOnWriteArrayList

/** Diagnostics describe the evidence available now, not a guarantee that every app is blocked. */
internal enum class ProtectionPermission { GRANTED, DENIED, UNKNOWN }

/** Android's enabled-provider setting and its current bound-list are different evidence.
 * Reduce the public read-only setting to ONE exact own-component result; no provider list,
 * names or raw setting leaves this function. Malformed/missing data is always unknown. */
internal object OwnAccessibilitySelection {
    private val packagePattern=Regex("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)*")
    private val classPattern=Regex("[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)*")
    fun parse(raw: String?, ownPackage: String, ownClass: String): ProtectionPermission {
        if (raw == null || raw.length>64_000) return ProtectionPermission.UNKNOWN
        if (raw.isEmpty()) return ProtectionPermission.DENIED
        var own=false
        for (entry in raw.split(':')) {
            val slash=entry.indexOf('/')
            if (slash<=0 || slash==entry.lastIndex || entry.indexOf('/',slash+1)>=0)
                return ProtectionPermission.UNKNOWN
            val pkg=entry.substring(0,slash)
            val local=entry.substring(slash+1)
            val cls=if (local.startsWith(".")) pkg+local else local
            if (!packagePattern.matches(pkg) || !classPattern.matches(cls))
                return ProtectionPermission.UNKNOWN
            if (pkg==ownPackage && cls==ownClass) own=true
        }
        return if (own) ProtectionPermission.GRANTED else ProtectionPermission.DENIED
    }
}
internal data class AccessibilityGrantEvidence(
    val selection: ProtectionPermission,
    /** Android manager's listing (bound services on AOSP 15), not current event proof. */
    val boundListed: Boolean?
) {
    val permission: ProtectionPermission get() = when {
        selection == ProtectionPermission.UNKNOWN || boundListed == null -> ProtectionPermission.UNKNOWN
        selection == ProtectionPermission.DENIED && boundListed -> ProtectionPermission.UNKNOWN
        else -> selection // Selected but not bound is NOT a disabled stock switch.
    }
}
internal enum class ProtectionLink { UNSEEN, LOADING, LOADED, FAILED, DISCONNECTED }
internal enum class ProtectionKind {
    NOT_SET_UP, OFF, PERMISSION_OFF, PERMISSION_UNKNOWN, AWAITING_CONNECTION, CONNECTING,
    DISCONNECTED, RULES_UNAVAILABLE, PAUSED, NO_ENABLED_RULES, SCHEDULED, WAITING_FOR_STUDY,
    FOCUS_UNKNOWN, USAGE_ACCESS_REQUIRED, UNSUPPORTED, EXPERIMENTAL, READY, PARTLY_READY,
    INTERVENTION_SHOWN
}
internal enum class ProtectionFocus { IDLE, WORK, BREAK, PAUSED, UNKNOWN }
internal data class RuleProtectionStatus(
    val ruleId: Long, val kind: ProtectionKind, val headline: String, val detail: String,
    /** Schedule and applicable work phase only, NOT proof of enforcement. */
    val dueNow: Boolean, val nextBoundaryMillis: Long?, val experimental: Boolean
)
internal data class ProtectionSnapshot(
    val kind: ProtectionKind, val headline: String, val detail: String,
    val permission: ProtectionPermission, val connection: ProtectionLink, val consented: Boolean,
    val enabled: Boolean, val usageAccess: Boolean?, val rulesKnown: Boolean,
    val enabledCount: Int, val dueCount: Int, val readyCount: Int, val experimentalCount: Int,
    val interventionCount: Int, val pausedUntilMillis: Long?, val verifiedAtMillis: Long?,
    val nextBoundaryMillis: Long?, val rules: List<RuleProtectionStatus>,
    val boundListed: Boolean? = null
) {
    fun rule(id: Long): RuleProtectionStatus? = rules.firstOrNull { it.ruleId == id }
}

/** Process-local report from the existing accessibility service. No app names, content,
 * history or user settings are persisted. The evidence is invalidated on every rule reload. */
internal data class ProtectionRuntimeSnapshot(
    val phase: ProtectionLink = ProtectionLink.UNSEEN,
    val loadedRevision: Long? = null,
    val interventionRuleId: Long? = null,
    val verifiedAtMillis: Long? = null
)

/** Own events only, no poller. Service methods and UI subscription are normally on main.
 * Generation guards mean an old service or detached view cannot publish into a new connection. */
internal class ProtectionRuntimeTracker {
    private var owner = 0L
    @Volatile var snapshot = ProtectionRuntimeSnapshot()
        private set
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    fun subscribe(listener: () -> Unit): AutoCloseable {
        listeners.add(listener)
        return AutoCloseable { listeners.remove(listener) }
    }
    // Listeners should coalesce their own foreground rendering; never let a UI callback
    // exception interfere with the service or its recovery controls.
    fun signal() { for (listener in listeners) runCatching { listener() } }
    private fun publish(next: ProtectionRuntimeSnapshot) {
        if (snapshot != next) { snapshot = next; signal() }
    }
    @Synchronized fun connect(): Long {
        owner++
        publish(ProtectionRuntimeSnapshot(ProtectionLink.LOADING))
        return owner
    }
    @Synchronized fun loading(token: Long, revision: Long) {
        if (token > 0L && token == owner && snapshot.phase != ProtectionLink.DISCONNECTED)
            publish(ProtectionRuntimeSnapshot(ProtectionLink.LOADING, revision))
    }
    @Synchronized fun loaded(token: Long, revision: Long, ok: Boolean) {
        if (token > 0L && token == owner && snapshot.phase == ProtectionLink.LOADING &&
            snapshot.loadedRevision == revision) {
            publish(ProtectionRuntimeSnapshot(if (ok) ProtectionLink.LOADED else ProtectionLink.FAILED, revision))
        }
    }
    @Synchronized fun attached(token: Long, ruleId: Long, wall: Long) {
        if (token > 0L && token == owner && snapshot.phase == ProtectionLink.LOADED && ruleId > 0L && wall > 0L &&
            snapshot.interventionRuleId != ruleId)
            publish(snapshot.copy(interventionRuleId = ruleId, verifiedAtMillis = wall))
    }
    @Synchronized fun detached(token: Long, ruleId: Long? = null) {
        if (token > 0L && token == owner && snapshot.interventionRuleId != null &&
            (ruleId == null || snapshot.interventionRuleId == ruleId))
            publish(snapshot.copy(interventionRuleId = null))
    }
    @Synchronized fun disconnect(token: Long) {
        if (token > 0L && token == owner) publish(ProtectionRuntimeSnapshot(ProtectionLink.DISCONNECTED))
    }
}
internal object ProtectionRuntime {
    private val tracker = ProtectionRuntimeTracker()
    val snapshot get() = tracker.snapshot
    fun subscribe(listener: () -> Unit): AutoCloseable = tracker.subscribe(listener)
    fun signal() = tracker.signal()
    fun connect() = tracker.connect()
    fun loading(token: Long, revision: Long) = tracker.loading(token, revision)
    fun loaded(token: Long, revision: Long, ok: Boolean) = tracker.loaded(token, revision, ok)
    fun attached(token: Long, ruleId: Long, wall: Long) = tracker.attached(token, ruleId, wall)
    fun detached(token: Long, ruleId: Long? = null) = tracker.detached(token, ruleId)
    fun disconnect(token: Long) = tracker.disconnect(token)
}

internal data class ProtectionFacts(
    val consented: Boolean, val enabled: Boolean, val permission: ProtectionPermission,
    val runtime: ProtectionRuntimeSnapshot, val rulesRevision: Long,
    val rules: List<Rule>?, val focus: ProtectionFocus, val remainingPhaseMs: Long?,
    /** False/unavailable means a quota rule cannot currently enforce from confirmed access. */
    val usageAccess: Boolean?, val pausedUntilMillis: Long, val now: ZonedDateTime,
    val ownPackage: String, val settingsKnown: Boolean = true,
    /** Present only when the service still owns the attached, previously proven overlay. */
    val visibleInterventionRuleId: Long? = null,
    val boundListed: Boolean? = null
)

/** One policy for dashboard, rules and diagnostics. Reuses the existing schedule predicates;
 * this code does not start protection, enforce a rule, inspect app content or change a grant. */
internal object ProtectionModel {
    private fun supported(rule: Rule, own: String): Boolean {
        if (Rules.isEssential(rule.packageName, own)) return false
        if (rule.mode == "SHORTS" && rule.packageName != ContentRules.YT) return false
        if (rule.mode !in setOf("BLOCK", "LIMIT", "DELAY", "SHORTS") && rule.mode !in ContentRules.types) return false
        return runCatching { Rules.validate(rule, own) }.isSuccess
    }
    private fun experimental(rule: Rule) = rule.mode == "SHORTS" || rule.mode in ContentRules.types
    private fun timeLabel(now: ZonedDateTime, wall: Long) =
        java.time.Instant.ofEpochMilli(wall).atZone(now.zone).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

    fun reduce(f: ProtectionFacts): ProtectionSnapshot {
        val nowWall = f.now.toInstant().toEpochMilli()
        val pause = f.pausedUntilMillis.takeIf { it > nowWall }
        val source = f.rules
        val raw = source.orEmpty()
        val enabled = raw.filter { it.enabled }
        val connection = if (f.boundListed == false &&
            f.runtime.phase in setOf(ProtectionLink.LOADING,ProtectionLink.LOADED,ProtectionLink.FAILED))
            ProtectionLink.DISCONNECTED else f.runtime.phase
        val matchingRevision = connection == ProtectionLink.LOADED && f.runtime.loadedRevision == f.rulesRevision
        val base = when {
            !f.settingsKnown -> Triple(ProtectionKind.RULES_UNAVAILABLE,"State unavailable","Could not confirm local protection settings. You can check Android settings; no enforcement claim is made.")
            !f.consented -> Triple(ProtectionKind.NOT_SET_UP,"Not set up","The study timer works without permissions. App rules need your explicit consent.")
            !f.enabled -> Triple(ProtectionKind.OFF,"Off","Your rules can stay saved; app protection is switched off.")
            f.permission == ProtectionPermission.DENIED -> Triple(ProtectionKind.PERMISSION_OFF,"Permission off","Accessibility access is off in Android settings. App rules aren't running.")
            f.permission == ProtectionPermission.UNKNOWN -> Triple(ProtectionKind.PERMISSION_UNKNOWN,"Permission unverified","Android did not confirm Accessibility access. Open Android settings to review it.")
            connection == ProtectionLink.UNSEEN -> Triple(ProtectionKind.AWAITING_CONNECTION,"Awaiting connection","Access is enabled in Android, but the service has not confirmed a connection in this process.")
            connection == ProtectionLink.DISCONNECTED -> Triple(ProtectionKind.DISCONNECTED,"Disconnected","Android reports the switch selected, but the service connection is not confirmed. Recheck its Android setting.")
            connection == ProtectionLink.FAILED -> Triple(ProtectionKind.RULES_UNAVAILABLE,"Rules unavailable","The service could not load its rules. Protection isn't confirmed.")
            !matchingRevision -> Triple(ProtectionKind.CONNECTING,"Connecting","Waiting for the service to load the current saved rules. Protection isn't confirmed yet.")
            source == null -> Triple(ProtectionKind.RULES_UNAVAILABLE,"Rules unavailable","Could not read the saved rules for diagnostics. Protection isn't confirmed.")
            pause != null -> Triple(ProtectionKind.PAUSED,"Paused","All app rules are paused until ${timeLabel(f.now,pause)}. Resume whenever you choose.")
            else -> null
        }
        val result = raw.map { r ->
            val valid = supported(r, f.ownPackage)
            val within = valid && Rules.active(r,f.now,true)
            val due = within && (!r.duringFocus || f.focus == ProtectionFocus.WORK)
            val boundary = if (r.enabled && valid)
                Rules.nextBoundary(r,f.now)?.toInstant()?.toEpochMilli() else null
            val intervention = r.id > 0L && f.visibleInterventionRuleId == r.id &&
                f.runtime.interventionRuleId == r.id && f.runtime.verifiedAtMillis != null
            val label = when {
                !r.enabled -> Triple(ProtectionKind.OFF,"Saved · off","This individual rule is disabled.")
                !valid -> Triple(ProtectionKind.UNSUPPORTED,"Unsupported","This saved rule is not supported or is invalid. Edit or remove it; it isn't reported as enforcing.")
                base != null -> Triple(base.first,"Saved · ${base.second}",base.third)
                !within -> Triple(ProtectionKind.SCHEDULED,"Scheduled",boundary?.let {
                    "Outside its time window. Next schedule change: ${timeLabel(f.now,it)}."
                } ?: "Outside its selected schedule.")
                r.duringFocus && f.focus == ProtectionFocus.UNKNOWN ->
                    Triple(ProtectionKind.FOCUS_UNKNOWN,"Study state unverified","This rule requires an active work session; timer state could not be confirmed.")
                r.duringFocus && !due -> Triple(ProtectionKind.WAITING_FOR_STUDY,"Waiting for study","This rule only applies during active work; idle, paused and break time do not qualify.")
                r.mode == "LIMIT" && f.usageAccess != true ->
                    Triple(ProtectionKind.USAGE_ACCESS_REQUIRED,"Usage Access needed","Android usage access isn't confirmed. This limit cannot enforce from an unknown duration.")
                intervention -> Triple(ProtectionKind.INTERVENTION_SHOWN,"Intervention shown","A guarded overlay is attached from the latest proven window. Only this intervention is confirmed.")
                experimental(r) -> Triple(ProtectionKind.EXPERIMENTAL,"Experimental · unverified","Layout-specific rule is due. Unrecognized screens remain available. No matching screen is confirmed.")
                r.mode == "LIMIT" -> Triple(ProtectionKind.READY,"Limit configured","The rule is due and Usage Access is confirmed. An over-budget app or current usage estimate is not confirmed here.")
                else -> Triple(ProtectionKind.READY,"Ready to check","Time and permission requirements permit evaluation. No current app intervention is confirmed.")
            }
            RuleProtectionStatus(r.id,label.first,label.second,label.third,due,boundary,experimental(r))
        }
        val ready = result.count { it.kind == ProtectionKind.READY }
        val shown = result.count { it.kind == ProtectionKind.INTERVENTION_SHOWN }
        val due = result.count { it.dueNow }
        val exp = result.count { it.kind == ProtectionKind.EXPERIMENTAL }
        val unavailable = result.count { it.kind in setOf(ProtectionKind.UNSUPPORTED,ProtectionKind.USAGE_ACCESS_REQUIRED,ProtectionKind.FOCUS_UNKNOWN) }
        val summary = base ?: when {
            enabled.isEmpty() -> Triple(ProtectionKind.NO_ENABLED_RULES,"Connected · no enabled rules","Service connected; no enabled rule can intervene.")
            shown > 0 -> Triple(ProtectionKind.INTERVENTION_SHOWN,"Intervention shown","An attached guard overlay is confirmed for one selected rule, not for every saved rule.")
            ready > 0 && (exp > 0 || unavailable > 0) -> Triple(ProtectionKind.PARTLY_READY,"Partly ready","$ready rule(s) ready to check; ${exp+unavailable} need verification or access. No current intervention is confirmed.")
            ready > 0 -> Triple(ProtectionKind.READY,"Ready to check","$ready rule(s) due with required access. A saved or due rule does not prove actual blocking.")
            exp > 0 && unavailable > 0 -> Triple(ProtectionKind.PARTLY_READY,"Partly available","Experimental rules are due; other rules lack confirmed requirements. No current intervention is confirmed.")
            unavailable > 0 && result.any { it.kind == ProtectionKind.USAGE_ACCESS_REQUIRED } ->
                Triple(ProtectionKind.USAGE_ACCESS_REQUIRED,"Usage Access needed","One or more due daily budgets lack confirmed Usage Access.")
            unavailable > 0 && result.any { it.kind == ProtectionKind.FOCUS_UNKNOWN } ->
                Triple(ProtectionKind.FOCUS_UNKNOWN,"Study state unverified","Cannot confirm the current study phase for a work-only rule.")
            unavailable > 0 -> Triple(ProtectionKind.UNSUPPORTED,"Unsupported rules","One or more saved rules cannot be evaluated by this build.")
            exp > 0 -> Triple(ProtectionKind.EXPERIMENTAL,"Experimental · unverified","$exp layout-specific rule(s) due. Actual retail-app blocking is not verified.")
            result.any { it.kind == ProtectionKind.WAITING_FOR_STUDY } ->
                Triple(ProtectionKind.WAITING_FOR_STUDY,"Connected · waiting for study","No rule is currently due; start an active work session for focus-only rules.")
            else -> Triple(ProtectionKind.SCHEDULED,"Connected · scheduled","No enabled supported rule is due right now. Check the selected days and times.")
        }
        val cut = result.mapNotNull { it.nextBoundaryMillis }.minOrNull()
        val phase = if (raw.any { it.enabled && it.duringFocus } &&
            f.focus in setOf(ProtectionFocus.WORK,ProtectionFocus.BREAK))
            f.remainingPhaseMs?.takeIf { it > 0L && nowWall <= Long.MAX_VALUE - it }
                ?.let { nowWall + it } else null
        val next = listOfNotNull(cut,pause,phase).filter { it > nowWall }.minOrNull()
        return ProtectionSnapshot(summary.first,summary.second,summary.third,f.permission,
            connection,f.consented,f.enabled,f.usageAccess,source != null,enabled.size,due,
            ready,enabled.count { experimental(it) },shown,pause,if(matchingRevision && f.settingsKnown && f.consented && f.enabled &&
                f.permission == ProtectionPermission.GRANTED) f.runtime.verifiedAtMillis else null,next,result,f.boundListed)
    }
}
