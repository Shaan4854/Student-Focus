package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as Node

/** No retail node signatures added. Explicit inconsistent-window inputs and same-window
 * positive controls, using existing classifier IDs only. */
private val ytOrigin=GranularClassifier.YOUTUBE
private val windowArea=Rect(0,0,1000,2000)
private val wideArea=Rect(100,50,1900,1050)
private fun o(pkg:String?,id:String?=null,r:Rect=windowArea,children:List<Node?> = emptyList(),
    visible:Boolean=true,selected:Boolean=false,scroll:Boolean=false,text:String?=null,window:Int=41,important:Boolean=true):Node=
    Node(pkg,id?.let{"$pkg:id/$it"},r,children,visible,isSelected=selected,raw=text,isScrollable=scroll,windowId=window,isImportantForAccessibility=important)
private val playersOrigin=listOf(
    ytOrigin to "reel_watch_player",
    ytOrigin to "reel_player_page_container",
    "com.instagram.android" to "clips_viewer_view_pager",
    "com.facebook.katana" to "reels_viewer_pager",
    "com.snapchat.android" to "spotlight_view_pager")
private val nilOrigin=GranularClassifier.Match()
private val yesClip=GranularClassifier.Match(clip=true)
private var originCount=0;private var originFailed=0
private fun verify(label:String,pkg:String,rules:List<Rule>,children:List<Node?>,expect:GranularClassifier.Match,
    reads:Int=0,area:Rect=windowArea,rootId:Int=41,unvisited:List<Node> = emptyList()) {
    Node.reads=0
    val prior=unvisited.map{it.childRequests}
    val result=GranularClassifier.classify(o(pkg,r=area,children=children,window=rootId),area,pkg,rules)
    val ok=result==expect&&Node.reads==reads&&Node.borrowed==0&&unvisited.map{it.childRequests}==prior
    originCount++;if(!ok)originFailed++
    println("${if(ok)"PASS" else "FAIL"} $label; match=$result reads=${Node.reads} borrowed=${Node.borrowed}")
}
fun main() {
    for((pkg,id) in playersOrigin) {
        val rules=listOf(Rule(id=7L,packageName=pkg,mode=if(pkg==ytOrigin)"SHORTS" else "CLIPS"))
        val current=o(pkg,id)
        val stale=o(pkg,id,window=98)
        val staleOther=o(pkg,"ordinary_fixture",window=98)
        verify("$pkg $id: same-window dedicated deep-link/no tab",pkg,rules,listOf(current),yesClip)
        verify("$pkg $id: exact marker from stale other window",pkg,rules,listOf(stale),nilOrigin,unvisited=listOf(stale))
        verify("$pkg $id: current marker then visible same-target stale branch",pkg,rules,listOf(current,staleOther),nilOrigin,unvisited=listOf(staleOther))
        verify("$pkg $id: visible stale branch then current marker",pkg,rules,listOf(staleOther,current),nilOrigin,unvisited=listOf(staleOther))
        val hidden=o(pkg,id,visible=false,window=98)
        verify("$pkg $id: hidden stale branch stays irrelevant",pkg,rules,listOf(current,hidden),yesClip,unvisited=listOf(hidden))
        val foreign=o("fixture.foreign",children=listOf(o(pkg,"watch_player")),window=98)
        val unknown=o(null,children=listOf(o(pkg,"message_thread")),window=98)
        verify("$pkg $id: irrelevant foreign/null-package wrappers not scanned or vetoed",pkg,rules,
            listOf(foreign,current,unknown),yesClip,unvisited=listOf(foreign,unknown))
    }
    // The service does not ask for nonimportant views. If one is nevertheless
    // delivered, it follows existing visibility/origin rules without new metadata reads.
    val currentClip=o(ytOrigin,"reel_watch_player")
    val onlyShorts=listOf(Rule(id=7L,packageName=ytOrigin,mode="SHORTS"))
    verify("delivered nonimportant current-window decoration is not a veto",ytOrigin,onlyShorts,
        listOf(currentClip,o(ytOrigin,"fixture_decor",important=false)),yesClip)
    verify("delivered visible same-target nonimportant stale-window branch is still inconsistent",ytOrigin,onlyShorts,
        listOf(currentClip,o(ytOrigin,"fixture_decor",window=98,important=false)),nilOrigin)
    val hiddenDecor=o(ytOrigin,"fixture_decor",visible=false,window=98,important=false)
    verify("hidden nonimportant stale-window decoration remains irrelevant",ytOrigin,onlyShorts,
        listOf(currentClip,hiddenDecor),yesClip,unvisited=listOf(hiddenDecor))
    // A mismatching node cannot supply either half of a corroborated landscape proof.
    val shots=listOf(Rule(id=7L,packageName=ytOrigin,mode="SHORTS"))
    val pane=Rect(755,80,1245,1000);val tab=Rect(115,465,240,585)
    val player=o(ytOrigin,"reel_watch_player",pane)
    val nav=o(ytOrigin,"shorts_tab",tab,selected=true)
    verify("pillarbox: both cues from current window",ytOrigin,shots,listOf(player,nav),yesClip,area=wideArea)
    verify("pillarbox: stale selected nav cannot corroborate",ytOrigin,shots,
        listOf(player,o(ytOrigin,"shorts_tab",tab,selected=true,window=98)),nilOrigin,area=wideArea)
    verify("pillarbox: stale exact player cannot corroborate",ytOrigin,shots,
        listOf(o(ytOrigin,"reel_watch_player",pane,window=98),nav),nilOrigin,area=wideArea)
    val homes=listOf(Rule(id=8L,packageName=ytOrigin,mode="YT_HOME"))
    val homeRect=Rect(100,1800,300,1980)
    val home=o(ytOrigin,"home_tab",homeRect,selected=true);val feed=o(ytOrigin,"body_feed",scroll=true)
    verify("Home: both cues current",ytOrigin,homes,listOf(home,feed),GranularClassifier.Match(home=true))
    verify("Home: stale feed cannot corroborate",ytOrigin,homes,listOf(home,o(ytOrigin,"body_feed",scroll=true,window=98)),nilOrigin)
    verify("Home: stale selected tab cannot corroborate",ytOrigin,homes,
        listOf(o(ytOrigin,"home_tab",homeRect,selected=true,window=98),feed),nilOrigin)
    // Additional privacy control: the opted-in field must still originate within the current window.
    val chrome="com.android.chrome";val web=listOf(Rule(id=10L,packageName=chrome,mode="WEB_DENY",target="blocked.example"))
    val box=Rect(0,0,1000,160);val field=Rect(50,20,950,140)
    fun bar(id:Int=41)=o(chrome,"url_bar",field,text="https://blocked.example/a",window=id)
    fun toolbar(label:Node,id:Int=41)=o(chrome,"toolbar",box,listOf(label),window=id)
    val url=bar();val normalToolbar=toolbar(url)
    verify("browser native current field",chrome,web,listOf(normalToolbar),GranularClassifier.Match(rule=10L),1)
    verify("browser stale label: no field read",chrome,web,listOf(toolbar(bar(98))),nilOrigin)
    val staleToolbar=toolbar(bar(),98)
    verify("browser stale toolbar: no descendant fetch/field read",chrome,web,listOf(staleToolbar),nilOrigin,unvisited=listOf(staleToolbar))
    val foreign=o("fixture.foreign",children=listOf(o(chrome,"url_bar",field,text="other.example")),window=98)
    verify("browser unrelated foreign child does not veto native field",chrome,web,listOf(foreign,normalToolbar),
        GranularClassifier.Match(rule=10L),1,unvisited=listOf(foreign))
    val creators=listOf(Rule(id=11L,packageName=ytOrigin,mode="YT_DENY",target="@fixture_denied"))
    fun handle(id:Int=41)=o(ytOrigin,"channel_handle",field,text="@fixture_denied",window=id)
    fun owner(label:Node,id:Int=41)=o(ytOrigin,"video_owner",box,listOf(label),window=id)
    verify("creator native current owner field",ytOrigin,creators,listOf(owner(handle())),GranularClassifier.Match(rule=11L),1)
    verify("creator stale handle: no field read",ytOrigin,creators,listOf(owner(handle(98))),nilOrigin)
    val staleOwner=owner(handle(),98)
    verify("creator stale owner: no descendant fetch/field read",ytOrigin,creators,listOf(staleOwner),nilOrigin,unvisited=listOf(staleOwner))
    println("WINDOW ORIGIN: pass=${originCount-originFailed} fail=$originFailed total=$originCount; synthetic metadata only")
    check(originFailed==0)
}
