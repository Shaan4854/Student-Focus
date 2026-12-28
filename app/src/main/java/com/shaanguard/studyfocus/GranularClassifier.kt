package com.shaanguard.studyfocus

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as Node
import java.util.ArrayDeque

/** Experimental, opt-in signatures. Text comparisons require an explicit site or creator rule.
 * Deliberately not a claim that these undocumented resource IDs exist on every YouTube build. */
internal object GranularClassifier {
    const val YOUTUBE = "com.google.android.youtube"
    internal val shortPlayerIds = setOf("$YOUTUBE:id/reel_watch_player", "$YOUTUBE:id/reel_player_page_container")
    // Candidate signatures only. Unknown layouts never imply a match.
    private val playerIds=mapOf(YOUTUBE to shortPlayerIds,
        "com.instagram.android" to setOf("com.instagram.android:id/clips_viewer_view_pager"),
        "com.facebook.katana" to setOf("com.facebook.katana:id/reels_viewer_pager"),
        "com.snapchat.android" to setOf("com.snapchat.android:id/spotlight_view_pager"))
    fun player(pkg:String,id:String?)=id!=null&&playerIds[pkg]?.contains(id)==true
    data class Match(val clip:Boolean=false,val home:Boolean=false,val rule:Long?=null)
    /** Return decisions, never addresses. Only a separately selected rule can compare a
     * non-editing address label or creator handle. No title, form, event or description. */
    fun classify(root:Node,area:Rect,pkg:String,rules:List<Rule>):Match {
        if(root.packageName?.toString()!=pkg||area.isEmpty)return Match()
        val inspectField=rules.any{it.mode in ContentRules.fields}
        val bar=ContentRules.addressBars[pkg]
        val fieldId=if(!inspectField)null else if(bar!=null)"$pkg:id/$bar" else "$YOUTUBE:id/channel_handle"
        val queue=ArrayDeque<Pair<Node,Int>>()
        @Suppress("DEPRECATION")
        queue.add(Node.obtain(root) to 0)
        var allocated=1
        val rect=Rect()
        var clip=false
        var home=false
        var seen=0
        var match:Long?=null
        try {
            while(queue.isNotEmpty()){
                val (control,depth)=queue.removeFirst()
                try{
                    if(control.packageName?.toString()!=pkg||!control.isVisibleToUser||control.isPassword)continue
                    val id=control.viewIdResourceName
                    if(fieldId!=null && id==fieldId){
                        seen++
                        control.getBoundsInScreen(rect)
                        if(seen==1&&!control.isFocused&&!control.isEditable&&rect.intersect(area)){
                            val raw=control.text?.toString().orEmpty()
                            match=ContentRules.matchingId(rules,if(bar!=null)ContentRules.hostname(raw) else ContentRules.creator(raw))
                        }
                    }
                    if(control.isEditable)continue
                    if(player(pkg,id)){
                        control.getBoundsInScreen(rect)
                        if(rect.intersect(area)&&GuardEdges.largePlayer(rect.width(),rect.height(),area.width(),area.height()))clip=true
                    }
                    if(pkg==YOUTUBE&&id=="$YOUTUBE:id/home_tab"&&control.isSelected)home=true
                    if(clip&&!inspectField&&rules.none{it.mode=="YT_HOME"})break
                    if(depth < 12){
                        val count=control.childCount.coerceAtMost(96 - allocated)
                        for(i in 0 until count){
                            allocated++
                            control.getChild(i)?.let{queue.add(it to depth+1)}
                        }
                    }
                }finally{@Suppress("DEPRECATION") control.recycle()}
            }
        }finally{
            @Suppress("DEPRECATION")
            while(queue.isNotEmpty())queue.removeFirst().first.recycle()
        }
        return Match(clip,home,if(seen==1)match else null)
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
