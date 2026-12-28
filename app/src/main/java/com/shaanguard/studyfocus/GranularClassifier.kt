package com.shaanguard.studyfocus

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as Node
import java.util.ArrayDeque

/** Experimental, opt-in structural signature. Never looks at text, URLs, titles or descriptions.
 * Deliberately not a claim that these undocumented resource IDs exist on every YouTube build. */
internal object GranularClassifier {
    const val YOUTUBE = "com.google.android.youtube"
    internal val shortPlayerIds = setOf("$YOUTUBE:id/reel_watch_player", "$YOUTUBE:id/reel_player_page_container")
    fun shorts(root: Node, area: Rect): Boolean {
        if (root.packageName?.toString() != YOUTUBE || area.width() < 1 || area.height() < 1) return false
        val queue = ArrayDeque<Pair<Node, Int>>()
        @Suppress("DEPRECATION")
        queue.add(Node.obtain(root) to 0)
        var allocated = 1
        val rect = Rect()
        try {
            while (queue.isNotEmpty()) {
                val (n, depth) = queue.removeFirst()
                try {
                    if (n.packageName?.toString() != YOUTUBE || !n.isVisibleToUser || n.isPassword || n.isEditable) continue
                    if (n.viewIdResourceName in shortPlayerIds) {
                        n.getBoundsInScreen(rect)
                        if (rect.intersect(area) && GuardEdges.largePlayer(rect.width(),rect.height(),area.width(),area.height())) return true
                    }
                    if (depth < 12) {
                        val count = n.childCount.coerceAtMost(96 - allocated)
                        for (i in 0 until count) {
                            allocated++
                            n.getChild(i)?.let { queue.add(it to depth + 1) }
                        }
                    }
                } finally { @Suppress("DEPRECATION") n.recycle() }
            }
        } finally {
            @Suppress("DEPRECATION")
            while (queue.isNotEmpty()) queue.removeFirst().first.recycle()
        }
        return false
    }
}


/** Pure fail-open decisions used by the actual Android service; covered by host tests. */
internal object GuardEdges {
    fun candidate(singleAppCount:Int,focused:Boolean,pip:Boolean):Boolean = singleAppCount == 1 && focused && !pip
    fun sameWindow(actual:String?,wanted:String):Boolean = wanted.isNotBlank() && actual == wanted
    fun pauseLeft(until:Long,now:Long):Long = if (until <= now || now < 0L) 0L else until - now
    fun limitLeft(minutes:Int,used:Long?):Long? =
        if (minutes !in 1..1440 || used == null || used < 0L) null else minutes * 60_000L - used
    fun delayLeft(seconds:Int,entered:Long,now:Long):Long =
        if (seconds !in 1..3600 || now < entered || entered < 0L) 0L else
            (seconds * 1000L - (now - entered)).coerceAtLeast(0L)
    fun largePlayer(width:Int,height:Int,appW:Int,appH:Int) =
        appW > 0 && appH > 0 && width > 0 && height > 0 && width.toLong() * 100 >= appW.toLong() * 55 &&
            height.toLong() * 100 >= appH.toLong() * 45
}
