package com.shaanguard.studyfocus

/**
 * UI-only representation of a configured timer. The ledger remains authoritative for
 * current and completed sessions; preferences are not history or proof of a live session.
 */
internal data class StudyLaunchPlan(
    val mode: String,
    val subject: String,
    val work: Int,
    val rest: Int,
    val rounds: Int
) {
    fun configurationLabel(): String = when (mode) {
        "Stopwatch" -> "Stopwatch · counts up"
        "Pomodoro" -> "Pomodoro · $work min work / $rest min rest × $rounds"
        else -> "Countdown · $work min"
    }

    fun startLabel(): String = when (mode) {
        "Stopwatch" -> "Start stopwatch"
        "Pomodoro" -> "Start Pomodoro"
        else -> "Start $work min"
    }

    /** Off-mode work/break fields in a draft do not change the actual session. */
    fun sameSession(other: StudyLaunchPlan): Boolean =
        mode == other.mode && subject == other.subject &&
            (mode == "Stopwatch" || work == other.work) &&
            (mode != "Pomodoro" || (rest == other.rest && rounds == other.rounds))

    fun withDuration(minutes: Int) = normalized(mode, subject, minutes, rest, rounds)
    fun withSubject(label: String) = normalized(mode, label, work, rest, rounds)

    companion object {
        private val modes = setOf("Countdown", "Pomodoro", "Stopwatch")
        const val SUGGEST_PREF = "study_suggestions"
        private fun limit(work: Int, rest: Int, rounds: Int, mode: String): Int {
            val max = if (mode == "Pomodoro") minOf(180, (1440 - rest * (rounds - 1)) / rounds) else 180
            return work.coerceIn(1,max)
        }
        fun normalized(mode: String, subject: String, work: Int, rest: Int, rounds: Int): StudyLaunchPlan {
            val m = mode.takeIf { it in modes } ?: "Countdown"
            val b = rest.coerceIn(1,30)
            val n = rounds.coerceIn(1,8)
            return StudyLaunchPlan(m, subject.trim().take(72).trim().ifEmpty { "Independent study" },
                limit(work,b,n,m), b, n)
        }
        fun draft(prefs: Map<String, *>): StudyLaunchPlan =
            normalized(prefs["draft_mode"] as? String ?: "Countdown",
                prefs["draft_subject"] as? String ?: "Study",
                prefs["draft_work"] as? Int ?: (prefs["quick_minutes"] as? Int)?.takeIf { it in setOf(15,25,45) } ?: 25,
                prefs["draft_rest"] as? Int ?: 5,
                prefs["draft_rounds"] as? Int ?: 4)

        /** Only a complete, valid configuration saved after a successful start is offered
         * as "last started". Older installations have no such preferences yet. */
        fun lastStarted(prefs: Map<String, *>): StudyLaunchPlan? {
            val id = prefs["last_started_id"] as? String ?: return null
            if (id.isBlank()) return null
            val mode = prefs["last_started_mode"] as? String ?: return null
            val subject = prefs["last_started_subject"] as? String ?: return null
            val work = prefs["last_started_work"] as? Int ?: return null
            val rest = prefs["last_started_rest"] as? Int ?: return null
            val rounds = prefs["last_started_rounds"] as? Int ?: return null
            if (mode !in modes || subject.isBlank() || subject.length > 72 ||
                work !in 1..180 || rest !in 1..30 || rounds !in 1..8 ||
                (mode == "Pomodoro" && work*rounds+rest*(rounds-1)>1440)) return null
            return StudyLaunchPlan(mode,subject,work,rest,rounds)
        }
    }
}

/** A suggestion based solely on a user's explicit upcoming exam/block. No recommendation
 * when data is missing, and no claim about exam readiness or remaining study needed. */
internal data class ExplicitExamBlock(val subject: String, val day: java.time.LocalDate, val minutes: Int) {
    fun reason(today: java.time.LocalDate): String =
        if (day == today) "Because you scheduled this exam for today and set a $minutes-min study block."
        else "Because you scheduled this exam for $day and set a $minutes-min study block."
    fun plan(): StudyLaunchPlan = StudyLaunchPlan.normalized("Countdown", subject, minutes, 5, 4)
}
internal fun explicitUpcomingExam(today: java.time.LocalDate, exams: List<ExplicitExamBlock>): ExplicitExamBlock? =
    exams.filter { !it.day.isBefore(today) && it.subject.isNotBlank() && it.minutes in 1..180 }.minByOrNull { it.day }
