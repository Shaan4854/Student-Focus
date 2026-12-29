package com.shaanguard.studyfocus

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N
import java.time.*
import java.util.Locale
import java.util.Random

// Calls the actual production code, with only Android Rect/Node supplied by the project's
// synthetic fixture shims. All strings are invented; no installed app UI or private data.
object Adversarial {
    private val failure=mutableListOf<String>();private val counts=linkedMapOf<String,Int>()
    private var group=""
    private val area=Rect(0,0,1000,2000)
    private const val yt="com.google.android.youtube";private const val chrome="com.android.chrome"
    private fun t(ok:Boolean,name:String){counts[group]=(counts[group]?:0)+1;if(!ok)failure+=group+":"+name}
    private fun n(p:String,id:String?=null,r:Rect=area,c:List<N?> = emptyList(),visible:Boolean=true,selected:Boolean=false,
                  editable:Boolean=false,focused:Boolean=false,password:Boolean=false,scroll:Boolean=false,raw:String?=null,cl:String?=null)=
        N(p,id?.let{"$p:id/$it"},r,c,visible,password,editable,focused,selected,raw,cl,scroll)
    private fun rule(p:String,m:String,id:Long=19L,target:String="")=Rule(id=id,packageName=p,mode=m,target=target)
    private fun match(p:String,rs:List<Rule>,children:List<N?>,a:Rect=area):GranularClassifier.Match{
        N.reads=0
        val out=GranularClassifier.classify(n(p,r=a,c=children),a,p,rs)
        if(N.borrowed!=0)error("node handles leaked");return out
    }
    private fun ytOwner(s:String)=n(yt,"video_owner",c=listOf(n(yt,"channel_handle",raw=s)))
    private fun address(pkg:String,field:String,s:String)=n(pkg,"toolbar",c=listOf(n(pkg,field,raw=s)))
    @JvmStatic fun main(args:Array<String>){
        val seed=(args.getOrNull(0)?:"415029").toLong();val source=Random(seed);val oldContract=args.getOrNull(1)=="--baseline-contract"
        val pkgs=mapOf(yt to "reel_watch_player","com.instagram.android" to "clips_viewer_view_pager",
            "com.facebook.katana" to "reels_viewer_pager","com.snapchat.android" to "spotlight_view_pager")
        val nil=GranularClassifier.Match()
        group="player-bounds/parents"
        for((p,mark) in pkgs){
            val rs=listOf(rule(p,if(p==yt)"SHORTS" else "CLIPS"))
            for(w in listOf(2,800,819,820,821,999,1000))for(h in listOf(5,1299,1300,1301,2000)){
                val r=Rect((1000-w)/2,(2000-h)/2,(1000-w)/2+w,(2000-h)/2+h)
                val v=match(p,rs,listOf(n(p,mark,r)));t(v.clip==(w>=820&&h>=1300)&&N.reads==0,"$p/$w/$h")
            }
            val markNode=n(p,mark)
            val invalid=listOf(n(p,c=listOf(markNode),visible=false),n("invalid.partner",c=listOf(markNode)),
                n(p,c=listOf(markNode),cl="android.webkit.WebView"),n(p,mark,editable=true),n(p,mark,visible=false),
                n(p,mark+"__new_look"),n(p,mark,Rect(1200,2400,2250,4200)),n(p,raw=mark))
            for((i,child)in invalid.withIndex())t(match(p,rs,listOf(child))==nil&&N.reads==0,"$p/$i")
            t(match(p,rs.map{it.copy(enabled=false)},listOf(markNode))==nil&&N.reads==0,"$p disabled")
            for(i in 0..95){
                val nodes=MutableList<N?>(i){n(p)};nodes.add(source.nextInt(nodes.size+1),markNode)
                val m=match(p,rs,nodes);t(m.clip==(i<=94)&&N.reads==0,"$p budget $i")
            }
            for(depth in 0..13){
                var ch=markNode;repeat(depth){ch=n(p,c=listOf(ch))}
                val m=match(p,rs,listOf(ch));t(m.clip==(depth<=11)&&N.reads==0,"$p depth $depth")
            }
        }
        group="metamorphic-mixed-indicators"
        for((p,mark) in pkgs){
            val mode=if(p==yt)"SHORTS" else "CLIPS"
            val neutral=listOf(n(p,"neutral"),n(p,"neutral2",raw="reels homepage subscription"),n(p,"irrelevant",c=listOf(n(p))))
            val short=n(p,mark)
            val blockers=listOf(n(p,"search_results"),n(p,"comments_panel"),n(p,"conversation_thread"),
                n(p,editable=true,focused=true),n(p,password=true),n(p,"watch_frame"),null,
                n(p,focused=true,cl="android.webkit.WebView"))
            repeat(60){
                val rs=mutableListOf(rule(p,mode),rule("invalid.foreign","BLOCK"),rule(p,mode,40L).copy(enabled=false))
                if(p==yt)rs+=rule(p,"YT_HOME",41L)
                java.util.Collections.shuffle(rs,source)
                val children=(neutral+short).toMutableList();java.util.Collections.shuffle(children,source)
                t(match(p,rs,children).clip&&N.reads==0,"$p neutral-order $it")
                val strong=children.toMutableList<N?>();val conflict=blockers[it%blockers.size];strong.add(source.nextInt(strong.size+1),conflict)
                t(match(p,rs,strong)==nil&&N.reads==0,"$p conflict-order $it")
            }
        }
        group="cross-surface-transition"
        val clip=n(yt,"reel_watch_player");val feed=n(yt,"body_feed",scroll=true)
        val sht=rule(yt,"SHORTS");val home=rule(yt,"YT_HOME",20)
        for(r in listOf(listOf(sht),listOf(sht,home)))for(nodes in listOf(listOf(clip,feed),listOf(feed,clip))){
            t(match(yt,r,nodes)==nil,"simultaneous dominant regular scroll feed + player observed; should fail open; rules=${r.size}")
        }
        group="site-policy-and-privacy"
        for((p,id) in ContentRules.addressBars){
            val allow=rule(p,"WEB_ALLOW",1L,"study.test");val explicitDeny=rule(p,"WEB_DENY",2L,"bad.study.test")
            val childDeny=rule(p,"WEB_DENY",3L,"distract.test")
            val allowOther=rule(p,"WEB_ALLOW",4L,"other-study.test")
            val rules=listOf(allow,explicitDeny,childDeny,allowOther)
            val cases=listOf("study.test" to null,"https://School.Study.Test./focus" to null,"https://other-study.test" to null,
              "bad.study.test" to 2L,"foo.bad.study.test" to 2L,"distract.test" to 3L,
              "https://study.test:443/path?jump=https://distract.test" to null, "http://study.test/#distract.test" to null,
              "https://study.test@distract.test" to null, "about:blank" to null,"file:///data/new" to null, "just words" to null,
              "https://study.test:65536/" to null,"https://study.test:invalid/" to null,"http://127.0.0.1" to null,
              "https://[::1]" to null,"https://study.test\\@distract.test" to null)
            for((raw,expect)in cases){
                val node=address(p,id,raw);val mixed=rules.toMutableList();java.util.Collections.shuffle(mixed,source)
                val proved=if(p=="org.mozilla.firefox" && !oldContract)null else expect
                t(match(p,mixed,listOf(node)).rule==proved&&N.reads<=1,"$p $raw")
            }
            val host=address(p,id,"distract.test")
            val forbidden=listOf(n(p,"search_results"),n(p,editable=true,focused=true),n(p,password=true),null,n(p,cl="android.webkit.WebView",focused=true))
            for(x in forbidden){
                t(match(p,rules,listOf(host,x))==nil&&N.reads==0,"$p incompatible after field")
                t(match(p,rules,listOf(x,host))==nil&&N.reads==0,"$p incompatible before field")
            }
            t(match(p,emptyList(),listOf(host))==nil&&N.reads==0,"$p no rule")
            t(match(p,rules,listOf(n(p,c=listOf(host),cl="android.webkit.WebView")))==nil&&N.reads==0,"$p page-authored toolbar")
            t(match(p,rules,listOf(host,host))==nil&&N.reads==0,"$p ambiguous duplicate toolbar")
            t(match(p,rules,listOf(n(p,id,raw="distract.test")))==nil&&N.reads==0,"$p label outside native toolbar")
        }
        group="creator-union-order-and-scope"
        val rs=listOf(rule(yt,"YT_ALLOW",1L,"@learning"),rule(yt,"YT_ALLOW",2L,"@science"),rule(yt,"YT_DENY",3L,"@mixed"))
        for(raw in listOf("@Science","@learning","@mixed","@other","not a handle", "@", "@bad name")){
          repeat(20){val shuffled=rs.toMutableList();java.util.Collections.shuffle(shuffled,source)
            val m=match(yt,shuffled,listOf(ytOwner(raw)));val expected=when(raw){"@mixed"->m.rule==3L;"@other"->m.rule==1L||m.rule==2L;else->m.rule==null}
            t(expected&&N.reads<=1,"$raw order")
          }
        }
        group="named-duration-and-schedule-boundaries"
        val now=LocalDate.of(2026,12,28);val dates=listOf(now,now.plusDays(1),now.plusDays(6));val zone=ZoneId.of("Asia/Kolkata")
        for(date in dates)for(mask in listOf(1,2,3,32,64,65,127))for(pair in listOf(0 to 0,480 to 510,1380 to 60,0 to 1,1439 to 0)){
          val (from,to)=pair;val day=date.dayOfWeek.value-1;val prev=(day+6)%7
          for(minute in (listOf(0,1,59,60,61,479,480,481,509,510,511,1379,1380,1381,1439)).distinct()){
            val today=mask and (1 shl day)!=0;val yesterday=mask and (1 shl prev)!=0
            val expected=if(from==to)today else if(from<to)today&&minute>=from&&minute<to else (minute>=from&&today)||(minute<to&&yesterday)
            val tm=date.atTime(minute/60,minute%60).atZone(zone);val r=rule(yt,"SHORTS").copy(startMinute=from,endMinute=to,daysMask=mask)
            t(Rules.active(r,tm,false)==expected && !Rules.active(r.copy(duringFocus=true),tm,false) && !Rules.active(r.copy(enabled=false),tm,true),"$date/$mask/$pair/$minute")
          }
        }
        group="locale-invariance-and-malformed"
        val old=Locale.getDefault();try{for(loc in listOf(Locale("tr","TR"),Locale("hi","IN"),Locale("ar","EG"),Locale.US)){
            Locale.setDefault(loc)
            t(ContentRules.hostname("HTTPS://SCIENCE.STUDY.TEST/path")=="science.study.test","root-case $loc")
            t(ContentRules.creator("@SCIENCE")=="@science","handle-case $loc")
            t(ContentRules.hostname("https://bad.example\n/")==null,"newline $loc")
            t(if(oldContract) ContentRules.creator("@हिन्दी")==null else ContentRules.creator("@हिन्दी")=="@हिन्दी","explicit baseline/current Devanagari contract $loc")
        }}finally{Locale.setDefault(old)}
        val total=counts.values.sum()
        counts.forEach{(k,v)->println("GROUP $k assertions=$v failures=${failure.count{it.startsWith("$k:")}}")}
        failure.take(35).forEach{println("FAIL $it")}
        println("RESULT seed=$seed assertions=$total failed=${failure.size} fields=synthetic-native-no-retail")
        check(failure.isEmpty()){"${failure.size} mismatches"}
    }
}
