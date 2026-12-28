package com.shaanguard.studyfocus

/** Deterministic host contracts, not a substitute for testing Android window events. */
fun main() {
    var n = 0
    fun test(label: String, ok: Boolean) { check(ok) { label }; n++ }
    val e = GuardEdges
    test("single app",e.candidate(1,true,false))
    test("no app",!e.candidate(0,true,false))
    test("split screen",!e.candidate(2,true,false))
    test("PiP",!e.candidate(1,true,true))
    test("background",!e.candidate(1,false,false))
    test("positive identity",e.sameWindow("com.sample","com.sample"))
    test("missing package",!e.sameWindow(null,"com.sample"))
    test("other foreground",!e.sameWindow("com.android.settings","com.sample"))
    test("empty target",!e.sameWindow("",""))
    test("no pause",e.pauseLeft(0,900L)==0L)
    test("emergency five minute release",e.pauseLeft(300_900,900)==300_000L)
    test("pause exact expiry",e.pauseLeft(300_900,300_900)==0L)
    test("clock before epoch fails open",e.pauseLeft(1,-5)==0L)
    test("no access = unbounded",e.limitLeft(1,null)==null)
    test("malformed limit",e.limitLeft(0,999_999)==null)
    test("invalid usage",e.limitLeft(1,-1)==null)
    test("last permitted millisecond",e.limitLeft(1,59_999L)==1L)
    test("limit exact expiry",e.limitLeft(1,60_000L)==0L)
    test("already over",e.limitLeft(1,60_100L)==-100L)
    test("new entry delay",e.delayLeft(10,100,100)==10_000L)
    test("delay same interval",e.delayLeft(10,100,7_300)==2_800L)
    test("delay exact expiry",e.delayLeft(10,100,10_100)==0L)
    test("elapsed reentry",e.delayLeft(10,20_000,21_000)==9_000L)
    test("monotonic reset",e.delayLeft(10,10_000,100)==0L)
    test("invalid delay",e.delayLeft(0,100,100)==0L)
    test("resource ID cannot be Shorts tab alone","com.google.android.youtube:id/shorts_tab" !in GranularClassifier.shortPlayerIds)
    test("player marker allowed",GranularClassifier.YOUTUBE+":id/reel_watch_player" in GranularClassifier.shortPlayerIds)
    test("tiny thumbnail not a player",!e.largePlayer(100,100,1000,2000))
    test("reasonable full player",e.largePlayer(1000,1500,1000,2000))
    test("exact threshold",e.largePlayer(550,900,1000,2000))
    test("invalid window",!e.largePlayer(1000,2000,0,0))
    test("correct player app",GranularClassifier.player("com.instagram.android","com.instagram.android:id/clips_viewer_view_pager"))
    test("foreign control",!GranularClassifier.player("com.snapchat.android","com.instagram.android:id/clips_viewer_view_pager"))
    test("unrelated player",!GranularClassifier.player("com.facebook.katana",null))
    println("PASS $n guard decision contracts")
}
