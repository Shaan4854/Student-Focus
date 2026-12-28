package com.shaanguard.studyfocus

private var count=0
private fun yes(flag:Boolean,description:String) {
    check(flag){description}
    count++
}
fun main(args:Array<String>) {
    val p=PublicReleasePolicy
    yes(p.compare("0.10.0","0.9.9")==1,"numeric comparison, not strings")
    yes(p.compare("1.0.0","1.0.0")==0,"same")
    yes(p.compare("1.0.0","2.0.0")==-1,"older")
    for (v in listOf("01.0.0","1.00.0","v1.2.3","-1.2.3","1.2.3-preview","1.2.3.4","1.2","1.2.03","1000000.0.0","99999999999.2.3","1.2.3\n")) {
        yes(p.compare(v,"0.3.0")==null,"reject malformed version")
    }
    yes(p.version("v0.3.0")=="0.3.0","extract official tag")
    yes(p.version("V0.3.0")==null,"reject wrong tag prefix")
    yes(p.assetName(p.ORIGINAL,"0.3.0")=="Student-Focus-v0.3.0.apk","original asset name")
    yes(p.assetName(p.PREVIEW,"0.3.0")=="Student-Focus-Themes-v0.3.0-preview.apk","preview asset")
    yes(p.endpoint("other")==null && p.assetName("other","0.3.0")==null,"unknown install identity")
    val release=UpdateRelease("0.3.0",p.releaseUrl("0.3.0"),p.assetUrl(p.PREVIEW,"0.3.0"))
    yes(p.allowed(p.PREVIEW,release),"matching public release/track URL")
    yes(!p.allowed(p.ORIGINAL,release),"never offer preview as original")
    val canonical=release.releaseUrl
    for(url in listOf(canonical.replace("https:","http:"),canonical+"?ref=unexpected",canonical+"#other",canonical.replace("github.com","github.com.evil.example"),canonical.replace("github.com","user@github.com"),canonical.replace("Shaan4854","other"),canonical.replace("v0.3.0","v0.4.0"),canonical.replace("releases","%72eleases"))) {
        yes(!p.allowed(p.PREVIEW,release.copy(releaseUrl=url)),"deny noncanonical release URL")
    }
    yes(!p.allowed(p.PREVIEW,release.copy(apkUrl=release.apkUrl+"?query")),"reject noncanonical asset URL")
    yes(!p.allowed(p.PREVIEW,release.copy(apkUrl=p.assetUrl(p.ORIGINAL,"0.3.0"))),"reject wrong-track asset")
    yes(!p.allowed(p.PREVIEW,release.copy(apkUrl=null)),"reject missing asset")
    yes(!p.allowAutomatic(false,300000000L,0L),"default off means no request")
    yes(p.allowAutomatic(true,300000000L,0L),"first opt-in")
    yes(!p.allowAutomatic(true,300000000L,300000000L),"throttle fresh attempt")
    yes(!p.allowAutomatic(true,300000000L,299999999L),"throttle 1 ms after attempt")
    yes(!p.allowAutomatic(true,300000000L,300000001L),"clock rollback does not trigger")
    yes(p.allowAutomatic(true,300000000L+p.DAY_MS,300000000L),"allow at exact day")
    if(args.contains("android-json")) {
        // Android-runtime-only fixtures: SDK android.jar contains stubs on ordinary JVM.
        fun row(ver:String,track:String,draft:Boolean=false,pre:Boolean=false,urlOverride:String?=null):String {
            val name=p.assetName(track,ver)!!
            val url=urlOverride?:p.assetUrl(track,ver)!!
            return """{"tag_name":"v$ver","draft":$draft,"prerelease":$pre,"html_url":"${p.releaseUrl(ver)}","assets":[{"name":"$name","browser_download_url":"$url","size":1000,"state":"uploaded"}]}"""
        }
        val newer=row("0.10.0",p.PREVIEW,false,true)
        yes(UpdateChecker.evaluate("[$newer]",p.PREVIEW,"0.9.9").code=="available","preview upgrade")
        yes(UpdateChecker.evaluate("[$newer]",p.PREVIEW,"0.10.0").code=="current","current preview")
        yes(UpdateChecker.evaluate("[$newer]",p.PREVIEW,"0.11.0").code=="current","no downgrade")
        yes(UpdateChecker.evaluate("[$newer,${row("0.9.9",p.PREVIEW)}]",p.PREVIEW,"0.9.8").release?.version=="0.10.0","highest semver selected")
        yes(UpdateChecker.evaluate("[${row("0.11.0",p.ORIGINAL)},$newer]",p.PREVIEW,"0.9.9").release?.version=="0.10.0","original ignored")
        yes(UpdateChecker.evaluate("[${row("0.11.0",p.PREVIEW,true)},$newer]",p.PREVIEW,"0.9.9").release?.version=="0.10.0","draft ignored")
        yes(UpdateChecker.evaluate("[${row("0.11.0",p.PREVIEW,urlOverride="https://evil.example/install.apk")},$newer]",p.PREVIEW,"0.9.9").release?.version=="0.10.0","arbitrary asset ignored")
        yes(UpdateChecker.evaluate("[]",p.PREVIEW,"0.3.0").code=="error","missing matching release explicitly reported")
        yes(UpdateChecker.evaluate(row("0.10.0",p.ORIGINAL),p.ORIGINAL,"0.9.9").code=="available","stable upgrade")
        yes(UpdateChecker.evaluate(row("0.10.0",p.ORIGINAL,pre=true),p.ORIGINAL,"0.9.9").code=="error","original refuses prerelease")
    }
    println("Passed $count update protocol checks (android JSON: ${args.contains("android-json")})")
}
