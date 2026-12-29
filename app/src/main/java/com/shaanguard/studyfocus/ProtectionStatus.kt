package com.shaanguard.studyfocus

import android.content.Context
import java.time.ZonedDateTime

/** Read-only Android adapter; no state is polled or mutated. UI may request one snapshot on
 * resume, after its user action, on an existing lifecycle/system event or a known deadline. */
internal object ProtectionStatus {
    private data class Settings(val consented:Boolean,val enabled:Boolean,val revision:Long,val pausedUntil:Long)
    fun read(context: Context, rules: List<Rule>?, focus: FocusSnapshot?,
             now: ZonedDateTime = ZonedDateTime.now(), focusKnown: Boolean = true,
             rulesReadRevision: Long? = null): ProtectionSnapshot {
        val prefs = runCatching { FocusStore.get(context).prefs }.getOrNull()
        val settings = runCatching {
            checkNotNull(prefs)
            Settings(prefs.getBoolean("consented",false),prefs.getBoolean("protection_enabled",false),
                prefs.getLong(FocusStore.RULES_REVISION,0L),GuardPause.until(context,prefs,now.toInstant().toEpochMilli()))
        }.getOrNull()
        val phase = when {
            !focusKnown -> ProtectionFocus.UNKNOWN
            focus == null || focus.phase.completed -> ProtectionFocus.IDLE
            focus.paused -> ProtectionFocus.PAUSED
            focus.phase.rest -> ProtectionFocus.BREAK
            else -> ProtectionFocus.WORK
        }
        val runtime = ProtectionRuntime.snapshot.let {
            if (!GuardService.connected && it.phase in setOf(ProtectionLink.LOADING,ProtectionLink.LOADED,ProtectionLink.FAILED))
                ProtectionRuntimeSnapshot(ProtectionLink.DISCONNECTED) else it
        }
        val permissionEvidence = Platform.protectionAccessibilityEvidence(context)
        return ProtectionModel.reduce(ProtectionFacts(
            settings?.consented ?: false, settings?.enabled ?: false,
            permissionEvidence.permission,runtime,
            settings?.revision ?: 0L,rules.takeIf { rulesReadRevision == null || rulesReadRevision == settings?.revision },
            phase,focus?.phase?.remaining,
            runCatching { UsageReader.hasAccess(context) }.getOrNull(),settings?.pausedUntil ?: 0L,
            now,context.packageName,settingsKnown=settings != null,
            visibleInterventionRuleId=runCatching { GuardService.attachedInterventionRuleId() }.getOrNull(),
            boundListed=permissionEvidence.boundListed
        ))
    }
}
