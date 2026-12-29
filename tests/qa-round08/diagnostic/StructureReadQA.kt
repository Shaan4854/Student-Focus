package com.shaanguard.studyfocus
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as N

/** Run on the precise classifier with instrumented synthetic nodes, no Android or retail data. */
private val full=Rect(0,0,500,900)
private val p=GranularClassifier.YOUTUBE
private val rules=listOf(Rule(id=1L,packageName=p,mode="SHORTS"))
private fun n(id:String?=null,children:List<N?> = emptyList(),w:Int=41)=
    N(p,id?.let{"$p:id/$it"},full,children,windowId=w,raw="should-not-be-read")
fun main(){
 var cases=0
 fun checkTree(label:String, tree:N, incomplete:Boolean, positive:Boolean, childBudget:Int?=null) {
   N.reads=0
   val before=tree.childRequests
   val scan=GranularClassifier.inspect(tree,full,p,rules)
   check((scan==null)==incomplete && (scan?.clip==true)==positive && N.borrowed==0 && N.reads==0){label}
   if(childBudget!=null)check(tree.childRequests-before==childBudget){label}
   val match=GranularClassifier.classify(tree,full,p,rules)
   check(match.clip==positive&&!match.home&&match.rule==null&&N.borrowed==0&&N.reads==0){label}
   println("PASS $label: incomplete=$incomplete block=$positive unexpectedLabelReads=0 outstandingReferences=0");cases++
 }
 checkTree("inaccessible declared child; preceding player must not win",n(children=listOf(n("reel_watch_player"),null)),true,false,2)
 checkTree("missing first child stops before later marker",n(children=listOf(null,n("reel_watch_player"))),true,false,1)
 checkTree("wide tree stops before fetching children",n(children=List(96){n()}),true,false,0)
 var chain=n("reel_watch_player");repeat(13){chain=n(children=listOf(chain))};checkTree("deep sample exceeds existing bound",chain,true,false)
 checkTree("current dedicated player with mixed origin elsewhere",n(children=listOf(n("reel_watch_player"),n(w=56))),true,false)
 checkTree("ordinary long video",n(children=listOf(n("watch_player"))),false,false)
 checkTree("unknown blank surface remains no positive match",n(),false,false)
 checkTree("consistent dedicated player",n(children=listOf(n("reel_watch_player"))),false,true)
 println("TOTAL $cases synthetic classifier privacy/cleanup cases")
}
