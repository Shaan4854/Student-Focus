package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N
fun main(){
 var passed=0; var failed=0
 fun t(name:String,ok:Boolean){if(ok)passed++ else {failed++;println("MISMATCH $name")}}
 val all=Rect(0,0,1000,2000);val bottom=Rect(100,1800,300,1960);val top=Rect(80,20,950,140)
 val shorts=Rule(id=10,packageName=yt,mode="SHORTS")
 val home=Rule(id=11,packageName=yt,mode="YT_HOME")
 val deny=Rule(id=12,packageName=yt,mode="YT_DENY",target="@fixture_denied")
 val allow=Rule(id=13,packageName=yt,mode="YT_ALLOW",target="@fixture_good")
 val chrome="com.android.chrome";val web=Rule(id=14,packageName=chrome,mode="WEB_DENY",target="blocked.example")
 fun classify(p:String,r:List<Rule>,vararg c:N):GranularClassifier.Match{
   N.reads=0;return GranularClassifier.classify(node(p,children=c.toList()),all,p,r)
 }
 val sh=node(yt,"reel_watch_player",Rect(0,30,1000,1800))
 val st=node(yt,"shorts_tab",bottom,sel=true)
 val ht=node(yt,"home_tab",bottom,sel=true)
 val feed=N(yt,"$yt:id/body_feed",Rect(0,0,1000,1800),isScrollable=true)
 val watch=node(yt,"watch_player",Rect(0,0,1000,1100))
 val edit=node(yt,"input",top,edit=true,focus=true)
 val mark=node(yt,"channel_handle",top,label="@fixture_denied")
 val owner=node(yt,"channel_header_container",Rect(0,0,1000,400),listOf(mark))
 val both=listOf(shorts,home)
 t("shorts alone in selected tab",classify(yt,listOf(shorts),st,sh).clip)
 t("enabling Home cannot disable Shorts",classify(yt,both,st,sh).clip)
 t("selected Shorts cannot trigger Home",!classify(yt,both,st,sh).home)
 t("realistic selected Home + feed evidence",classify(yt,both,ht,feed).home)
 t("Home/feed does not trigger Shorts",!classify(yt,both,ht,feed).clip)
 t("Home tab alone insufficient",!classify(yt,both,ht).home)
 t("Home plus watch context fails open",!classify(yt,both,ht,feed,watch).home)
 t("clip with explicit watch fails open",!classify(yt,both,sh,watch).clip)
 t("clip with DM/thread metadata fails open",!classify(yt,both,sh,node(yt,"message_thread")).clip)
 t("offscreen Home cannot supply Home evidence",!classify(yt,both,feed,node(yt,"home_tab",Rect(-1000,1800,-700,1950),sel=true)).home)
 t("field-in-owner positive",classify(yt,listOf(deny),owner).rule==12L && N.reads==1)
 t("normal search handle alone",classify(yt,listOf(deny),mark).rule==null && N.reads==0)
 t("search-result denies only under confident context",classify(yt,listOf(deny),owner,node(yt,"search_results")).rule==null && N.reads==0)
 t("no interested field rule => no label read",classify(yt,listOf(shorts),owner).rule==null && N.reads==0)
 t("focused-editor abort before field read",classify(yt,listOf(deny),owner,edit).rule==null && N.reads==0)
 t("hidden unrelated label cannot block",classify(yt,listOf(deny),node(yt,"channel_header",children=listOf(mark),visible=false)).rule==null && N.reads==0)
 t("password subtree causes no field read",classify(yt,listOf(deny),owner,node(yt,"account",pwd=true)).rule==null && N.reads==0)
 t("two trusted owners ambiguous",classify(yt,listOf(deny),owner,owner).rule==null && N.reads==0)
 t("one owner + one ordinary visible duplicate ambiguous",classify(yt,listOf(deny),owner,mark).rule==null && N.reads==0)
 val flat=ArrayList<N>().apply{add(owner);repeat(94){add(node(yt))};add(mark)}
 t("trusted owner + beyond node budget cannot win",classify(yt,listOf(deny),*flat.toTypedArray()).rule==null && N.reads==0)
 var deep=mark; repeat(12){deep=node(yt,children=listOf(deep))}
 t("trusted owner + beyond depth budget cannot win",classify(yt,listOf(deny),owner,deep).rule==null && N.reads==0)
 t("creator in allowed set",classify(yt,listOf(allow),node(yt,"video_owner",children=listOf(node(yt,"channel_handle",top,label="@fixture_good")))).rule==null && N.reads==1)
 t("disabled rules do not inspect",classify(yt,listOf(deny.copy(enabled=false)),owner).rule==null && N.reads==0)
 t("foreign rule ignored",classify(yt,listOf(deny.copy(packageName=chrome)),owner).rule==null && N.reads==0)
 val addr=node(chrome,"url_bar",top,label="https://blocked.example/a")
 val toolbar=node(chrome,"toolbar",Rect(0,0,1000,160),listOf(addr))
 t("native browser toolbar address",classify(chrome,listOf(web),toolbar).rule==14L && N.reads==1)
 t("page text pretending url is not toolbar",classify(chrome,listOf(web),addr).rule==null && N.reads==0)
 t("editing browser bar fails open",classify(chrome,listOf(web),node(chrome,"toolbar",children=listOf(node(chrome,"url_bar",top,edit=true,focus=true,label="https://blocked.example")))).rule==null && N.reads==0)
 t("browser WebView cannot supply chrome",classify(chrome,listOf(web),N(chrome,null,all,listOf(toolbar),className="android.webkit.WebView")).rule==null && N.reads==0)
 t("wrong-package owned toolbar has no access",classify(chrome,listOf(web),node("com.fixture.other",children=listOf(toolbar))).rule==null && N.reads==0)
 kotlin.check(N.borrowed==0) { "Unreleased node handles: ${N.borrowed}" }; kotlin.check(failed==0) { "$failed synthetic fixture(s) failed" }
 println("SUMMARY passed=$passed mismatched=$failed unit=combined-rule-and-field-read-fixtures")
}
