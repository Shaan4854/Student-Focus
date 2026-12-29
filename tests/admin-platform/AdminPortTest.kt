package com.shaanguard.studyfocus
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.ActivityNotFoundException
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.provider.Settings
import java.time.ZonedDateTime

/** Full production Platform, ProtectionStatus, ProtectionState and Core with mocked Android
 * services; real disclosure/admin dialog bodies extracted, not real view or device execution. */
fun main(){
 var n=0;var failed=0
 fun test(label:String,body:()->Boolean){n++;val r=runCatching{body()};if(r.getOrDefault(false)!=true){failed++;println("FAIL "+label+(r.exceptionOrNull()?.let{" ("+it.javaClass.simpleName+")"}?:""))}}
 fun fresh()=MainActivity()
 fun own(a:MainActivity)=ComponentName(a,FocusAdminReceiver::class.java)
 fun guard(a:MainActivity)=ComponentName(a,GuardService::class.java)
 fun list(c:ComponentName)=listOf(AccessibilityServiceInfo(ResolveInfo(ServiceInfo(c.packageName,c.className))))
 fun selected(a:MainActivity,selected:Boolean=true,listed:Boolean=selected){
   val g=guard(a);a.contentResolver.selected=if(selected)g.packageName+"/"+g.className else ""
   a.accessibility.listed=if(listed)list(g) else emptyList()
 }
 run{
  val a=fresh()
  test("inactive admin proven", {adminRead(a)=="INACTIVE"})
  a.policy.active.add(ComponentName("com.other.app",own(a).className))
  test("other package admin does not grant own", {adminRead(a)=="INACTIVE"})
  a.policy.active.add(own(a))
  test("exact variant component active", {adminRead(a)=="ACTIVE"})
 }
 run{
  val a=fresh();a.unavailableDpm=true
  test("missing service unverified not inactive", {adminRead(a)=="UNAVAILABLE"})
  test("missing service cannot open setup", {setup(a)=="UNAVAILABLE"&&a.launches.isEmpty()})
  test("missing service cannot remove", {remove(a)=="UNAVAILABLE"&&a.policy.removeCalls.isEmpty()})
 }
 run{
  val a=fresh();a.failDpmLookup=true
  test("lookup runtime failure doesn't crash or imply inactive", {adminRead(a)=="UNAVAILABLE"})
  test("lookup runtime failure setup fails safely", {setup(a)=="UNAVAILABLE"&&a.launches.isEmpty()})
  test("lookup runtime failure removal fails safely", {remove(a)=="UNAVAILABLE"&&a.policy.removeCalls.isEmpty()})
 }
 run{
  val a=fresh();a.policy.readFails=true
  test("admin read runtime failure unverified", {adminRead(a)=="UNAVAILABLE"})
  test("unknown active state cannot request activation", {setup(a)=="UNAVAILABLE"&&a.launches.isEmpty()})
  test("unknown active state cannot request deactivation", {remove(a)=="UNAVAILABLE"&&a.policy.removeCalls.isEmpty()})
 }
 run{
  val a=fresh();a.packageManager.feature=false
  test("unsupported device admin unverified/unavailable", {adminRead(a)=="UNAVAILABLE"})
  test("unsupported device admin no setup", {setup(a)=="UNAVAILABLE"&&a.launches.isEmpty()})
  a.packageManager.fail=true
  test("feature query failure doesn't crash", {adminRead(a)=="UNAVAILABLE"&&setup(a)=="UNAVAILABLE"})
  a.policy.active.add(own(a))
  test("confirmed active admin remains recoverable despite feature query failure", {adminRead(a)=="ACTIVE"&&remove(a)=="REMOVAL_REQUESTED"})
 }
 run{
  val a=fresh();test("setup only opens stock prompt (not a grant)",{setup(a)=="PROMPT_OPENED"&&adminRead(a)=="INACTIVE"})
  val intent=a.launches.singleOrNull()
  test("stock prompt targets own exact active variant",{intent?.action==DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN&&intent.extras[DevicePolicyManager.EXTRA_DEVICE_ADMIN]==own(a)})
  a.policy.active.add(own(a))
  test("stale activate dialog when grant already active has distinct result/no prompt",{setup(a)=="ALREADY_ACTIVE"&&a.launches.size==1})
  a.policy.active.add(ComponentName("com.other.admin",own(a).className))
  test("remove request cannot assert completion before system changes",{remove(a)=="REMOVAL_REQUESTED"&&adminRead(a)=="ACTIVE"&&a.policy.removeCalls==listOf(own(a))})
  a.policy.active.clear()
  test("stale deactivation after revoked has no-op result",{remove(a)=="ALREADY_INACTIVE"&&a.policy.removeCalls.size==1&&adminRead(a)=="INACTIVE"})
 }
 run{
  val a=fresh();a.policy.active.add(own(a));a.policy.removeFails=true
  test("runtime removal failure doesn't claim success",{remove(a)=="UNAVAILABLE"&&adminRead(a)=="ACTIVE"})
  a.launchFailure=IllegalStateException("launch")
  test("stock accessibility recovery launch failure safe",{!Platform.openAccessibilitySettings(a)})
  test("stock usage recovery launch failure safe",{!Platform.openUsageSettings(a)})
  a.policy.active.clear()
  test("stock admin launch runtime failure safe",{setup(a)=="UNAVAILABLE"})
  a.launchFailure=ActivityNotFoundException()
  test("missing stock accessibility activity safe",{!Platform.openAccessibilitySettings(a)})
  a.launchFailure=SecurityException()
  test("denied stock activity safe",{!Platform.openUsageSettings(a)})
 }
 run{
  val a=fresh();selected(a)
  test("exact stock selection + matching list grant",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.GRANTED})
  val g=guard(a)
  a.contentResolver.selected=g.packageName+"/.GuardService"
  // In applicationId suffix variants the class is NOT the suffix package. A short class
  // expands to the suffix and therefore does not match our actual source package.
  test("wrong suffix class via shorthand is not our actual grant",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.UNKNOWN})
  val other=ComponentName("com.shaanguard.studyfocus",g.className);a.contentResolver.selected=other.packageName+"/"+other.className;a.accessibility.listed=list(other)
  test("older installed variant doesn't grant current preview",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.DENIED})
  selected(a,true,false);test("selected but manager not listed is a selected grant, not binding",{Platform.protectionAccessibilityEvidence(a).permission==ProtectionPermission.GRANTED&&Platform.protectionAccessibilityEvidence(a).boundListed==false})
  selected(a,false,true);test("contradictory stale listing is unknown",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.UNKNOWN})
  selected(a);a.accessibility.listed=null;test("missing listing unknown",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.UNKNOWN})
  a.accessibility.listed=listOf(AccessibilityServiceInfo(null));test("malformed provider unknown",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.UNKNOWN})
  selected(a);a.contentResolver.fail=true;test("secure setting exception unknown",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.UNKNOWN})
  a.contentResolver.fail=false;a.failAccessibilityLookup=true
  test("accessibility manager lookup exception unknown",{Platform.protectionAccessibilityPermission(a)==ProtectionPermission.UNKNOWN})
 }
 run{
  val a=fresh();selected(a)
  a.showDisclosure()
  test("disclosure offers stock settings without local consent",{a.lastDialog!!.buttons.containsKey("Android settings")})
  a.lastDialog!!.click("Android settings")
  test("neutral recovery opens only stock settings and leaves consent untouched",{
      a.launches.singleOrNull()?.action==Settings.ACTION_ACCESSIBILITY_SETTINGS&&a.preferences.data.isEmpty()&&
          Platform.protectionAccessibilityPermission(a)==ProtectionPermission.GRANTED
  })
  a.showDisclosure();a.lastDialog!!.click("Not now")
  test("decline has no consent write",{a.preferences.data.isEmpty()})
  selected(a,false,false)
  a.showDisclosure();a.lastDialog!!.click("Agree & continue")
  test("explicit consent only, no Android grant claim",{a.preferences.getBoolean("consented",false)&&
      a.preferences.getBoolean("protection_enabled",false)&&Platform.protectionAccessibilityPermission(a)==ProtectionPermission.DENIED})
 }
 run{
  val a=fresh();a.unavailableDpm=true
  test("unknown admin opens recovery-only dialog",{a.showAdmin();a.lastDialog!!.buttons.containsKey("Open Android settings")&&!a.lastDialog!!.buttons.containsKey("Continue to Android")&&!a.lastDialog!!.buttons.containsKey("Deactivate")})
  a.lastDialog?.click("Open Android settings")
  test("unknown admin recovery is stock and no mutation",{a.launches.singleOrNull()?.action==Settings.ACTION_SECURITY_SETTINGS&&a.policy.removeCalls.isEmpty()&&a.preferences.data.isEmpty()})
 }
 run{
  val a=fresh();a.policy.active.add(own(a));a.showAdmin()
  a.policy.active.clear();a.lastDialog!!.click("Deactivate")
  test("stale deactivate doesn't falsely claim request was made",{a.policy.removeCalls.isEmpty()&&a.hints.none{it=="Deactivation requested"}&&adminRead(a)=="INACTIVE"})
 }
 run{
  val a=fresh();a.showAdmin()
  a.policy.active.add(own(a));a.lastDialog!!.click("Continue to Android")
  test("stale activation does not launch or regrant",{a.launches.isEmpty()&&adminRead(a)=="ACTIVE"})
 }
 run{
  val a=fresh();a.showAdmin();a.failDpmLookup=true
  test("stale activation callback when Android lookup fails is safe",{
      a.lastDialog!!.click("Continue to Android")
      a.launches.isEmpty()&&a.policy.removeCalls.isEmpty()&&a.hints.any{it.contains("Could not confirm")}
  })
 }
 run{
  val a=fresh();a.policy.active.add(own(a));a.showAdmin();a.policy.readFails=true
  test("stale deactivation callback when state becomes unreadable is safe",{
      a.lastDialog!!.click("Deactivate")
      a.policy.removeCalls.isEmpty()&&a.hints.any{it.contains("Could not confirm")}
  })
 }
 val rule=Rule(id=7,packageName="com.example.fixture")
 val fixed=ZonedDateTime.parse("2026-12-29T11:00:00Z")
 fun ready():MainActivity{
  val a=fresh();selected(a);a.preferences.data["consented"]=true;a.preferences.data["protection_enabled"]=true
  a.preferences.data["rules_revision"]=9L
  GuardService.connected=true;GuardService.visible=7L
  val t=ProtectionRuntime.connect();ProtectionRuntime.loading(t,9L);ProtectionRuntime.loaded(t,9L,true);ProtectionRuntime.attached(t,7L,fixed.toInstant().toEpochMilli()-1)
  UsageReader.access=true;UsageReader.fail=false
  return a
 }
 fun snapshot(a:MainActivity,r:Rule=rule,rev:Long=9L,focus:FocusSnapshot?=FocusSnapshot(),known:Boolean=true)=
  ProtectionStatus.read(a,listOf(r),focus,fixed,known,rev)
 run{
  val a=ready();test("actual adapter confirms only attached matching rule",{snapshot(a).kind==ProtectionKind.INTERVENTION_SHOWN})
  GuardService.visible=null;test("cached intervention not live without attachment",{snapshot(a).kind==ProtectionKind.READY})
  GuardService.visible=7L;selected(a,false,true)
  val bad=snapshot(a)
  test("revoke contradiction never reports live intervention",{bad.kind==ProtectionKind.PERMISSION_UNKNOWN&&bad.interventionCount==0})
  test("pause remains accessible during unknown permission",{a.pauseShown(bad)})
  selected(a,false,false);val off=snapshot(a)
  test("revoked permission never reports live",{off.kind==ProtectionKind.PERMISSION_OFF&&off.interventionCount==0})
  test("pause remains accessible after revocation",{a.pauseShown(off)})
  selected(a);GuardService.connected=false
  test("disconnected process rejects stale loaded tracker",{snapshot(a).kind==ProtectionKind.DISCONNECTED})
 }
 run{
  val a=ready();a.preferences.data["consented"]=false
  test("Android grant without app consent has no live protection",{snapshot(a).kind==ProtectionKind.NOT_SET_UP})
  a.preferences.data["consented"]=true;a.preferences.data["protection_enabled"]=false
  test("local opt-out despite granted Android switch off",{snapshot(a).kind==ProtectionKind.OFF})
  a.preferences.data["protection_enabled"]=true
  test("mismatched rule fetch revision prevents ready",{snapshot(a,rev=8L).kind==ProtectionKind.RULES_UNAVAILABLE})
  a.preferences.fail=true
  test("settings read failure prevents ready",{snapshot(a).kind==ProtectionKind.RULES_UNAVAILABLE})
 }
 run{
  val a=ready();UsageReader.fail=true
  test("usage unavailable cannot claim limit intervention",{snapshot(a,rule.copy(mode="LIMIT")).kind==ProtectionKind.USAGE_ACCESS_REQUIRED})
  UsageReader.fail=false
  test("unknown focus-only criteria unavailable",{snapshot(a,rule.copy(duringFocus=true),known=false).kind==ProtectionKind.FOCUS_UNKNOWN})
  test("break excludes work-only rule",{snapshot(a,rule.copy(duringFocus=true),focus=FocusSnapshot(phase=FocusSnapshot.Phase(rest=true))).kind==ProtectionKind.WAITING_FOR_STUDY})
  val old=ProtectionRuntime.connect();ProtectionRuntime.loading(old,9L)
  val fresh=ProtectionRuntime.connect();ProtectionRuntime.loading(fresh,9L);ProtectionRuntime.loaded(fresh,9L,true)
  ProtectionRuntime.loaded(old,9L,true);ProtectionRuntime.attached(old,7L,fixed.toInstant().toEpochMilli())
  test("old tracker callback cannot claim live for newer service",{snapshot(a).kind==ProtectionKind.READY})
 }
 println("Production Platform + ProtectionStatus + extracted dialog paths: ${n-failed}/$n host checks; failures=$failed")
 check(failed==0)
}
