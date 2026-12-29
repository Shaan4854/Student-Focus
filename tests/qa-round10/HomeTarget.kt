package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N

// Synthetic node IDs, rectangles and selection states only, not observed retail layouts.
private val yt=ContentRules.YT
private val h=Rule(id=71, packageName=yt,mode="YT_HOME")
private val s=Rule(id=72, packageName=yt,mode="SHORTS")
private val creator=Rule(id=73, packageName=yt,mode="YT_DENY",target="@fixture")
private fun n(id:String?, r:Rect, sel:Boolean=false, scroll:Boolean=false, visible:Boolean=true,
              raw:String?=null, vararg children:N)=N(yt,id?.let{"$yt:id/$it"},r,children.toList(),isSelected=sel,isVisibleToUser=visible,isScrollable=scroll,raw=raw)
fun main(args:Array<String>){
 val baseline=args.singleOrNull()=="--expect-round09";var total=0;var bad=0;var mismatches=0
 val a=Rect(100,200,1100,2200);val good=Rect(120,1940,335,2120)
 val land=Rect(40,60,640,420);val rail=Rect(48,70,108,130)
 val nil=GranularClassifier.Match();val home=GranularClassifier.Match(home=true)
 fun tab(r:Rect,id:String="home_tab",sel:Boolean=true,vis:Boolean=true)=n(id,r,sel=sel,visible=vis)
 fun feed(r:Rect=a)=n("body_feed",r,scroll=true)
 fun checkCase(name:String,want:GranularClassifier.Match,old:GranularClassifier.Match=want,
               area:Rect=a,rules:List<Rule> = listOf(h),reads:Int=0,children:List<N>){
    check(N.borrowed==0);N.reads=0
    val got=GranularClassifier.inspect(n(null,area,children=children.toTypedArray()),area,yt,rules)
    val expected=if(baseline) old else want
    total++;if(got!=want || N.reads!=reads || N.borrowed!=0)mismatches++
    if(got!=expected || N.reads!=reads || N.borrowed!=0)bad++
    println("${if(got==want)"MATCH" else "MISMATCH"} $name observed=$got expected=$want reads=${N.reads} borrowed=${N.borrowed}")
 }
 checkCase("legible-bottom-nav",home,children=listOf(tab(good),feed()))
 checkCase("two-pixel-selected-residue-not-navigation",nil,home,children=listOf(tab(Rect(200,2020,202,2022)),feed()))
 checkCase("full-window-selected-marker-not-navigation",nil,home,children=listOf(tab(Rect(a)),feed()))
 checkCase("large-lower-sheet-not-navigation",nil,home,children=listOf(tab(Rect(160,1270,1050,2120)),feed()))
 checkCase("central-in-content-marker-not-navigation",nil,home,children=listOf(tab(Rect(555,1370,702,1520)),feed()))
 checkCase("offscreen-fragment-cannot-prove-navigation",nil,children=listOf(tab(Rect(85,1920,145,2070)),feed()))
 checkCase("visible-good-plus-selected-residue-ambiguous",nil,children=listOf(tab(good),tab(Rect(202,2010,203,2011)),feed()))
 checkCase("two-visible-selected-home-markers-including-upper-rail",nil,home,children=listOf(tab(good),tab(Rect(105,300,175,475)),feed()))
 checkCase("duplicate-legible-target",nil,children=listOf(tab(good),tab(Rect(660,1940,860,2120)),feed()))
 checkCase("hidden-or-unselected-controls-irrelevant",home,children=listOf(tab(good),tab(Rect(a),vis=false),tab(Rect(a),sel=false),feed()))
 checkCase("regular-watch-veto",nil,children=listOf(tab(good),feed(),n("watch_player",Rect(100,200,1100,900))))
 checkCase("conflicting-short-player-veto",nil,rules=listOf(h,s),children=listOf(tab(good),feed(),n("reel_watch_player",a)))
 checkCase("shorts-still-independent",GranularClassifier.Match(clip=true),rules=listOf(h,s),children=listOf(tab(good,"shorts_tab"),n("reel_watch_player",a)))
 checkCase("known-listing-owner-remains-unread",nil,rules=listOf(h,creator),children=listOf(tab(Rect(a)),feed(),n("video_owner",a,children=arrayOf(n("channel_handle",good,raw="@fixture")))),old=home)
 checkCase("selected-compact-tab-without-feed-insufficient",nil,children=listOf(tab(good)))
 checkCase("unselected-tab-insufficient",nil,children=listOf(tab(good,sel=false),feed()))
 checkCase("landscape-upper-rail-unverified-stays-open",nil,area=land,children=listOf(tab(rail),feed(land)))
 checkCase("landscape-bottom-target",home,area=land,children=listOf(tab(Rect(90,370,160,410)),feed(land)))
 checkCase("no-selected-tab",nil,children=listOf(feed()))
 checkCase("disabled-rule",nil,rules=listOf(h.copy(enabled=false)),children=listOf(tab(good),feed()))
 println("SUMMARY outcomes=${total-mismatches}/$total mismatches=$mismatches unexpected=$bad mode=${if(baseline)"R09" else "candidate"}")
 check(bad==0 && mismatches==(if(baseline)6 else 0))
}
