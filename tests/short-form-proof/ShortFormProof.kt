package com.shaanguard.studyfocus

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as Node

/** Controlled public-UI shapes, not recordings or identifier discovery from retail apps. */
private val ytPkg = GranularClassifier.YOUTUBE
private val players = listOf(
    ytPkg to "reel_watch_player", ytPkg to "reel_player_page_container",
    "com.instagram.android" to "clips_viewer_view_pager",
    "com.facebook.katana" to "reels_viewer_pager",
    "com.snapchat.android" to "spotlight_view_pager"
)
private val portrait = Rect(0, 0, 1000, 2000)
private val land = Rect(100, 50, 1900, 1050) // nonzero global display origin
private fun n(p: String, local: String? = null, r: Rect, kids: List<Node?> = emptyList(), visible: Boolean = true,
    selected: Boolean = false, scrollable: Boolean = false, edit: Boolean = false, focused: Boolean = false,
    password: Boolean = false, userText: String? = null, cls: String? = null): Node =
    Node(p, local?.let { "$p:id/$it" }, r, kids, visible, password, edit, focused, selected, userText, cls, scrollable)
private fun rule(p: String, m:String = if(p == ytPkg) "SHORTS" else "CLIPS") = Rule(id=7,packageName=p,mode=m)
private var passed=0
private var failed=0
private fun test(label:String, p:String, a:Rect, rules:List<Rule>, clip:Boolean, home:Boolean=false, vararg nodes:Node) {
    Node.reads=0
    val match=GranularClassifier.classify(n(p,r=a,kids=nodes.toList()),a,p,rules)
    val ok=match.clip==clip && match.home==home && match.rule==null && Node.reads==0 && Node.borrowed==0
    if(ok) passed++ else {failed++;println("MISMATCH $label ($p): expected clip=$clip/home=$home got $match reads=${Node.reads} borrowed=${Node.borrowed}")}
}
fun main() {
    for ((p,id) in players) {
        val r=listOf(rule(p))
        fun t(label:String,expected:Boolean,vararg n:Node) = test(label,p,portrait,r,expected,false,*n)
        val dedicated=n(p,id,Rect(10,50,990,1900))
        t("dedicated",true,dedicated)
        t("inline shelf",false,n(p,id,Rect(0,20,400,720)))
        t("portrait width cutoff just below",false,n(p,id,Rect(91,100,910,1800)))
        t("edge-only visible",false,n(p,id,Rect(950,0,1900,1900)))
        t("hidden parent cannot provide marker",false,n(p,r=portrait,kids=listOf(dedicated),visible=false))
        t("ordinary surface including a misleading English string",false,n(p,"normal_video",portrait,userText="Shorts Reels Spotlight"))
        t("ordinary surface including a misleading Hindi string",false,n(p,"normal_video",portrait,userText="शॉर्ट्स रील्स स्पॉटलाइट"))
        t("changed or absent ID does not guess from shape",false,n(p,null,portrait))
        t("lookalike ID",false,n(p,id+"_preview",portrait))
        t("proper ID+other package",false,n("other.example",id,portrait))
        t("empty chat conflicts",false,dedicated,n(p,"direct_thread",portrait))
        t("listing conflicts",false,dedicated,n(p,"search_results",portrait))
        t("ordinary watch conflicts",false,dedicated,n(p,"watch_player",portrait))
        t("editable hardware focus conflicts",false,dedicated,n(p,r=portrait,edit=true,focused=true))
        t("password sensitivity",false,dedicated,n(p,r=portrait,password=true))
        t("opaque focused web surface",false,dedicated,n(p,r=portrait,focused=true,cls="android.webkit.WebView"))
        t("app supplies no native proof in WebView",false,n(p,r=portrait,kids=listOf(dedicated),cls="android.webkit.WebView"))
        t("stale missing child",false,n(p,r=portrait,kids=listOf(dedicated,null)))
        t("tree beyond hard budget",false,n(p,r=portrait,kids=listOf(dedicated)+List(96){n(p,r=portrait)}))
        test("disabled",p,portrait,listOf(rule(p).copy(enabled=false)),false,false,dedicated)
        test("wrong-mode",p,portrait,listOf(rule(p,if(p==ytPkg)"CLIPS" else "SHORTS")),false,false,dedicated)
    }
    val p=ytPkg
    val only=listOf(rule(p))
    val both=only+rule(p,"YT_HOME").copy(id=8)
    val feed=n(p,"body_feed",portrait,scrollable=true)
    val player=n(p,"reel_watch_player",portrait)
    test("YouTube contradictory dominant feed + viewer, Shorts-only",p,portrait,only,false,false,feed,player)
    test("YouTube contradictory dominant feed + viewer, simultaneous rules",p,portrait,both,false,false,feed,player)
    test("offscreen feed does not invalidate viewer",p,portrait,only,true,false,
        player,n(p,"body_feed",Rect(1100,0,2100,2000),scrollable=true))
    test("small/hidden list does not invalidate viewer",p,portrait,only,true,false,
        player,n(p,"body_feed",Rect(0,1900,200,2000),scrollable=true))
    test("generic feed alone is not Home",p,portrait,both,false,false,feed)
    // Narrow, portrait-proportioned content can be a genuine pillarbox in landscape.
    val frame=Rect(755,80,1245,1000) // 490x920, fully contained & centered
    val bottom=n(p,"shorts_tab",Rect(840,940,970,1030),selected=true)
    val rail=n(p,"shorts_tab",Rect(115,465,240,585),selected=true)
    val alternate=n(p,"home_tab",Rect(115,100,240,220),selected=true)
    for(id in players.filter{it.first==p}.map{it.second}){
        val narrow=n(p,id,frame)
        fun l(name:String,ok:Boolean,vararg nodes:Node)=test(name,p,land,both,ok,false,*nodes)
        l("confirmed landscape pillarbox + bottom tab",true,narrow,bottom)
        l("confirmed landscape pillarbox + side rail",true,rail,narrow)
        l("pillarbox alone insufficient",false,narrow)
        l("tab without a player insufficient",false,bottom)
        l("two selected nav confirmations ambiguous",false,narrow,bottom,rail)
        l("selected conflicting primary tab",false,narrow,bottom,alternate)
        l("wrong tab location",false,narrow,n(p,"shorts_tab",Rect(850,400,970,510),selected=true))
        l("tiny selected pixel",false,narrow,n(p,"shorts_tab",Rect(200,1000,201,1001),selected=true))
        l("ordinary video with Shorts tab",false,narrow,bottom,n(p,"watch_player",land))
        l("mixed home-feed transition",false,narrow,rail,n(p,"body_feed",land,scrollable=true))
        l("editor even when nav looks right",false,narrow,rail,n(p,r=land,edit=true,focused=true))
        l("not full-height",false,n(p,id,Rect(800,250,1200,790)),rail)
        l("not centered",false,n(p,id,Rect(250,80,745,1000)),rail)
        l("oversized clipped candidate",false,n(p,id,Rect(755,0,1245,1000)),rail)
        l("wrong aspect narrow stripe",false,n(p,id,Rect(970,80,1030,1000)),rail)
        l("unselected tab",false,narrow,n(p,"shorts_tab",Rect(115,465,240,585)))
        l("hidden tab",false,narrow,n(p,"shorts_tab",Rect(115,465,240,585),visible=false,selected=true))
        l("changed identifier is not guessed",false,n(p,id+"_new",frame),rail)
    }
    // Other packages have no independent primary-tab signature here.
    for((pkg,id) in players.filter{it.first!=p}){
        test("no landscape relaxation for unproved package",pkg,land,listOf(rule(pkg)),false,false,
            n(pkg,id,frame),n(pkg,"shorts_tab",Rect(115,465,240,585),selected=true))
    }
    println("SHORT-FORM PROOF: pass=$passed fail=$failed total=${passed+failed}; synthetic Kotlin/stub inputs only")
    check(failed==0)
}
