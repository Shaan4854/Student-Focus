package com.shaanguard.studyfocus

import android.graphics.Rect
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.accessibility.AccessibilityNodeInfo as Node
import java.util.ArrayDeque

/**
 * Best-effort local classifier, NOT a supported API of the observed apps. Unknown layouts
 * pass. Metadata only, except one explicitly enabled, unambiguous native address/owner label.
 * No copied tree, screen history or retained node survives the call.
 */
internal object GranularClassifier {
    const val YOUTUBE = "com.google.android.youtube"
    internal val shortPlayerIds = setOf("$YOUTUBE:id/reel_watch_player", "$YOUTUBE:id/reel_player_page_container")
    private val playerIds = mapOf(YOUTUBE to shortPlayerIds,
        "com.instagram.android" to setOf("com.instagram.android:id/clips_viewer_view_pager"),
        "com.facebook.katana" to setOf("com.facebook.katana:id/reels_viewer_pager"),
        "com.snapchat.android" to setOf("com.snapchat.android:id/spotlight_view_pager"))
    fun player(pkg: String, id: String?) = id != null && playerIds[pkg]?.contains(id) == true
    data class Match(val clip: Boolean = false, val home: Boolean = false, val rule: Long? = null)
    private data class Visit(val node: Node, val depth: Int, val trustedLabelBounds: Rect?)

    // Conservative structural candidates, not a claim of compatibility with a live app
    // version. A handle in a search result/comment/recommendation is not the video's owner.
    private val ownerContainers = setOf("channel_header", "channel_header_container", "video_owner", "video_owner_layout")
    private val browserToolbars = setOf("toolbar", "toolbar_container", "location_bar", "url_bar_container",
        "mozac_browser_toolbar", "mozac_browser_toolbar_display", "mozac_browser_toolbar_url_box")
    private val incompatible = setOf("search_results", "search_results_container", "search_edit_text",
        "search_query", "search_src_text", "comment_section", "comments_panel", "direct_thread",
        "message_thread", "conversation_thread")
    private val watchSurfaces = setOf("watch_player", "watch_player_view", "watch_fragment", "watch_frame")
    private fun usable(area: Rect, r: Rect) = !r.isEmpty && area.contains(r.centerX(), r.centerY())
    private fun framed(area: Rect, r: Rect) = !r.isEmpty && area.contains(r)
    private fun dominant(area: Rect, r: Rect) = r.intersect(area) &&
        r.contains(area.centerX(), area.centerY()) &&
        GuardEdges.largePlayer(r.width(), r.height(), area.width(), area.height())

    // In landscape a vertical player can be deliberately pillarboxed. The narrower
    // geometry is never evidence by itself: it requires an exact native YouTube
    // player ID AND a separately proven, selected native Shorts navigation target.
    private fun pillarboxed(area: Rect, r: Rect): Boolean {
        if (!framed(area, r) || !r.contains(area.centerX(), area.centerY())) return false
        val w = area.width().toLong(); val h = area.height().toLong()
        val pw = r.width().toLong(); val ph = r.height().toLong()
        return w * 10 >= h * 11 && ph * 100 >= h * 82 &&
            pw * 100 in (ph * 42)..(ph * 80) &&
            kotlin.math.abs(r.centerX().toLong() - area.centerX()) * 100 <= w * 5
    }
    private fun navTarget(area: Rect, r: Rect): Boolean {
        if (!framed(area, r)) return false
        val w = area.width().toLong(); val h = area.height().toLong()
        val rw = r.width().toLong(); val rh = r.height().toLong()
        // Exclude a sliver, an oversized pane or a central piece of content.
        if (rw * 100 < w * 2 || rh * 100 < h * 2) return false
        val cx = r.centerX().toLong() - area.left; val cy = r.centerY().toLong() - area.top
        val bottom = cy * 3 >= h * 2 && rw * 100 <= w * 40 && rh * 4 <= h
        val side = (cx * 4 <= w || cx * 4 >= w * 3) && rw * 4 <= w && rh * 100 <= h * 40
        return bottom || side
    }

    // Mozilla can put a plain search query in the same read-only label as the URL.
    // Its colored URL renderer marks both the whole address and a suffix of the actual
    // host. Android may strip that formatting; missing or ambiguous proof stays open.
    // Inspect only range positions on the one already-consented field, never other text.
    private fun firefoxDisplayHost(value: CharSequence?, raw: String): String? {
        val host = ContentRules.hostname(raw) ?: return null
        if(value !is Spanned) return null
        val spans = value.getSpans(0, raw.length, ForegroundColorSpan::class.java)
        if(spans.size != 2) return null
        val start = if(raw.startsWith("https:", true) || raw.startsWith("http:", true)) raw.indexOf(':') + 3 else 0
        val end = start + host.length
        if(end > raw.length || !raw.regionMatches(start,host,0,host.length,true)) return null
        for(i in spans.indices){
            val whole = spans[i]
            val domain = spans[1-i]
            val left = value.getSpanStart(domain)
            if(value.getSpanStart(whole)==0 && value.getSpanEnd(whole)==raw.length &&
                value.getSpanEnd(domain)==end && left in start until end &&
                (left==start || raw[left-1]=='.') && raw.substring(left,end).contains('.')) return host
        }
        return null
    }

    // Match-only callers retain exactly the fail-open enforcement result.
    fun classify(root: Node, area: Rect, pkg: String, rules: List<Rule>): Match =
        inspect(root, area, pkg, rules) ?: Match()

    /** Null means a structurally incomplete sample, not a positive or proof of an allowed view.
     * This single-pass distinction consumes no new node properties or content. */
    @Suppress("DEPRECATION")
    fun inspect(root: Node, area: Rect, pkg: String, rules: List<Rule>): Match? {
        if (root.packageName?.toString() != pkg || area.isEmpty) return Match()
        val relevant = rules.filter { it.packageName == pkg && it.enabled }
        val clipRequested = relevant.any {
            (pkg == YOUTUBE && it.mode == "SHORTS") || (pkg in ContentRules.players && it.mode == "CLIPS")
        }
        val homeRequested = pkg == YOUTUBE && relevant.any { it.mode == "YT_HOME" }
        val bar = ContentRules.addressBars[pkg]
        val fields = relevant.filter {
            ((bar != null && it.mode in ContentRules.websites) || (pkg == YOUTUBE && it.mode in ContentRules.creators)) && ContentRules.valid(it)
        }
        if (!clipRequested && !homeRequested && fields.isEmpty()) return Match()
        val fieldId = if (fields.isEmpty()) null else if (bar != null) "$pkg:id/$bar" else "$YOUTUBE:id/channel_handle"
        val prefix = "$pkg:id/"
        val rootWindowId = root.windowId
        val queue = ArrayDeque<Visit>()
        queue.add(Visit(Node.obtain(root), 0, null))
        var allocated = 1
        val rect = Rect()
        var clip = false
        var pillarbox = false
        var selectedShortsTargets = 0
        var homeTabs = 0
        var homeTargetProven = false
        var nonHomeTabSelected = false
        var nonShortsTabSelected = false
        var feedViewport = false
        var regularWatch = false
        var seen = 0
        var label: Node? = null
        try {
            while (queue.isNotEmpty()) {
                val (control, depth, trustedLabelBounds) = queue.removeFirst()
                try {
                    if (control.packageName?.toString() != pkg || !control.isVisibleToUser) continue
                    // A same-target node must originate in this window. A stale/mixed
                    // visible branch may hide contradictory context or contain an old
                    // marker/label. Never consult its fields or descendants; the
                    // selective proof is incomplete. Hidden/foreign branches remain
                    // excluded, not traversed or treated as positive evidence.
                    if (control.windowId != rootWindowId) return null
                    // Never inspect or act on sensitive/typing windows (including hardware keyboards).
                    if (control.isPassword || (control.isEditable && control.isFocused)) return Match()
                    val id = control.viewIdResourceName
                    val local = if (id != null && id.startsWith(prefix)) id.substring(prefix.length) else ""
                    // Web page descendants are untrusted content, not a native browser toolbar.
                    val klass = control.className?.toString()
                    if (klass == "android.webkit.WebView" || (pkg=="org.mozilla.firefox" && klass=="org.mozilla.geckoview.GeckoView")) {
                        // The focused opaque page subtree may own a hardware-keyboard editor.
                        // Do not inspect page text or travel into that subtree to guess.
                        if (control.isFocused) return Match()
                        continue
                    }
                    control.getBoundsInScreen(rect)
                    val onScreen = usable(area, rect)
                    val overlaps = Rect.intersects(rect, area)
                    if (local in incompatible && overlaps) return Match()
                    if (local in watchSurfaces && overlaps) regularWatch = true
                    if (fieldId != null && id == fieldId && Rect.intersects(rect, area)) {
                        seen++
                        if (seen == 1 && trustedLabelBounds?.contains(rect) == true && !control.isFocused && !control.isEditable && framed(area, rect))
                            label = Node.obtain(control)
                    }
                    if (control.isEditable) continue
                    if (pkg == YOUTUBE && onScreen && control.isSelected && local.endsWith("_tab")) {
                        if (local == "home_tab") {
                            // Count all visible selected copies: an invalid/stale duplicate must not
                            // make a second candidate look unique. Geometry can only veto the
                            // existing lower-half proof; do not guess a new retail rail layout.
                            homeTabs++
                            homeTargetProven = rect.centerY() >= area.top + area.height() / 2 && navTarget(area, rect)
                        }
                        if (local == "shorts_tab" && navTarget(area, rect)) selectedShortsTargets++
                        if (local != "shorts_tab") nonShortsTabSelected = true
                        if (local != "home_tab") nonHomeTabSelected = true
                    }
                    if (player(pkg, id)) {
                        // Check the unmodified bounds before dominant() clips its scratch Rect.
                        if (pkg == YOUTUBE && pillarboxed(area, rect)) pillarbox = true
                        if (dominant(area, rect)) clip = true
                    }
                    // A dominant native Home feed and a dominant Shorts viewer are
                    // contradictory during transitions, even if Home blocking is OFF.
                    if (pkg == YOUTUBE && local == "body_feed" && control.isScrollable && dominant(area, rect)) feedViewport = true
                    val isLabelParent = onScreen &&
                        ((bar != null && local in browserToolbars) || (pkg == YOUTUBE && local in ownerContainers))
                    val scopedBounds = if (isLabelParent) Rect(rect).takeIf { b ->
                        b.intersect(area) && (trustedLabelBounds == null || b.intersect(trustedLabelBounds))
                    } else trustedLabelBounds
                    val count = control.childCount
                    // A partial/invalid tree cannot prove a unique label or absence of conflicting
                    // surfaces elsewhere. Do not inspect beyond these hard budgets, and do not block.
                    if ((depth >= 12 && count != 0) || count > 96 - allocated) return null
                    for (i in 0 until count) {
                        allocated++
                        val child = control.getChild(i) ?: return null
                        queue.add(Visit(child, depth + 1, scopedBounds))
                    }
                } finally { control.recycle() }
            }
            // Only read the specific opt-in value after proving uniqueness, scope and completeness.
            // An owner-shaped card on a proven Home listing is not evidence of the
            // current video's author. It also must not consume the opted-in label read.
            val viewer = clip || (pillarbox && selectedShortsTargets == 1)
            val ambiguousOwnerListing = bar == null && (feedViewport || (viewer && (regularWatch || nonShortsTabSelected)) ||
                // Any selected listing tab, including Home, makes an owner-shaped card
                // ambiguous without a watch/player surface. Reuse metadata already read.
                ((nonHomeTabSelected || nonShortsTabSelected) && !regularWatch && !viewer))
            val fieldRule = if (!ambiguousOwnerListing && seen == 1 && label != null) {
                val value = label.text
                val maxLength = if (bar == null) 31 else 2048
                val raw = if (value != null && value.length in 4..maxLength) value.toString() else ""
                ContentRules.matchingId(fields, when {
                    bar == null -> ContentRules.creator(raw)
                    pkg == "org.mozilla.firefox" -> firefoxDisplayHost(value,raw)
                    else -> ContentRules.hostname(raw)
                })
            } else null
            return Match(clipRequested && viewer && !feedViewport && !regularWatch && !nonShortsTabSelected,
                homeRequested && homeTabs == 1 && homeTargetProven && !nonHomeTabSelected && feedViewport && !regularWatch && !viewer, fieldRule)
        } finally {
            label?.recycle()
            while (queue.isNotEmpty()) queue.removeFirst().node.recycle()
        }
    }
}

/** Pure fail-open decisions used by the actual Android service; covered by host tests. */
internal object GuardEdges {
    fun candidate(singleAppCount:Int,focused:Boolean,pip:Boolean):Boolean = singleAppCount == 1 && focused && !pip
    fun sameWindow(actual:String?,wanted:String):Boolean = wanted.isNotBlank() && actual == wanted
    fun homeGraceLeft(pkg: String, until: Long, now: Long): Long =
        if (pkg == GranularClassifier.YOUTUBE && now >= 0L && until > now)
            (until - now).coerceAtMost(20_000L) else 0L
    fun pauseLeft(until:Long,now:Long):Long = if (until <= now || now < 0L) 0L else until - now
    fun limitLeft(minutes:Int,used:Long?):Long? =
        if (minutes !in 1..1440 || used == null || used < 0L) null else minutes * 60_000L - used
    fun delayLeft(seconds:Int,entered:Long,now:Long):Long =
        if (seconds !in 1..3600 || now < entered || entered < 0L) 0L else
            (seconds * 1000L - (now - entered)).coerceAtLeast(0L)
    fun largePlayer(width:Int,height:Int,appW:Int,appH:Int) =
        appW > 0 && appH > 0 && width > 0 && height > 0 && width.toLong() * 100 >= appW.toLong() * 82 &&
            height.toLong() * 100 >= appH.toLong() * 65
}
