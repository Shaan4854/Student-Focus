package com.shaanguard.studyfocus
import android.graphics.Rect as R
import android.view.accessibility.AccessibilityNodeInfo as N
private const val YT="com.google.android.youtube"
private const val WEB="com.android.chrome"
private const val IG="com.instagram.android"
private val auditArea=R(0,0,1000,2000)
private fun n(pkg:String,id:String?=null,r:R=auditArea,c:List<N?> = emptyList(),vis:Boolean=true,pwd:Boolean=false,edit:Boolean=false,focus:Boolean=false,select:Boolean=false,raw:String?=null,cl:String?=null,scroll:Boolean=false)=N(pkg,id?.let{"$pkg:id/$it"},r,c,vis,pwd,edit,focus,select,raw,cl,scroll)
private fun roots(pkg:String,vararg c:N?)=n(pkg,c=c.toList())
private val d=Rule(id=7L,packageName=WEB,mode="WEB_DENY",target="blocked.example")
private val y=Rule(id=8L,packageName=YT,mode="YT_DENY",target="@blocked")
private val shorts=Rule(id=10L,packageName=YT,mode="SHORTS")
private val home=Rule(id=11L,packageName=YT,mode="YT_HOME")
private val reels=Rule(id=12L,packageName=IG,mode="CLIPS")
private val url=n(WEB,"url_bar",R(100,20,900,100),raw="blocked.example")
private val bottomUrl=n(WEB,"url_bar",R(100,1600,900,1700),raw="blocked.example")
private val nativeToolbar=n(WEB,"toolbar",R(0,0,1000,150),listOf(url))
private val owner=n(YT,"video_owner",R(0,1300,1000,1550),listOf(n(YT,"channel_handle",R(50,1400,300,1490),raw="@blocked")))
private val clip=n(YT,"reel_watch_player",R(0,0,1000,1700))
private val igClip=n(IG,"clips_viewer_view_pager",R(0,0,1000,1700))
private val homeTab=n(YT,"home_tab",R(50,1850,300,1950),select=true)
private val feed=n(YT,"body_feed",R(0,0,1000,1700),scroll=true)
private var passed=0
private var failed=0
private fun audit(a:String,target:String,rules:List<Rule>,root:N,expect:GranularClassifier.Match,reads:Int){
 N.reads=0
 val out=GranularClassifier.classify(root,auditArea,target,rules)
 val good=out==expect&&N.reads==reads&&N.borrowed==0
 if(good)passed++ else failed++
 println("$a | $good | got=$out text=${N.reads} borrowed=${N.borrowed} expected=$expect text=$reads")
}
fun main(){
 val nil=GranularClassifier.Match()
 audit("P1 native toolbar positive",WEB,listOf(d),roots(WEB,nativeToolbar),GranularClassifier.Match(rule=7),1)
 audit("P2 native owner positive",YT,listOf(y),roots(YT,owner),GranularClassifier.Match(rule=8),1)
 audit("P3 Shorts positive",YT,listOf(shorts),roots(YT,clip),GranularClassifier.Match(clip=true),0)
 audit("P4 Home positive",YT,listOf(home),roots(YT,homeTab,feed),GranularClassifier.Match(home=true),0)
 audit("P5 Reels positive",IG,listOf(reels),roots(IG,igClip),GranularClassifier.Match(clip=true),0)
 audit("N1 URL label outside toolbar",WEB,listOf(d),roots(WEB,n(WEB,"toolbar",R(0,0,1000,150),listOf(bottomUrl))),nil,0)
 audit("N2 Owner handle outside owner rect",YT,listOf(y),roots(YT,n(YT,"video_owner",R(0,0,1000,150),listOf(n(YT,"channel_handle",R(50,1750,300,1800),raw="@blocked")))),nil,0)
 audit("N3 focused WebView with active non-native editor",WEB,listOf(d),roots(WEB,nativeToolbar,n(WEB,r=R(0,151,1000,2000),cl="android.webkit.WebView",focus=true,c=listOf(n(WEB,"web_field",R(0,500,900,600),edit=true,focus=true)))),nil,0)
 audit("N4 unrecognized detail list plus selected Home",YT,listOf(home),roots(YT,homeTab,n(YT,"detail_recommendations",R(0,50,1000,1850),scroll=true)),nil,0)
 audit("N5 partial watch surface overlaps clip",YT,listOf(shorts),roots(YT,clip,n(YT,"watch_player",R(-1010,0,990,1700))),nil,0)
 audit("N6 partial message thread overlaps Reels",IG,listOf(reels),roots(IG,igClip,n(IG,"message_thread",R(-1010,0,990,1700))),nil,0)
 audit("N7 partial search result overlaps creator",YT,listOf(y),roots(YT,owner,n(YT,"search_results",R(-1010,0,990,1700))),nil,0)
 audit("N8 inline clip below dominance",YT,listOf(shorts),roots(YT,n(YT,"reel_watch_player",R(0,300,800,1000))),nil,0)
 audit("N9 selected other tab prevents Shorts",YT,listOf(shorts),roots(YT,clip,n(YT,"subscriptions_tab",R(300,1850,480,1950),select=true)),nil,0)
 audit("N10 two visible owner labels deemed ambiguous",YT,listOf(y),roots(YT,owner,owner),nil,0)
 audit("N11 no metadata read when rule disabled",WEB,listOf(d.copy(enabled=false)),roots(WEB,nativeToolbar),nil,0)
 audit("N12 native password controls fail open",WEB,listOf(d),roots(WEB,nativeToolbar,n(WEB,"password_input",pwd=true)),nil,0)
 audit("N13 field label sensitive root package mismatch",WEB,listOf(d),roots("example.other",nativeToolbar),nil,0)
 println("SUMMARY passed=$passed mismatched=$failed unit=browser-parent-and-viewport-fixtures")
 check(passed==18 && failed==0) { "$failed fixture mismatches" }
}
