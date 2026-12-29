package com.shaanguard.studyfocus

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N

/** Independent cross-feature combinations. Authored test IDs, no foreign application access. */
object IntegrationConflicts {
    private val yt=GranularClassifier.YOUTUBE
    private val wide=Rect(83,47,2083,1047)
    private val tall=Rect(31,17,1031,2017)
    private fun n(p:String,id:String?,r:Rect,kids:List<N?> = emptyList(),selected:Boolean=false,
                  scroll:Boolean=false,raw:String?=null)=N(p,id?.let{"$p:id/$it"},r,kids,true,false,false,false,selected,raw,null,scroll)
    private fun rule(p:String,mode:String,id:Long,target:String="")=Rule(id=id,packageName=p,mode=mode,target=target)
    private val errors=mutableListOf<String>();private val counts=linkedMapOf<String,Int>()
    private fun test(group:String,name:String,p:String,r:Rect,rs:List<Rule>,nodes:List<N?>,expect:GranularClassifier.Match,noRead:Boolean=false){
        N.reads=0;val out=GranularClassifier.classify(n(p,null,r,nodes),r,p,rs)
        counts[group]=(counts[group]?:0)+1
        if(out!=expect||N.borrowed!=0 ||N.reads>1||(noRead&&N.reads!=0))errors+="$group: $name expected $expect, got $out reads=${N.reads}, borrowed=${N.borrowed}"
    }
    @JvmStatic fun main(args:Array<String>){
        val scope="native scope";val nav="wide geometric boundary";val cfg="invalid configuration";val nil=GranularClassifier.Match()
        val shorts=rule(yt,"SHORTS",1);val home=rule(yt,"YT_HOME",2);val deny=rule(yt,"YT_DENY",3,"@distract")
        val owner=n(yt,"video_owner",tall,listOf(n(yt,"channel_handle",tall,raw="@distract")))
        val shortsTab=n(yt,"shorts_tab",Rect(42,940,137,1015),selected=true)
        val tabGood=n(yt,"shorts_tab",Rect(96,940,251,1031),selected=true)
        val homeTab=n(yt,"home_tab",Rect(149,1747,355,1980),selected=true)
        val playlist=n(yt,"reel_watch_player",tall);val plainFeed=n(yt,"body_feed",tall,scroll=true)
        val feedWithOwner=n(yt,"body_feed",tall,listOf(owner),scroll=true)
        val scopedWatch=n(yt,"watch_player",tall,listOf(owner))
        val rs=listOf(shorts,home,deny)
        for(order in listOf(false,true)){
            fun order(n:List<N?>)=if(order)n.reversed() else n
            test(scope,"definite normal watch owner, independently active creator rule",yt,tall,rs,order(listOf(scopedWatch)),GranularClassifier.Match(rule=3))
            test(scope,"no creator reading for Shorts-only on regular watch",yt,tall,listOf(shorts),order(listOf(scopedWatch)),nil,true)
            test(scope,"Home plus creator description under scrolling Home feed; not current video",yt,tall,rs,order(listOf(homeTab,feedWithOwner)),GranularClassifier.Match(home=true),true)
            test(scope,"Home+Shorts dominant transition even with a nested feed creator",yt,tall,rs,order(listOf(playlist,homeTab,feedWithOwner)),nil,true)
            test(scope,"Home+Shorts transition even with owner from another still-visible subtree",yt,tall,rs,order(listOf(playlist,owner,plainFeed)),nil,true)
            test(scope,"no Home/Short rule requested does not turn a Home recommendation into channel policy",yt,tall,listOf(deny),order(listOf(homeTab,feedWithOwner)),nil,true)
            test(scope,"unknown or changed owner name with valid query rule",yt,tall,rs,order(listOf(n(yt,"video_owner",tall,listOf(n(yt,"channel_handle",tall,raw="@"))))),nil)
        }
        // Angled letterboxing/rotated window: jitter and width/height boundaries are independent
        // of how one proves the selected tab. 82%+ height and <=5% centered, 0.42..0.80 tall.
        for(height in listOf(819,820,821,999))for(width in listOf(280,345,348,482,650,700,900))
          for(delta in listOf(-101,-100,-99,0,99,100,101)){
            val cx=wide.centerX()+delta;val top=wide.top+(wide.height()-height)/2
            val rect=Rect(cx-width/2,top,cx-width/2+width,top+height)
            val target=n(yt,"reel_player_page_container",rect)
            val yes=height>=820&&width*100L in (height*42L)..(height*80L)&&kotlin.math.abs(delta)<=100
            test(nav,"$width x $height off $delta",yt,wide,listOf(shorts),listOf(target,tabGood),GranularClassifier.Match(clip=yes),true)
        }
        val q=n(yt,"reel_player_page_container",Rect(844,110,1322,1010))
        val sideOther=n(yt,"subscription_tab",Rect(110,400,270,510),selected=true)
        val feedWide=n(yt,"body_feed",wide,scroll=true)
        for(ns in listOf(listOf(q),listOf(q,shortsTab),listOf(q,tabGood,sideOther),listOf(q,tabGood,feedWide),listOf(q,tabGood,tabGood))){
            test(nav,"weak or conflicting nav via both rule configurations",yt,wide,listOf(shorts,home),ns,nil,true)
        }
        val wideOwner=n(yt,"video_owner",wide,listOf(n(yt,"channel_handle",wide,raw="@distract")))
        val wideWatch=n(yt,"watch_player",wide)
        for(order in listOf(false,true)){
            fun sorted(ns:List<N?>)=if(order)ns.reversed() else ns
            for(p in listOf(q,n(yt,"reel_player_page_container",wide))){
                val widthName=if(p===q)"pillarbox" else "wide"
                test(scope,"$widthName confidently selected dedicated viewer and matching scoped creator",yt,wide,rs,sorted(listOf(p,tabGood,wideOwner)),GranularClassifier.Match(clip=true,rule=3))
                test(scope,"$widthName has conflicting active Shorts and subscription destinations; creator not attributable",yt,wide,rs,sorted(listOf(p,tabGood,sideOther,wideOwner)),nil,true)
                test(scope,"$widthName contradicts normal watch; owner not attributable",yt,wide,rs,sorted(listOf(p,tabGood,wideWatch,wideOwner)),nil,true)
            }
        }
        val parsers=ContentRules.addressBars.map { (p,id) -> Triple(p,"WEB_ALLOW",n(p,"toolbar",tall,listOf(n(p,id,tall,raw="school.example")))) }+
            Triple(yt,"YT_ALLOW",n(yt,"watch_player",tall,listOf(n(yt,"video_owner",tall,listOf(n(yt,"channel_handle",tall,raw="@school"))))))
        for((p,mode,node) in parsers) {
            val good=if(p==yt)"@school" else "school.example"
            val bad=if(p==yt)"@other" else "other.example"
            val valid=rule(p,mode,40,good);val dn=rule(p,if(p==yt)"YT_DENY" else "WEB_DENY",41,bad)
            val malformed=listOf("","??","${good},","${good},not a target",List(21){good}.joinToString(","),"x".repeat(514))
            for(m in malformed) {
                val broken=valid.copy(id=42,target=m)
                test(cfg,"malformed rule alone stays inactive",p,tall,listOf(broken),listOf(node),nil,true)
                test(cfg,"malformed alongside allowed cannot narrow companion",p,tall,listOf(broken,valid),listOf(node),nil)
                test(cfg,"malformed plus nonmatching deny does not become deny all",p,tall,listOf(dn,broken),listOf(node),nil)
            }
        }
        counts.forEach{(name,count)->println("GROUP $name assertions=$count failed=${errors.count {it.startsWith("$name:")}}")}
        errors.take(18).forEach{println("FAIL $it")}
        println("INTEGRATION assertions=${counts.values.sum()} failed=${errors.size}; synthetic only")
        check(errors.isEmpty())
    }
}
