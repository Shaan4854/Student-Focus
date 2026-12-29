package com.shaanguard.studyfocus

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

/** Standalone test entry point; run with Core.kt and the Kotlin JVM stdlib. */
fun main() {
    var assertions = 0
    fun eq(got: Any?, want: Any?, tag: String) { check(got == want) { "$tag: expected $want, got $got" }; assertions++ }
    fun throws(tag: String, fn: ()->Unit) { eq(runCatching(fn).exceptionOrNull() is IllegalArgumentException, true, tag) }
    val any = Rule(packageName="example.practice")
    val mon = any.copy(daysMask=1, startMinute=22*60, endMinute=2*60)
    fun t(s:String, zone:String="UTC") = LocalDateTime.parse(s).atZone(ZoneId.of(zone))
    eq(Rules.active(mon,t("2026-12-28T21:59"),true),false,"Mon before")
    eq(Rules.active(mon,t("2026-12-28T22:00"),true),true,"Mon exact start")
    eq(Rules.active(mon,t("2026-12-29T00:15"),true),true,"Tue inherits Monday")
    eq(Rules.active(mon,t("2026-12-29T02:00"),true),false,"Exclusive end")
    eq(Rules.active(mon,t("2026-12-29T22:00"),true),false,"Not Tue evening")
    eq(Rules.active(any.copy(enabled=false),t("2026-12-29T02:00"),true),false,"Disabled rule")
    eq(Rules.active(any.copy(duringFocus=true),t("2026-12-29T02:00"),false),false,"Focus off")
    eq(Rules.active(any.copy(duringFocus=true),t("2026-12-29T02:00"),true),true,"Focus on")
    val wknd = any.copy(startMinute=600,endMinute=600,daysMask=96)
    eq(Rules.active(wknd,t("2027-01-02T00:00"),false),true,"Saturday whole day")
    eq(Rules.nextBoundary(wknd,t("2027-01-02T01:00")),t("2027-01-04T00:00"),"Skip contiguous midnight")
    eq(Rules.nextBoundary(any,t("2026-12-29T02:00")),null,"Always rule")
    eq(Rules.nextBoundary(mon,t("2026-12-28T22:00")),t("2026-12-29T02:00"),"Strictly future boundary")
    eq(Rules.nextBoundary(mon,t("2026-12-29T02:00")),t("2027-01-04T22:00"),"Find next week")
    val berlin="Europe/Berlin"
    val spring=any.copy(daysMask=64,startMinute=135,endMinute=200)
    eq(Rules.nextBoundary(spring,t("2026-03-29T01:59",berlin)),t("2026-03-29T03:00",berlin),"Skipped start moves to first real instant")
    val skipped=any.copy(daysMask=64,startMinute=130,endMinute=160)
    eq(Rules.nextBoundary(skipped,t("2026-03-29T01:59",berlin)),t("2026-04-05T02:10",berlin),"Entire phantom window omitted")
    val fall=any.copy(daysMask=64,startMinute=120,endMinute=140)
    val first=t("2026-10-25T02:30",berlin).withEarlierOffsetAtOverlap()
    val repeated=t("2026-10-25T02:00",berlin).withLaterOffsetAtOverlap()
    eq(Rules.nextBoundary(fall,first),repeated,"Fall clock resets schedule")
    eq(Rules.nextBoundary(fall,repeated),t("2026-10-25T02:20",berlin).withLaterOffsetAtOverlap(),"End second occurrence")
    eq(Rules.isEssential("com.android.settings"),true,"Android Settings")
    eq(Rules.isEssential("com.android.settings.intelligence"),true,"Settings child")
    eq(Rules.isEssential("com.some.other.launcher","com.some.other.launcher"),true,"Own process override")
    eq(Rules.isEssential("com.android.settingslike"),false,"No prefix collision")
    listOf(any.copy(mode="bogus"),any.copy(daysMask=0),any.copy(daysMask=128),any.copy(endMinute=1440),
        any.copy(startMinute = -1),any.copy(minutes=0),any.copy(delaySeconds=0),any.copy(id = -1),
        any.copy(packageName="com.android.settings"),any.copy(packageName="abc/../xyz"),any.copy(packageName=""),
        any.copy(mode="DOMAIN",target="   "),any.copy(mode="CHANNEL",target="")).forEach { bad ->
        throws("Reject invalid rule $bad") { Rules.validate(bad) }
    }
    for(mode in Rules.modes-ContentRules.types){ Rules.validate(any.copy(mode=mode,target="example.org")); assertions++ }
    val web=Rule(1,"com.android.chrome",mode="WEB_ALLOW",target="SCHOOL.org, books.edu")
    val deny=web.copy(id=2,mode="WEB_DENY",target="chat.school.org")
    val creator=Rule(3,ContentRules.YT,mode="YT_DENY",target="@sample")
    for(rule in listOf(web,deny,creator,creator.copy(mode="YT_ALLOW"),creator.copy(mode="YT_HOME",target=""),
            Rule(4,"com.instagram.android",mode="CLIPS"))){Rules.validate(rule);assertions++}
    throws("no arbitrary package"){Rules.validate(web.copy(packageName="com.example.unrelated"))}
    throws("invalid creator"){Rules.validate(creator.copy(target="@my name"))}
    for(value in listOf("","a","*.school.org","school.org/login","example.org,","user@example.org","a..com",
            (1..21).joinToString(","){"a.com"}))throws("bad target"){Rules.validate(web.copy(target=value))}
    val content=ContentRules
    val checks=listOf(web,deny)
    eq(content.hostname("https://WWW.School.org:443/math?q=test"),"www.school.org","only host")
    eq(content.hostname("school.org/abc"),"school.org","scheme omitted")
    eq(content.hostname("school.org/search?q=https://help.example/"),"school.org","nested URL in schemeless address query")
    eq(content.hostname("school.org/page#https://help.example/"),"school.org","nested URL in schemeless address fragment")
    eq(content.hostname("school.org:8443/go/https://help.example/"),"school.org","schemeless host and port with nested URL path")
    eq(content.hostname("HTTPS://SCHOOL.ORG/go?q=https://help.example/"),"school.org","full address and nested URL")
    eq(content.hostname("custom.scheme://school.org/go?q=https://help.example/"),null,"unsupported leading scheme stays unknown")
    eq(content.hostname("student@school.org/search?q=https://help.example/"),null,"userinfo still unknown with scheme elided")
    eq(content.hostname("school.org:99999/search?q=https://help.example/"),null,"bad port still unknown with scheme elided")
    eq(content.matchingId(checks,content.hostname("books.edu/go?q=https://chat.school.org/")),null,"allow listed site not its displayed query")
    eq(content.matchingId(checks,content.hostname("chat.school.org/go?q=https://books.edu/")),2L,"deny listed site not its displayed query")
    for(value in listOf("file:///etc/test","https://student@school.org","about:blank","search text","http://","data:text/plain","a..org","https://foo.org:99999","https://127.0.0.1","https://a.org\\evil"))eq(content.hostname(value),null,"unknowns pass")
    eq(content.matchingId(checks,null),null,"missing bar")
    eq(content.matchingId(checks,"books.edu"),null,"second entry")
    eq(content.matchingId(checks,"www.school.org"),null,"subdomain")
    eq(content.matchingId(checks,"ourschool.org"),1L,"dot boundary")
    eq(content.matchingId(checks,"school.org.example.com"),1L,"prefix")
    eq(content.matchingId(checks,"chat.school.org"),2L,"deny wins")
    eq(content.matchingId(checks+web.copy(id=7,target="test.net"),"test.net"),null,"study lists combine")
    eq(content.matchingId(listOf(creator),content.creator("@SAMPLE")),3L,"exact handle")
    eq(content.matchingId(listOf(creator),content.creator("@sample.other")),null,"no partial handle")
    eq(content.creator("some text @sample"),null,"no free text")
    val multi=UsageAccumulator(100,500)
    multi.step(50,1,"pkg","A"); multi.step(150,1,"pkg","B"); multi.step(200,2,"pkg","A")
    multi.step(220,16,null,null); multi.step(221,17,null,null); multi.step(230,15,null,null)
    multi.step(310,18,null,null); multi.step(410,2,"pkg","B")
    eq(multi.finish(),mapOf("pkg" to 220L),"Foreground union, midnight, screen-off & keyguard")
    val simultaneous=UsageAccumulator(0,300)
    simultaneous.step(5,1,"a","A"); simultaneous.step(50,1,"b","B"); simultaneous.step(100,23,"a","A")
    simultaneous.step(250,2,"b","B"); simultaneous.step(260,2,"a","A")
    eq(simultaneous.finish(),mapOf("a" to 95L,"b" to 200L),"Independent packages; stale pause ignored")
    val reboot=UsageAccumulator(0,1_000_000)
    reboot.step(100,1,"a","A"); reboot.step(150,26,null,null); reboot.step(850000,27,null,null)
    reboot.step(900000,1,"a","A"); reboot.step(900040,2,"a","A")
    eq(reboot.finish(),mapOf("a" to 90L),"Known shutdown closes intervals")
    val abrupt=UsageAccumulator(0,1_000_000); abrupt.step(100,1,"a","A"); abrupt.step(900000,27,null,null)
    eq(abrupt.finish(),emptyMap<String,Long>(),"Abrupt reboot must not count time with unknown shutdown")
    val odd=UsageAccumulator(100,300); odd.step(110,1,"a","A"); odd.step(105,2,"a","A"); odd.step(310,2,"a","A")
    eq(odd.finish(),mapOf("a" to 190L),"Out of order and out of range ignored")
    val epoch=InterventionEpoch(); val token=epoch.current
    eq(epoch.accepts(token,true,true),true,"Current consented record")
    eq(epoch.accepts(token,false,true),false,"No consent means no record")
    eq(epoch.accepts(token,true,false),false,"Disabled protection means no record")
    epoch.invalidate()
    eq(epoch.accepts(token,true,true),false,"Queued pre-erase count still refused after re-consent")
    eq(epoch.accepts(epoch.current,true,true),true,"New consented count accepted")
    epoch.invalidate()
    eq(epoch.accepts(token,true,true),false,"Repeated erase does not revive first generation")
    // Independent next-transition oracle: walk real minutes (not local wall-minute arithmetic).
    val random=Random(113)
    val anchors = listOf(t("2026-03-27T04:31",berlin),t("2026-10-24T17:11",berlin),
        t("2026-12-28T19:37","Asia/Kolkata"),t("2026-04-04T17:43","Australia/Lord_Howe"))
    repeat(160) { i ->
        val a=random.nextInt(1440)
        val r=any.copy(daysMask=random.nextInt(1,128),startMinute=a,endMinute=if(i%6==0)a else random.nextInt(1440))
        val start=anchors[i%anchors.size].plusMinutes(random.nextInt(48*60).toLong())
        var cursor=start; val active=Rules.active(r,cursor,true)
        var found: ZonedDateTime?=null
        for(k in 1..(8*24*60+120)) {
            cursor=cursor.plusMinutes(1)
            if(Rules.active(r,cursor,true)!=active) { found=cursor; break }
        }
        eq(Rules.nextBoundary(r,start)?.toInstant(),found?.toInstant(),"Independent elapsed-minute oracle $i")
    }
    println("PASS $assertions checks (160 deterministic schedule-oracle cases; policy, DST, usage, privacy-safe edge fixtures).")
}
