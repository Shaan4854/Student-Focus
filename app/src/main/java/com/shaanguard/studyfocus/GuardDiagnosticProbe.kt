package com.shaanguard.studyfocus

/** One opt-in, process-local reason. No target name, identity, accessibility text, timestamp,
 * history, persistent value, observer, Android API, timer or extra window query. This is
 * a test result, never a statement about current protection or a way to force enforcement. */
internal enum class GuardProbeReason(val message: String) {
    WAITING("Waiting for a configured-app entry"),
    INELIGIBLE("Android app eligibility was not established"),
    PAUSED("Protection is paused"),
    NO_WINDOWS("Android window list unavailable"),
    WINDOW_COUNT("Unexpected application window count"),
    FOREIGN_OVERLAY("Another active accessibility overlay"),
    SYSTEM_OR_KEYBOARD("Keyboard or Android system surface active"),
    NOT_FOCUSED("Single focused full application window not established"),
    ROOT_UNAVAILABLE("Application window root unavailable"),
    PACKAGE_MISMATCH("Window package did not match configured target"),
    WINDOW_ID_MISMATCH("Application root did not match the selected window"),
    UNSAFE_BOUNDS("Safe application-only display bounds unavailable"),
    INACTIVE_RULE("No rule due for the evaluated app"),
    CONTENT_EVENTS_UNAVAILABLE("Screen-change event subscription could not be configured"),
    SELECTIVE_RECHECK_INCONCLUSIVE("Selective recheck could not confirm the app window; transition or departure possible"),
    SELECTIVE_STRUCTURE_INCOMPLETE("Could not check enough of this screen reliably; selective blocking was skipped for this check"),
    SCREEN_NOT_MATCHED("This screen check found no selective interruption due"),
    RULE_NOT_MATCHED("No due condition matched this screen or usage sample"),
    POLICY_CHANGED("Rule boundary changed during evaluation"),
    OVERLAY_ATTACHED("An interruption view attached during this test"),
    OVERLAY_PENDING("Interruption requested; attachment not yet verified"),
    OVERLAY_FAILED("Android interruption display could not be established"),
    EVALUATION_FAILED("A configured-app evaluation failed safely")
}

/** Access occurs on the main thread, including UI actions and service callbacks. */
internal object GuardDiagnosticProbe {
    var latest: GuardProbeReason? = null
        private set
    fun begin() { latest = GuardProbeReason.WAITING }
    fun clear() { latest = null }
    fun inconclusiveSelectiveRecheck() {
        // Preserve prior proven attachment and specific failure evidence.
        // A previous negative screen result alone would be misleading here.
        if (latest == GuardProbeReason.WAITING || latest == GuardProbeReason.SCREEN_NOT_MATCHED)
            latest = GuardProbeReason.SELECTIVE_RECHECK_INCONCLUSIVE
    }
    fun record(reason: GuardProbeReason, capture: Boolean = true) {
        if (capture && latest != null) latest = reason
    }
}
