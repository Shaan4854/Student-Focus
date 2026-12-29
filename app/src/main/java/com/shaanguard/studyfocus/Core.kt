package com.shaanguard.studyfocus

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** A rule's overnight end belongs to its starting weekday. Mon = bit 0, Sun = bit 6. */
data class Rule(
    val id: Long = 0, val packageName: String, val label: String = "", val mode: String = "BLOCK",
    val minutes: Int = 30, val delaySeconds: Int = 10, val startMinute: Int = 0,
    val endMinute: Int = 0, val daysMask: Int = 127, val enabled: Boolean = true,
    val duringFocus: Boolean = false, val target: String = ""
)

object Rules {
    val modes = setOf("BLOCK", "LIMIT", "DELAY", "SHORTS", "CLIPS", "YT_HOME", "WEB_DENY", "WEB_ALLOW", "YT_DENY", "YT_ALLOW", "CHANNEL", "DOMAIN")
    private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*")
    private val essential = setOf(
        "android", "com.android.systemui", "com.android.settings", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "com.android.phone", "com.android.dialer",
        "com.google.android.dialer", "com.android.incallui", "com.samsung.android.incallui",
        "com.samsung.android.dialer", "com.android.emergency", "com.google.android.apps.safetyhub",
        "com.android.server.telecom", "com.android.launcher", "com.android.launcher2",
        "com.android.launcher3", "com.google.android.apps.nexuslauncher", "com.miui.home",
        "com.sec.android.app.launcher", "com.android.intentresolver", "com.google.android.documentsui",
        "com.android.documentsui", "com.google.android.setupwizard", "com.google.android.gms",
        "com.android.vending", "com.android.providers.settings", "com.miui.securitycenter",
        "com.android.managedprovisioning", "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin", "com.samsung.android.honeyboard"
    )
    /** Static floor only; the Android integration also protects current system role holders. */
    fun isEssential(packageName: String, ownPackage: String = "com.shaanguard.studyfocus"): Boolean =
        packageName.isBlank() || packageName == ownPackage || packageName in essential ||
            packageName.startsWith("com.android.settings.") || packageName.startsWith("com.android.systemui.")

    fun validate(rule: Rule, ownPackage: String = "com.shaanguard.studyfocus") {
        require(rule.id >= 0) { "Invalid rule ID" }
        require(rule.packageName.length <= 255 && packagePattern.matches(rule.packageName)) { "Select an app" }
        require(!isEssential(rule.packageName, ownPackage)) { "This app must stay accessible" }
        require(rule.mode in modes) { "Unknown rule type" }
        if (rule.mode in ContentRules.types) require(ContentRules.valid(rule)) { "Check the app and target list" }
        require(rule.label.length <= 250 && rule.target.length <= 512) { "Rule text is too long" }
        require(rule.minutes in 1..1440) { "Daily limit must be 1–1440 minutes" }
        require(rule.delaySeconds in 1..3600) { "Delay must be 1–3600 seconds" }
        require(rule.startMinute in 0..1439 && rule.endMinute in 0..1439) { "Invalid start or end time" }
        require(rule.daysMask in 1..127) { "Select at least one day" }
        require(rule.mode !in setOf("DOMAIN", "CHANNEL") || rule.target.isNotBlank()) { "A target is required" }
    }
    private fun selected(mask: Int, day: LocalDate): Boolean = mask and (1 shl (day.dayOfWeek.value - 1)) != 0

    fun active(rule: Rule, now: ZonedDateTime, focusActive: Boolean): Boolean {
        if (!rule.enabled || rule.mode !in modes || rule.daysMask !in 1..127 ||
            rule.startMinute !in 0..1439 || rule.endMinute !in 0..1439 ||
            (rule.duringFocus && !focusActive) || isEssential(rule.packageName)) return false
        val date = now.toLocalDate()
        val minute = now.hour * 60 + now.minute
        return when {
            rule.startMinute == rule.endMinute -> selected(rule.daysMask, date)
            rule.startMinute < rule.endMinute -> selected(rule.daysMask, date) && minute in rule.startMinute until rule.endMinute
            else -> (minute >= rule.startMinute && selected(rule.daysMask, date)) ||
                (minute < rule.endMinute && selected(rule.daysMask, date.minusDays(1)))
        }
    }

    /** Next actual change in the wall-clock schedule, independent of the focus gate.
     * DST can skip a start time or repeat it twice. Try both offsets and zone transitions. */
    fun nextBoundary(rule: Rule, now: ZonedDateTime): ZonedDateTime? {
        if (!rule.enabled || rule.mode !in modes || rule.daysMask !in 1..127 ||
            rule.startMinute !in 0..1439 || rule.endMinute !in 0..1439 || isEssential(rule.packageName)) return null
        if (rule.startMinute == rule.endMinute && rule.daysMask == 127) return null
        val zone = now.zone
        val candidates = sortedSetOf<Instant>()
        val clockMinutes = if (rule.startMinute == rule.endMinute) setOf(0) else setOf(rule.startMinute, rule.endMinute)
        for (d in 0L..8L) {
            val day = now.toLocalDate().plusDays(d)
            for (minute in clockMinutes) {
                val local = day.atTime(LocalTime.of(minute / 60, minute % 60))
                for (offset in zone.rules.getValidOffsets(local)) candidates.add(local.toInstant(offset))
            }
        }
        val limit = now.plusDays(9).toInstant()
        var transition = zone.rules.nextTransition(now.toInstant())
        while (transition != null && transition.instant.isBefore(limit)) {
            candidates.add(transition.instant)
            transition = zone.rules.nextTransition(transition.instant)
        }
        return candidates.asSequence().filter { it > now.toInstant() }.firstOrNull {
            active(rule, it.minusNanos(1).atZone(zone), true) != active(rule, it.atZone(zone), true)
        }?.atZone(zone)
    }
}

/** Single-pass reducer for Android UsageEvents; only package names & accumulated durations escape.
 * Counts the union of each package's visible-resumed intervals, not screen time summed over apps. */
internal class UsageAccumulator(private val start: Long, private val end: Long) {
    private class State {
        val active = mutableSetOf<String>()
        var from: Long? = null
        var total = 0L
    }
    private val states = mutableMapOf<String, State>()
    private var interactive = true
    private var unlocked = true
    private var last = Long.MIN_VALUE
    private fun roll(s: State, at: Long) {
        s.from?.let { s.total += (at - it).coerceAtLeast(0) }
        s.from = if (s.active.isNotEmpty() && interactive && unlocked) at else null
    }
    fun step(ms: Long, type: Int, pkg: String?, cls: String?) {
        // Remote or disordered timestamps must not create negative/double intervals.
        if (ms < last || ms > end) return
        last = ms
        val at = ms.coerceAtLeast(start)
        when (type) {
            1, 2, 23 -> {
                if (pkg.isNullOrBlank()) return
                val s = if (type == 1) states.getOrPut(pkg) { State() } else states[pkg] ?: return
                val key = cls.orEmpty()
                if (type == 1) s.active.add(key) else if (cls == null) s.active.clear() else s.active.remove(key)
                roll(s, at)
            }
            15, 16, 17, 18, 26, 27 -> {
                when (type) {
                    15 -> interactive = true
                    16 -> interactive = false
                    17 -> unlocked = false
                    18 -> unlocked = true
                    // Public UsageEvents DEVICE_SHUTDOWN/STARTUP: do not bridge a reboot gap.
                    26, 27 -> {
                        states.values.forEach { if (type == 27) it.from = null; it.active.clear() }
                        interactive = true; unlocked = true
                    }
                }
                states.values.forEach { roll(it, at) }
            }
        }
    }
    /** At the exact first instant of the reporting day the clipped interval has zero
     * duration even if a named activity is still resumed. Never turn a closed, locked,
     * absent or pre-restart activity into a fresh quota sample. */
    fun atDayStartInForeground(pkg: String): Boolean = start == end && interactive && unlocked &&
        states[pkg]?.let { it.from == start && it.active.any(String::isNotBlank) } == true
    fun finish(): Map<String, Long> = states.mapValues { (_, s) ->
        (s.total + (s.from?.let { (end - it).coerceAtLeast(0) } ?: 0L)).coerceIn(0L, (end - start).coerceAtLeast(0))
    }.filterValues { it > 0L }
}


/** Writer and invalidation share the owning store's lock. Capture may be lock-free. */
internal class InterventionEpoch {
    @Volatile var current = 0L
        private set
    fun invalidate() { current += 1L }
    fun accepts(generation: Long, consented: Boolean, enabled: Boolean): Boolean =
        generation == current && consented && enabled
}

/** New, explicit rule types only. Legacy DOMAIN and CHANNEL rows remain inert. */
object ContentRules {
    const val YT="com.google.android.youtube"
    val players=mapOf("com.instagram.android" to "Reels","com.facebook.katana" to "Reels","com.snapchat.android" to "Spotlight")
    val addressBars=mapOf("com.android.chrome" to "url_bar","com.microsoft.emmx" to "url_bar",
        "org.mozilla.firefox" to "mozac_browser_toolbar_url_view")
    val websites=setOf("WEB_DENY","WEB_ALLOW")
    val creators=setOf("YT_DENY","YT_ALLOW")
    val fields=websites+creators
    val types=fields+setOf("CLIPS","YT_HOME")
    fun choices(pkg:String):List<Pair<String,String>> = when(pkg){
        YT -> listOf("SHORTS" to "YouTube Shorts","YT_HOME" to "YouTube Home",
            "YT_DENY" to "Block listed creators","YT_ALLOW" to "Study creators only")
        in players -> listOf("CLIPS" to ("Block "+players.getValue(pkg)))
        in addressBars -> listOf("WEB_DENY" to "Block listed sites","WEB_ALLOW" to "Study sites only")
        else -> emptyList()
    }
    private val host=Regex("""(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?[.])+[a-z]{2,63}""")
    private val absoluteScheme=Regex("""^[A-Za-z][A-Za-z0-9+.-]*://""")
    // A deliberately modest subset of published handle scripts. Never transliterate or
    // collapse visually similar characters into an allowlisted identity.
    private val separators = "_-.·"
    private val devanagariMarks = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)
    private fun targetEntries(rule: Rule): List<String>? {
        if(rule.target.length > 512) return null
        val parts=rule.target.split(',')
        if(parts.size !in 1..20)return null
        return parts.map { part ->
            val token=part.trim()
            if(rule.mode in websites){
                if(token.length !in 4..253 || token.any { it.code>127 }) return null
                token.lowercase(java.util.Locale.ROOT).takeIf(host::matches) ?: return null
            }else creator(token) ?: return null
        }
    }
    fun valid(rule:Rule):Boolean{
        if(rule.target.length>512 || choices(rule.packageName).none{it.first==rule.mode})return false
        if(rule.mode !in fields)return rule.target.isEmpty()
        return targetEntries(rule)!=null
    }
    fun hostname(raw:String):String?{
        if(raw.length !in 4..2048 || raw.any{it.isWhitespace()||it=='\\'||it.isISOControl()})return null
        // Browsers may omit the page's scheme, even when a query or fragment contains
        // a second URL. Only the leading authority describes the currently shown host.
        val scheme=absoluteScheme.find(raw)
        if(scheme!=null && scheme.value.substringBefore(':').lowercase(java.util.Locale.ROOT) !in listOf("http","https"))return null
        val start=scheme?.range?.last?.plus(1) ?: 0
        val stop=raw.indexOfAny(charArrayOf('/','?','#'),start).let{if(it<0)raw.length else it}
        val authority=raw.substring(start, stop)
        // Parse the authority only, not a displayed/decoded page path or query. Never
        // infer a host from a query, credentials, invalid port, or non-HTTP(S) scheme.
        if(authority.isEmpty() || authority.endsWith(':') || authority.any{it.code>127 || it=='@'})return null
        val uri=try{java.net.URI("//"+authority)}catch(_:java.net.URISyntaxException){return null}
        if(uri.rawUserInfo!=null||uri.port !in -1..65535)return null
        return uri.host?.lowercase(java.util.Locale.ROOT)?.removeSuffix(".")?.takeIf{it.length<=253&&host.matches(it)}
    }
    fun creator(raw: String): String? {
        if(raw.length !in 4..31 || raw[0]!='@') return null
        val body=raw.substring(1)
        if(body.first() in separators || body.last() in separators)return null
        val ascii=body.all{it in 'A'..'Z'||it in 'a'..'z'||it in '0'..'9'||it in separators}
        if(ascii)return raw.lowercase(java.util.Locale.ROOT)
        // Bounded Devanagari-only names plus digits and internal separators. NFC is
        // canonical equivalence, not NFKC/case folding between different scripts.
        // No format controls, spaces, unknown scripts or joiners are accepted.
        val n=java.text.Normalizer.normalize(body,java.text.Normalizer.Form.NFC)
        if(n.length !in 3..30 || !(n.first().isLetterOrDigit()) || n.none{it in '\u0900'..'\u097F'&&it.isLetter()})return null
        var afterBase=false
        for(c in n) {
            when {
                c in separators -> afterBase=false
                c in '0'..'9' -> afterBase=true
                c !in '\u0900'..'\u097F' -> return null
                c.isLetterOrDigit() -> afterBase=true
                c.category in devanagariMarks && afterBase -> Unit
                else -> return null
            }
        }
        return "@"+n
    }
    /** Union simultaneous allow lists. A separate explicit denial always wins. */
    fun matchingId(rules:List<Rule>,value:String?):Long?{
        if(value==null)return null
        var restricted:Long?=null
        var permitted=false
        for(rule in rules){
            if(rule.mode !in fields)continue
            val targets=targetEntries(rule) ?: continue
            val matches=targets.any{value==it || (rule.mode in websites && value.endsWith(".$it"))}
            if(rule.mode.endsWith("_DENY")){if(matches)return rule.id}
            else {restricted=rule.id;permitted=permitted||matches}
        }
        return if(permitted)null else restricted
    }
}
