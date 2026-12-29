package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N
/** Benign synthetic trees. No app, network, credentials, user page or browsing history. */
private class Marked(private val s:String, private val ranges:List<Pair<Int,Int>>):android.text.Spanned, CharSequence by s{
    private val tags = ranges.map{android.text.style.ForegroundColorSpan()}
    override fun toString()=s
    @Suppress("UNCHECKED_CAST")
    override fun <T> getSpans(start:Int,end:Int,type:Class<T>):Array<T> = tags.toTypedArray() as Array<T>
    override fun getSpanStart(tag:Any)=ranges[tags.indexOf(tag)].first
    override fun getSpanEnd(tag:Any)=ranges[tags.indexOf(tag)].second
}
fun main(){
    var n=0; var bad=0
    fun t(name:String, ok:Boolean){n++; if(!ok){bad++;println("MISMATCH: $name")}}
    val sites=ContentRules
    val chrome="com.android.chrome"; val ff="org.mozilla.firefox"; val yt=ContentRules.YT
    val denied=Rule(id=1,packageName=chrome,mode="WEB_DENY",target="games.example")
    val study=Rule(id=9,packageName=chrome,mode="WEB_ALLOW",target="school.example")
    val handle=Rule(id=4,packageName=yt,mode="YT_ALLOW",target="@गणितगुरु")
    val basic=handle.copy(id=7,mode="YT_DENY",target="@games")
    val home=basic.copy(id=6,mode="YT_HOME",target="")
    val bounds=Rect(0,0,1000,2000); val strip=Rect(0,0,1000,180); val address=Rect(70,25,900,130)
    val nil=GranularClassifier.Match()
    fun root(p:String,vararg c:N)=node(p,r=bounds,children=c.toList())
    fun tool(p:String,raw:String,id:String=sites.addressBars[p]?:"url_bar",parent:String="toolbar",edit:Boolean=false,focus:Boolean=false)=
        node(p,parent,strip,listOf(node(p,id,address,label=raw,edit=edit,focus=focus)))
    fun owner(raw:String)=node(yt,"video_owner",Rect(0,1050,990,1550),listOf(node(yt,"channel_handle",Rect(60,1080,600,1380),label=raw)))
    fun result(name:String,p:String,r:List<Rule>,tree:N,want:GranularClassifier.Match,reads:Int){
        N.reads=0
        val got=GranularClassifier.classify(tree,bounds,p,r)
        t("$name (got $got reads=${N.reads} outstanding=${N.borrowed}; expect $want/$reads)", got==want && N.reads==reads && N.borrowed==0)
    }
    listOf("HTTPS://School.Example.:443/","school.example:8443/test?q=https://games.example/",
        "https://school.example/[chapter]/quiz","school.example/a/75%/score","school.example?note=[draft]","school.example#%").forEachIndexed{i,v->
        t("authority-isolation-$i",sites.hostname(v)=="school.example")}
    listOf("user@school.example","https://school.example:","school.example:99999","school.example:bad",
        "https://school.example:2147483648","about:blank","https://","chrome://settings/foo","file:///school.example",
        "school.example\\bad","https://school.example/\nhere","www.ſchool.example","https://127.0.0.1",
        "https://[::1]","https://a..example","two words").forEachIndexed{i,v->t("uncertain-host-$i",sites.hostname(v)==null)}
    mapOf("games.example" to 1L,"x.games.example" to 1L,"games.example.safe.example" to 9L,
        "notgames.example" to 9L,"school.example" to null,"labs.school.example" to null,"alt.example" to null).forEach{(s,id)->
        t("scope $s",sites.matchingId(listOf(denied,study,study.copy(id=9,target="alt.example")),sites.hostname(s))==id)}
    t("explicit denial beats accepted subdomain",sites.matchingId(listOf(study,denied.copy(target="labs.school.example")),"labs.school.example")==1L)
    t("invalid empty study target must NOT become default deny",sites.matchingId(listOf(study.copy(target="not a domain")),"books.example")==null)
    t("absolute URL not an editable rules-domain",!sites.valid(study.copy(target="https://school.example/a")))
    for (p in listOf(chrome,"com.microsoft.emmx")){
        val rules=listOf(denied.copy(packageName=p))
        result("$p committed address",p,rules,root(p,tool(p,"https://games.example/season/[1]")),GranularClassifier.Match(rule=1),1)
        result("$p editing",p,rules,root(p,tool(p,"games.example",edit=true,focus=true)),nil,0)
        result("$p editable even if no keyboard",p,rules,root(p,tool(p,"games.example",edit=true)),nil,0)
        result("$p page-body text not address",p,rules,root(p,tool(p,"games.example",parent="article")),nil,0)
        result("$p title not address",p,rules,root(p,tool(p,"games.example",id="page_title")),nil,0)
        result("$p redirect to allowed site no previous-host cache",p,rules,root(p,tool(p,"school.example?from=https://games.example")),nil,1)
    }
    val ffRule=listOf(denied.copy(packageName=ff))
    val engine="org.mozilla.geckoview.GeckoView"
    val fake=tool(ff,"games.example",parent="mozac_browser_toolbar")
    result("Firefox never traverse GeckoView virtual content",ff,ffRule,root(ff,N(ff,rect=bounds,children=listOf(fake),className=engine)),nil,0)
    result("Firefox focused native GeckoView vetoes native bar",ff,ffRule,root(ff,fake,N(ff,rect=bounds,className=engine,isFocused=true)),nil,0)
    result("Firefox prose display search phrase fails open",ff,ffRule,root(ff,tool(ff,"what is gravity",parent="mozac_browser_toolbar")),nil,1)
    fun ffDisplay(value:CharSequence):N = root(ff,node(ff,"mozac_browser_toolbar",strip,listOf(
        N(ff,"$ff:id/mozac_browser_toolbar_url_view",rect=address,raw=value))))
    result("Firefox domain-looking search terms are not actual origin",ff,ffRule,ffDisplay("games.example"),nil,1)
    result("Firefox full URL as search text is also unknown",ff,ffRule,ffDisplay("https://games.example/school"),nil,1)
    val firefoxUrl="https://games.example/study"
    result("Firefox distinct native host emphasis and complete span",ff,ffRule,ffDisplay(Marked(firefoxUrl,listOf(0 to firefoxUrl.length,8 to 21))),GranularClassifier.Match(rule=1),1)
    result("Firefox merged whole-string decoration not authority",ff,ffRule,ffDisplay(Marked(firefoxUrl,listOf(0 to firefoxUrl.length))),nil,1)
    result("Firefox non-domain path decoration not authority",ff,ffRule,ffDisplay(Marked(firefoxUrl,listOf(0 to firefoxUrl.length,22 to firefoxUrl.length))),nil,1)
    result("Firefox domain emphasis on actual nested subdomain",ff,ffRule,ffDisplay(Marked("abc.games.example",listOf(0 to 17,4 to 17))),GranularClassifier.Match(rule=1),1)
    result("unsupported browser no page inspection", "my.browser",listOf(denied),root("my.browser",tool("my.browser","games.example")),nil,0)
    for ((raw,want) in listOf("@Simple.Study" to "@simple.study","@math·lab" to "@math·lab","@गणितगुरु" to "@गणितगुरु",
        "@क़लम" to "@क़लम","@क़लम" to "@क़लम","@..." to null,"@.school" to null,"@school_" to null,"@Khan" to null,
        "@Ｍath" to null,"@scहool" to null,"@गणित\u200Dगुरु" to null,"@abc🎵" to null)){
        t("handle parse: $raw",sites.creator(raw)==want)
        t("handle save: $raw",sites.valid(handle.copy(target=raw))==(want!=null))
    }
    t("broken legacy allowlist cannot catch everything",sites.matchingId(listOf(handle.copy(target="@...")),"@allowed")==null)
    t("exact, not prefixes of a channel",sites.matchingId(listOf(basic),"@games_study")==null)
    val tab=node(yt,"home_tab",Rect(0,1800,230,1970),sel=true);val feed=N(yt,"$yt:id/body_feed",Rect(0,0,1000,1700),isScrollable=true)
    result("Hindi selected study creator",yt,listOf(handle),root(yt,owner("@गणितगुरु")),nil,1)
    result("Other confirmed owner outside Hindi study list",yt,listOf(handle),root(yt,owner("@school")),GranularClassifier.Match(rule=4),1)
    result("Ambiguous punct-only owner not blocked",yt,listOf(handle),root(yt,owner("@...")),nil,1)
    result("Invalid legacy owner config, no catchall",yt,listOf(handle.copy(target="@...")),root(yt,owner("@general")),nil,0)
    result("localized ordinary title is not a handle",yt,listOf(basic),root(yt,node(yt,"title",label="@games")),nil,0)
    result("Home recommendation cannot define creator-only restriction",yt,listOf(basic),root(yt,tab,feed,owner("@games")),nil,0)
    result("Dominant Home feed even if nav control not exposed",yt,listOf(basic),root(yt,feed,owner("@games")),nil,0)
    result("Unrelated feed selection not owner",yt,listOf(basic),root(yt,node(yt,"subscriptions_tab",sel=true),owner("@games")),nil,0)
    result("Conflicting ordinary and immersive players",yt,listOf(basic),root(yt,node(yt,"watch_player"),node(yt,"reel_watch_player"),owner("@games")),nil,0)
    result("Invalid mixed allowlist read nothing",yt,listOf(handle.copy(target="@school,@...")),root(yt,owner("@games")),nil,0)
    result("Valid deny still applies next to invalid allowlist",yt,listOf(handle.copy(target="@school,@..."),basic),root(yt,owner("@games")),GranularClassifier.Match(rule=7),1)
    result("Home plus creator: Home only",yt,listOf(basic,home),root(yt,tab,feed,owner("@games")),GranularClassifier.Match(home=true),0)
    result("Normal watch confirmed owner remains eligible",yt,listOf(basic),root(yt,node(yt,"watch_player"),owner("@games")),GranularClassifier.Match(rule=7),1)
    result("Search suggestion is not video owner",yt,listOf(basic),root(yt,node(yt,"search_results"),owner("@games")),nil,0)
    result("Two candidate owners unresolved",yt,listOf(basic),root(yt,owner("@games"),owner("@school")),nil,0)
    println("SUMMARY passed=${n-bad} mismatched=$bad unit=study-browser-retry")
    check(bad==0)
}
