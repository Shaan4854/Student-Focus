package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N
val area=Rect(0,0,1000,2000)
val yt="com.google.android.youtube"
val shots=mapOf(yt to "reel_watch_player","com.instagram.android" to "clips_viewer_view_pager","com.facebook.katana" to "reels_viewer_pager","com.snapchat.android" to "spotlight_view_pager")
fun node(p:String,id:String?=null,r:Rect=area,children:List<N> = emptyList(),visible:Boolean=true,pwd:Boolean=false,edit:Boolean=false,focus:Boolean=false,sel:Boolean=false,label:String?=null)=N(p,if(id==null)null else "$p:id/$id",r,children,visible,pwd,edit,focus,sel,label)
fun main(){
 var passed=0;var failed=0
 fun check(name:String,ok:Boolean){if(ok){passed++}else{failed++;println("MISMATCH $name")}}
 for((p,marker) in shots){val rule=Rule(id=1,packageName=p,mode=if(p==yt)"SHORTS" else "CLIPS")
  fun matched(vararg c:N):Boolean=GranularClassifier.classify(node(p,children=c.toList()),area,p,listOf(rule)).clip
  check("$p/fullscreen",matched(node(p,marker,Rect(0,80,1000,1840))))
  check("$p/plain-watch-chat-search",!matched(node(p,"watch_player",area),node(p,"shorts_tab",Rect(0,1800,160,1900))))
  check("$p/quarter-screen-inline-card",!matched(node(p,marker,Rect(0,30,550,930))))
  check("$p/partially-offscreen",!matched(node(p,marker,Rect(850,100,1850,1700))))
  check("$p/invisible",!matched(node(p,marker,visible=false)))
  check("$p/input",!matched(node(p,marker,edit=true,focus=true)))
  check("$p/foreign",!matched(node("org.fixture.unrelated",marker)))
  check("$p/focused-input-with-background-player",!matched(node(p,marker),node(p,"search",Rect(0,10,1000,80),edit=true,focus=true)))
 }
 val h=Rule(id=1,packageName=yt,mode="YT_HOME")
 check("home/outside-screen",!GranularClassifier.classify(node(yt,children=listOf(node(yt,"home_tab",Rect(1001,100,1100,200),sel=true))),area,yt,listOf(h)).home)
 val f=Rule(id=42,packageName=yt,mode="YT_DENY",target="@fixture_denied")
 fun handle()=node(yt,"channel_handle",Rect(0,50,1000,150),label="@fixture_denied")
 fun matched(c:List<N>)=GranularClassifier.classify(node(yt,children=c),area,yt,listOf(f)).rule!=null
 check("handle/two-on-screen",!matched(listOf(handle(),handle())))
 check("handle/second-beyond-node-budget",!matched(listOf(handle())+List(94){node(yt)}+handle()))
 var deep=handle();repeat(12){deep=node(yt,children=listOf(deep))}
 check("handle/second-beyond-depth-budget",!matched(listOf(handle(),deep)))
 kotlin.check(N.borrowed==0) { "Unreleased node handles: ${N.borrowed}" }; kotlin.check(failed==0) { "$failed synthetic fixture(s) failed" }
 println("SUMMARY passed=$passed mismatched=$failed unit=synthetic-node-fixtures")
}
