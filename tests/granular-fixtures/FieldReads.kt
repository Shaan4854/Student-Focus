package com.shaanguard.studyfocus
import android.view.accessibility.AccessibilityNodeInfo as N
import android.graphics.Rect
private const val WEB="com.android.chrome"
private const val YT="com.google.android.youtube"
private fun ordinary(pkg:String)=N(pkg)
private fun node(pkg:String,id:String?=null,children:List<N?>,cl:String?="android.widget.LinearLayout")=N(pkg,id,children=children.toMutableList(),className=cl)
private fun bar(x:String,focused:Boolean=false,editable:Boolean=false,visible:Boolean=true,rect:Rect=Rect(110,20,910,90))=N(WEB,"$WEB:id/url_bar",raw=x,isFocused=focused,isEditable=editable,isVisibleToUser=visible,rect=rect)
private fun toolbar(vararg c:N?)=node(WEB,"$WEB:id/toolbar",c.toList())
private fun owner(vararg c:N?)=node(YT,"$YT:id/video_owner",c.toList())
private fun handle(s:String)=N(YT,"$YT:id/channel_handle",raw=s)
var fail=0;var count=0
private fun c(label:String,pkg:String, mode:String,target:String,n:N,expect:Boolean,read:Int){N.reads=0;val result=GranularClassifier.classify(n,Rect(0,0,1000,1000),pkg,listOf(Rule(id=42L,packageName=pkg,mode=mode,target=target)));val b=result.rule==42L;count++;if(b!=expect||N.reads!=read)fail++;println("$label: blocked=$b fieldReads=${N.reads}, "+if(b==expect&&N.reads==read)"OK" else "NOT EXPECTED")}
fun main(){
 fun root(vararg c:N?)=node(WEB,null,c.toList())
 fun web(label:String,n:N,expect:Boolean=false,read:Int=0)=c(label,WEB,"WEB_DENY","games.test",n,expect,read)
 fun allowed(label:String,n:N,expect:Boolean=false,read:Int=0)=c(label,WEB,"WEB_ALLOW","school.test",n,expect,read)
 fun yt(label:String,n:N,expect:Boolean=false,read:Int=0)=c(label,YT,"YT_ALLOW","@school",n,expect,read)
 web("single recognized native address",root(toolbar(bar("games.test"))),true,1)
 allowed("allowed study subdomain",root(toolbar(bar("https://news.school.test/section"))),false,1)
 web("focused editing address",root(toolbar(bar("games.test",focused=true,editable=true))))
 web("hidden bar",root(toolbar(bar("games.test",visible=false))))
 web("two divergent addresses",root(toolbar(bar("games.test")),toolbar(bar("school.test"))))
 val trunc=root(toolbar(bar("games.test")));repeat(94){trunc.children.add(ordinary(WEB))};trunc.children.add(toolbar(bar("school.test")));web("second bar beyond cap",trunc)
 val deep=root(toolbar(bar("games.test")));var parent=deep;repeat(13){val ch=ordinary(WEB);parent.children.add(ch);parent=ch};parent.children.add(toolbar(bar("school.test")));web("second bar below depth 12",deep)
 web("missing live child",root(toolbar(bar("games.test")),null))
 web("separate focused editor with old label",root(toolbar(bar("games.test")),N(WEB,isFocused=true,isEditable=true)))
 yt("only search-row handle",node(YT,null,listOf(node(YT,"$YT:id/search_results",listOf(handle("@other"))))))
 yt("unscoped non-search handle",node(YT,null,listOf(handle("@other"))))
 yt("owner under native recognized structure",node(YT,null,listOf(owner(handle("@other")))),true,1)
 yt("allowlisted owner in native structure",node(YT,null,listOf(owner(handle("@school")))),false,1)
 yt("multiple handles under mixed scope",node(YT,null,listOf(owner(handle("@other")),handle("@school"))))
 web("page control not native bar",root(node(WEB,null,listOf(toolbar(bar("games.test"))),"android.webkit.WebView")))
 web("non-native standalone url label",root(bar("games.test")))
 web("only a pixel of address visible",root(toolbar(bar("games.test",rect=Rect(999,0,1200,31)))))
 web("password field elsewhere",root(toolbar(bar("games.test")),N(WEB,isPassword=true)))
 web("host suffix lookalike domain",root(toolbar(bar("notgames.test"))),false,1)
 web("proper subdomain deny",root(toolbar(bar("child.games.test"))),true,1)
 web("URL with userinfo shouldn't classify",root(toolbar(bar("https://school.test@games.test/"))),false,1)
 c("unrelated package cannot inspect website fields",YT,"WEB_DENY","games.test",node(YT,null,listOf(handle("@other"))),false,0)
 kotlin.check(N.borrowed==0); kotlin.check(fail==0) { "$fail field-read fixture(s) failed" }
 println("RESULT: "+(count-fail)+"/"+count)
}
