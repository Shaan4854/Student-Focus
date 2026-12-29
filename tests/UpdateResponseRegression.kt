package com.shaanguard.studyfocus

import org.json.JSONArray
import org.json.JSONObject

/** Pure production parser with controlled public-release metadata fixtures. No networking or Android privileges. */
fun main() {
    val p=PublicReleasePolicy
    var checks=0
    fun eq(actual:Any?,expected:Any?,description:String) {
        check(actual==expected){"$description: expected $expected got $actual"}
        checks++
    }
    val original=p.ORIGINAL
    val preview=p.PREVIEW
    fun item(version:String,track:String,draft:Boolean=false,pre:Boolean=false,overrideUrl:String?=null,
        assetName:String?=null,assetUrl:String?=null,state:String="uploaded",size:Long=1L)=JSONObject()
        .put("tag_name","v$version")
        .put("html_url",overrideUrl?:p.releaseUrl(version))
        .put("draft",draft).put("prerelease",pre)
        .put("assets",JSONArray().put(JSONObject()
            .put("state",state).put("size",size)
            .put("name",assetName?:p.assetName(track,version))
            .put("browser_download_url",assetUrl?:p.assetUrl(track,version))))
    fun feed(vararg items:JSONObject)=JSONArray(items.toList()).toString()
    fun available(body:String,pkg:String,want:String?,tag:String,installed:String="0.3.0") {
        val r=UpdateChecker.evaluate(body,pkg,installed)
        if(want==null) {
            eq(r.code,"error",tag)
            eq(r.release,null,"$tag no release")
        } else {
            eq(r.code,"available",tag)
            eq(r.release?.version,want,"$tag exact chosen version")
            eq(p.allowed(pkg,r.release!!),true,"$tag valid track and URL")
        }
    }
    eq(p.compare("1.10.0","1.9.99"),1,"numeric version compare")
    eq(p.compare("9.0.0","10.0.0"),-1,"major compare")
    eq(p.compare("1.0.0","1.0.0"),0,"equal compare")
    for(v in listOf("","01.0.0","0.3","0.3.0-beta","v0.3.1","-1.0.0","1000000.0.0","1.0.0 ","1.0.0/../../../foo","1.0.0\n")){
        eq(p.compare(v,"1.0.0"),null,"invalid version")
        eq(p.version("v$v"),null,"invalid tag")
    }
    available(item("0.3.1",original).toString(),original,"0.3.1","stable release")
    available(feed(item("0.3.1",preview,pre=true),item("0.4.0",preview,draft=true),
        item("0.5.0",original),item("0.3.7",preview),item("0.3.3",preview)),preview,"0.3.7","greatest published matching preview version")
    available(item("0.9.3",original,pre=true).toString(),original,null,"stable track rejects prerelease")
    available(item("0.9.2",original,draft=true).toString(),original,null,"stable track rejects draft")
    available(feed(item("0.9.2",original)),preview,null,"preview rejects original APK")
    available(item("0.9.2",preview).toString(),original,null,"original rejects preview APK")
    available(feed(item("0.9.2",preview,overrideUrl="https://malicious.invalid/release")),preview,null,"untrusted release URL")
    available(feed(item("0.9.2",preview,assetUrl="https://malicious.invalid/app.apk")),preview,null,"untrusted asset URL")
    available(feed(item("0.9.2",preview,assetUrl=p.assetUrl(preview,"0.9.2")+"?redirect=yes")),preview,null,"asset URL suffix rejected")
    available(feed(item("0.9.2",preview,assetName=p.assetName(preview,"0.9.2")!!.uppercase())),preview,null,"exact asset name case")
    available(feed(item("0.9.2",preview,state="new")),preview,null,"incomplete asset upload")
    available(feed(item("0.9.2",preview,size=0)),preview,null,"empty asset")
    available(feed(item("0.9.2",preview,size=-1)),preview,null,"negative size asset")
    // Release metadata must be typed, not coerced from strings or fractions.
    available(item("0.9.2",original).put("draft","false").toString(),original,null,"draft string rejected")
    available(item("0.9.2",original).put("prerelease","false").toString(),original,null,"prerelease string rejected")
    available(feed(item("0.9.2",preview).apply{remove("prerelease")}),preview,null,"preview requires prerelease boolean")
    fun malformedSize(value:Any)=item("0.9.2",preview).apply{getJSONArray("assets").getJSONObject(0).put("size",value)}
    available(feed(malformedSize("1")),preview,null,"size string rejected")
    available(feed(malformedSize(1.5)),preview,null,"fractional size rejected")
    available(feed(malformedSize(true)),preview,null,"boolean size rejected")
    available(feed(item("0.3.1",preview,size=2147483648L)),preview,"0.3.1","positive long accepted")
    available(feed(item("0.4.0",preview).put("draft","false"),item("0.3.9",preview)),preview,"0.3.9","invalid higher release not selected")
    available("[]",preview,null,"empty repo releases")
    available(feed(JSONObject().put("tag_name","v999.0.0")),preview,null,"missing metadata defaults closed")
    for(bad in listOf("", "{", "<html>gateway error</html>", "{}")) {
        eq(runCatching { UpdateChecker.evaluate(bad,preview,"0.3.0") }.isFailure,true,"malformed preview feed fails parser")
    }
    eq(runCatching { UpdateChecker.evaluate("[]",original,"0.3.0") }.isFailure,true,"wrong stable feed shape fails parser")
    available(item("0.3.1",original).toString(),"other.app",null,"unknown package")
    available(item("0.3.1",original).toString(),original,null,"unrecognized installed version","0-beta")
    eq(UpdateChecker.evaluate(item("0.3.0",original).toString(),original,"0.3.0").code,"current","equal release not update")
    eq(UpdateChecker.evaluate(feed(item("0.2.9",preview)),preview,"0.3.0").code,"current","older preview not update")
    val t=8*p.DAY_MS
    eq(p.allowAutomatic(false,t,0),false,"default opt out")
    eq(p.allowAutomatic(true,t,0),true,"new consent first automatic")
    eq(p.allowAutomatic(true,t,t-p.DAY_MS+1),false,"24h cooldown")
    eq(p.allowAutomatic(true,t,t-p.DAY_MS),true,"exclusive cooldown expires")
    eq(p.allowAutomatic(true,t,t+1),false,"wall-clock rollback never spams")
    eq(p.endpoint("other.app"),null,"unknown authority declines endpoint")
    eq(p.allowed(preview,UpdateRelease("0.3.1",p.releaseUrl("0.3.1"),p.assetUrl(original,"0.3.1"))),false,"external handoff cannot cross tracks")
    println("PASS $checks release-parser and opt-in checks using mocked JSON metadata. No network, download, installation or Android permission changes.")
}
