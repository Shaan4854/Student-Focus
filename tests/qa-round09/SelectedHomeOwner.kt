package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N

// All accessibility nodes supplied by this host-only test are synthetic.
private val y=ContentRules.YT
private val cred=Rule(id=509L,packageName=y,mode="YT_DENY",target="@offtopic")
private val allow=Rule(id=510L,packageName=y,mode="YT_ALLOW",target="@mathclass")
private val home=Rule(id=511L,packageName=y,mode="YT_HOME")
private val shorts=Rule(id=512L,packageName=y,mode="SHORTS")
private val a=Rect(0,0,1000,2000)
private val bare=GranularClassifier.Match()
private fun n(p:String=y,id:String?=null,r:Rect=a,sel:Boolean=false,vis:Boolean=true,scroll:Boolean=false,raw:String?=null,vararg kids:N)=
    N(p,id?.let{"$p:id/$it"},r,kids.toList(),isVisibleToUser=vis,isSelected=sel,isScrollable=scroll,raw=raw)
private fun root(vararg kids:N)=N(y,rect=a,children=kids.toList())
private fun tab(which:String="home_tab",rect:Rect=Rect(40,1810,230,1970),selected:Boolean=true,visible:Boolean=true)=n(id=which,r=rect,sel=selected,vis=visible)
private fun owner(raw:String)=n(id="video_owner",r=Rect(0,1030,960,1490),kids=arrayOf(n(id="channel_handle",r=Rect(30,1090,640,1290),raw=raw)))
private val feed=n(id="body_feed",r=Rect(0,10,1000,1760),scroll=true)
private val compact=n(id="body_feed",r=Rect(15,1040,965,1500),scroll=true)
private val static=n(id="body_feed",r=Rect(0,10,1000,1760))
private val watch=n(id="watch_player",r=Rect(0,0,1000,880))
private val viewer=n(id="reel_watch_player",r=Rect(0,0,1000,1770))
private val web="com.android.chrome"
private var checks=0; private var unexpected=0; private var oldFailures=0
fun main(args:Array<String>) {
 val baseline=args.singleOrNull()=="--expect-round08"
 fun test(name:String,pkg:String,rules:List<Rule>,tree:N,want:GranularClassifier.Match,reads:Int,
          old:GranularClassifier.Match=want,oldReads:Int=reads){
    check(N.borrowed==0)
    N.reads=0
    val actual=GranularClassifier.inspect(tree,a,pkg,rules)
    val good=actual==want && N.reads==reads && N.borrowed==0
    val known=actual==old && N.reads==oldReads && N.borrowed==0
    checks++
    if(!good)oldFailures++
    if(if(baseline) !known else !good) unexpected++
    println("${if(good)"MATCH" else "MISMATCH"} $name | actual=$actual reads=${N.reads} borrowed=${N.borrowed} expected=$want/$reads")
 }
 fun case(name:String,rules:List<Rule>,tree:N,want:GranularClassifier.Match,reads:Int,old:GranularClassifier.Match=want,oldReads:Int=reads)=test(name,y,rules,tree,want,reads,old,oldReads)
 // Missing, compact and non-scrollable feed are deliberately not sufficient Home block proof.
 // Nor should an unrelated recommendation be taken for a current watch owner.
 for((key,aux) in listOf("absent" to null,"compact" to compact,"nonscrollable" to static)){
    for((rule,name) in listOf(cred to "deny",allow to "allow")){
      val nodes=listOfNotNull(tab(),aux,owner("@offtopic")).toTypedArray()
      case("listing-$key-$name",listOf(rule),root(*nodes),bare,0,GranularClassifier.Match(rule=rule.id),1)
    }
 }
 case("allowed-label-still-not-read-on-listing",listOf(allow),root(tab(),owner("@mathclass")),bare,0,bare,1)
 case("combined-creator-and-home-without-full-feed-neither",listOf(allow,home),root(tab(),compact,owner("@offtopic")),bare,0,GranularClassifier.Match(rule=allow.id),1)
 case("visible-selected-side-rail-without-watch",listOf(cred),root(tab(rect=Rect(20,100,130,300)),owner("@offtopic")),bare,0,GranularClassifier.Match(rule=cred.id),1)
 case("home-and-dominant-feed-home-only",listOf(home,allow),root(tab(),feed,owner("@offtopic")),GranularClassifier.Match(home=true),0)
 case("dominant-feed-without-tab",listOf(allow),root(feed,owner("@offtopic")),bare,0)
 case("other-selected-listing-tab",listOf(cred),root(tab("subscriptions_tab"),owner("@offtopic")),bare,0)
 case("watch-plus-selected-home-can-still-deny",listOf(cred),root(tab(),watch,owner("@offtopic")),GranularClassifier.Match(rule=cred.id),1)
 case("watch-plus-selected-home-can-still-allow",listOf(allow),root(tab(),watch,owner("@mathclass")),bare,1)
 case("watch-plus-selected-home-can-still-restrict",listOf(allow),root(tab(),watch,owner("@offtopic")),GranularClassifier.Match(rule=allow.id),1)
 case("owner-on-regular-watch-no-nav",listOf(cred),root(watch,owner("@offtopic")),GranularClassifier.Match(rule=cred.id),1)
 case("recognized-owner-container-alone-contract",listOf(cred),root(owner("@offtopic")),GranularClassifier.Match(rule=cred.id),1)
 case("hidden-tab-not-evidence",listOf(cred),root(tab(visible=false),owner("@offtopic")),GranularClassifier.Match(rule=cred.id),1)
 case("offscreen-tab-not-evidence",listOf(cred),root(tab(rect=Rect(-500,100,-401,200)),owner("@offtopic")),GranularClassifier.Match(rule=cred.id),1)
 case("unselected-tab-not-evidence",listOf(cred),root(tab(selected=false),owner("@offtopic")),GranularClassifier.Match(rule=cred.id),1)
 case("conflicting-short-player-and-home",listOf(shorts,cred),root(tab(),viewer,owner("@offtopic")),bare,0)
 case("shorts-and-owner-with-selected-shorts",listOf(shorts,cred),root(tab("shorts_tab"),viewer,owner("@offtopic")),GranularClassifier.Match(clip=true,rule=cred.id),1)
 case("shorts-without-creator-does-not-read",listOf(shorts),root(tab("shorts_tab"),viewer,owner("@offtopic")),GranularClassifier.Match(clip=true),0)
 case("home-with-watch-still-not-home",listOf(home),root(tab(),watch,feed),bare,0)
 case("disabled-creator-no-label-access",listOf(cred.copy(enabled=false)),root(owner("@offtopic")),bare,0)
 val toolbar=n(web,"toolbar",Rect(0,0,1000,160),kids=arrayOf(n(web,"url_bar",Rect(40,20,850,140),raw="blocked.example/path")))
 val wr=Rule(id=99L,packageName=web,mode="WEB_DENY",target="blocked.example")
 test("browser-unrelated-native-url-unchanged",web,listOf(wr),n(p=web,kids=arrayOf(toolbar)),GranularClassifier.Match(rule=wr.id),1)
 println("SUMMARY effective=${checks-oldFailures}/$checks mismatches=$oldFailures unexpected=$unexpected mode=${if(baseline)"R08" else "candidate"}")
 check(unexpected==0 && oldFailures==(if(baseline)9 else 0))
}
