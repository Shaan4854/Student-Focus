package com.shaanguard.studyfocus
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.service.notification.ZenPolicy

/** Actual production NotificationFocus.kt including AndroidQuietPort, QuietControl and receiver,
 * with deterministic mocked services. Not Android framework or device QA. */
fun main(){
 val a="10000000-0000-4000-8000-000000000001"
 val b="10000000-0000-4000-8000-000000000002"
 val z="10000000-0000-4000-8000-000000000003"
 var n=0;var fail=0
 fun test(label:String,ok:Boolean){n++;if(!ok){fail++;println("FAIL $label")}}
 fun setup(api:Int=35):Context {Build.VERSION.SDK_INT=api;SystemClock.elapsed=10_000;PendingIntent.live.clear();return Context()}
 fun start(c:Context,token:String)=QuietControl(AndroidQuietPort(c)).start(token)
 fun incoming(c:Context,token:String):Intent=Intent(c,QuietExpiryReceiver::class.java).setAction(c.packageName+".QUIET_EXPIRE_V1").setData(Uri("condition://"+c.packageName+"/student-focus-quiet-v1/"+token))
 fun expire(c:Context,token:String){QuietExpiryReceiver().onReceive(c,incoming(c,token))}
 fun due(){SystemClock.elapsed+=QuietControl.DURATION}
 fun second(c:Context,token:String):String=AndroidQuietPort(c).create(token)!!
 for(api in listOf(26,28,29,30,31,34)){
  val c=setup(api);test("API $api no automatic rule",!start(c,a)&&c.nm.entries.isEmpty()&&c.alarm.alarms.isEmpty())
  expire(c,a);test("API $api no expiry side effects",c.nm.removals.isEmpty())
 }
 run{
  val c=setup();c.nm.isNotificationPolicyAccessGranted=false
  test("grant denied no activation",!start(c,a)&&c.nm.entries.isEmpty())
 }
 run{
  val c=setup();test("begin normal owned quiet",start(c,a));val p=AndroidQuietPort(c);val id=p.record()!!.id!!
  val policy=c.nm.entries[id]!!.zenPolicy!!.choices
  test("safe category policy sent",policy["calls"]==ZenPolicy.PEOPLE_TYPE_ANYONE&&policy["alarms"]==1&&policy["media"]==1&&policy["system"]==1&&policy["visible"]==1)
  test("priority filter requested",c.nm.entries[id]!!.interruptionFilter==NotificationManager.INTERRUPTION_FILTER_PRIORITY)
  test("Manual invocation disabled for temporary rule",!c.nm.entries[id]!!.manual)
  val actualAlarm=c.alarm.alarms.values.single()
  test("Actual scheduled immutable explicit alarm",actualAlarm.flags and PendingIntent.FLAG_IMMUTABLE!=0&&
      actualAlarm.intent.component==ComponentName(c,QuietExpiryReceiver::class.java)&&p.intentToken(actualAlarm.intent)==a)
  val unrelated=second(c,b)
  c.nm.entries["native"]=AutomaticZenRule(null,null,true,1,null)
  expire(c,a);test("matching alarm too early ignored with visible record",id in c.nm.entries&&c.nm.removals.isEmpty())
  due();expire(c,z);test("unknown token no effect",id in c.nm.entries)
  QuietExpiryReceiver().onReceive(c,actualAlarm.intent)
  test("valid delayed expiry removes only exact token",id !in c.nm.entries&&unrelated in c.nm.entries&&"native" in c.nm.entries&&c.nm.removals==listOf(id))
  test("only its alarm canceled and record cleared",c.alarm.alarms.isEmpty()&&p.record()==null)
 }
 run{
  val c=setup();test("start orphan scenario",start(c,a));val p=AndroidQuietPort(c);val id=p.record()!!.id!!
  val other=second(c,b);val alarm=c.alarm.alarms.values.single().intent;c.prefs.data.clear()
  due();QuietExpiryReceiver().onReceive(c,alarm)
  test("lost record but exact delivered token can clear just its rule",id !in c.nm.entries&&other in c.nm.entries&&c.nm.removals==listOf(id)&&c.alarm.alarms.isEmpty())
 }
 run{
  val c=setup();test("true duplicate marker setup",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!;val duplicate=second(c,a)
  c.prefs.data.clear();due();expire(c,a)
  test("ambiguous matching orphan remains untouched",id in c.nm.entries&&duplicate in c.nm.entries&&c.nm.removals.isEmpty())
 }
 run{
  val c=setup();test("changed owner scenario",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!
  c.nm.entries[id]!!.configurationActivity=ComponentName("other","No")
  due();expire(c,a)
  test("changed owner not removed and recovery record retained",id in c.nm.entries&&c.nm.removals.isEmpty()&&AndroidQuietPort(c).record()!=null)
 }
 run{
  val c=setup();test("record and duplicate marker setup",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!;val duplicate=second(c,a)
  due();expire(c,a)
  test("ambiguous markers even with current record do not delete other rules",id in c.nm.entries&&duplicate in c.nm.entries&&c.nm.removals.isEmpty())
 }
 run{
  val c=setup();test("start permission revoked scenario",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!
  c.nm.isNotificationPolicyAccessGranted=false;due();expire(c,a)
  test("revoked access leaves rule and recovery record",id in c.nm.entries&&c.nm.removals.isEmpty()&&AndroidQuietPort(c).record()!=null)
  c.nm.isNotificationPolicyAccessGranted=true;NotificationFocus.reconcile(c)
  test("regrant plus foreground clears exact expired rule",id !in c.nm.entries&&AndroidQuietPort(c).record()==null)
 }
 run{
  val c=setup();c.alarm.onSchedule={c.nm.entries.values.single().interruptionFilter=1}
  test("changed filter cannot activate",!start(c,a)&&c.nm.activations.isEmpty())
 }
 run{
  val c=setup();c.alarm.onSchedule={c.nm.entries.values.single().zenPolicy=ZenPolicy.Builder().allowAlarms(false).allowCalls(0).build()}
  test("edited calls/alarms policy cannot activate",!start(c,a)&&c.nm.activations.isEmpty())
 }
 run{
  val c=setup();test("start native activation scenario",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!
  c.nm.states[id]=0;NotificationFocus.reconcile(c)
  test("manual Android deactivation not reactivated",c.nm.states[id]==0&&c.nm.activations.size==1)
  c.nm.userManaged=false
  test("legacy Modes unknown rather than confidently active",QuietControl(AndroidQuietPort(c)).status().actual==null)
  val wrong=incoming(c,a).setAction("other")
  due();QuietExpiryReceiver().onReceive(c,wrong)
  test("incorrect action rejected",id in c.nm.entries)
  QuietExpiryReceiver().onReceive(c,incoming(c,a).setData(Uri("condition://wrong/student-focus-quiet-v1/"+a)))
  test("incorrect authority rejected",id in c.nm.entries)
 }
 run{
  val c=setup();test("initial short quiet",start(c,a))
  val priorAlarm=c.alarm.alarms.values.single().intent
  test("manual stop first exact rule",QuietControl(AndroidQuietPort(c)).stop())
  test("explicit next quiet",start(c,b));val newer=AndroidQuietPort(c).record()!!.id!!
  due();QuietExpiryReceiver().onReceive(c,priorAlarm)
  test("old delivered immutable alarm cannot remove newer rule",newer in c.nm.entries&&AndroidQuietPort(c).record()?.token==b)
 }
 run{
  val c=setup();test("start recordless/multiple setup",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!
  val other=second(c,b);c.prefs.data.clear()
  NotificationFocus.reconcile(c)
  test("foreground recovery of multiple orphans leaves ambiguous state untouched",id in c.nm.entries&&other in c.nm.entries&&c.nm.removals.isEmpty())
  test("ambiguous recordless status cannot start another rule",!QuietControl(AndroidQuietPort(c)).status().canStart)
 }
 run{
  val c=setup();c.alarm.onSchedule={c.nm.isNotificationPolicyAccessGranted=false}
  test("revocation after alarm scheduled prevents activation",!start(c,a)&&c.nm.activations.isEmpty()&&AndroidQuietPort(c).record()!=null)
 }
 run{
  val c=setup();c.alarm.onSchedule={c.nm.entries.values.single().zenPolicy=null}
  test("missing safe policy readback cannot activate",!start(c,a)&&c.nm.activations.isEmpty())
 }
 run{
  val c=setup();test("start user policy edit",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!
  c.nm.entries[id]!!.zenPolicy=ZenPolicy.Builder().allowCalls(0).build()
  val edited=c.nm.entries[id]!!.zenPolicy
  NotificationFocus.reconcile(c)
  test("existing user-managed mode edit is never overwritten or reactivated",c.nm.entries[id]!!.zenPolicy==edited&&c.nm.activations.size==1)
  c.contentResolver.boot=2;NotificationFocus.reconcile(c)
  test("boot change recovers only temporary token",id !in c.nm.entries&&c.nm.removals==listOf(id))
 }
 run{
  val c=setup();test("start orphan inaccessible scenario",start(c,a));val id=AndroidQuietPort(c).record()!!.id!!
  val alarm=c.alarm.alarms.values.single().intent
  c.prefs.data.clear();c.nm.isNotificationPolicyAccessGranted=false;due()
  QuietExpiryReceiver().onReceive(c,alarm)
  test("no access no orphan mutation",id in c.nm.entries&&c.nm.removals.isEmpty())
  c.nm.isNotificationPolicyAccessGranted=true;c.nm.queryFails=true
  QuietExpiryReceiver().onReceive(c,alarm)
  test("unreadable map no orphan mutation",id in c.nm.entries&&c.nm.removals.isEmpty())
 }
 println("Quiet production port + system-service stubs: ${n-fail}/$n checks; failures=$fail")
 check(fail==0)
}
