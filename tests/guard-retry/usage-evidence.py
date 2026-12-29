#!/usr/bin/env python3
"""Runs the exact production UsageReader and UsageAccumulator against synthetic Android
UsageEvents, permission and user-unlock stubs. Not Android/retail-device evidence."""
import argparse
from pathlib import Path
import subprocess
import tempfile

p=argparse.ArgumentParser()
p.add_argument('--kotlin',type=Path,required=True)
p.add_argument('--root',type=Path,default=Path(__file__).resolve().parents[2])
args=p.parse_args()
src=args.root/'app/src/main/java/com/shaanguard/studyfocus'
source=(src/'FocusStore.kt').read_text()
reader=source[source.index('object UsageReader {'):]
stub='''package com.shaanguard.studyfocus
import java.time.ZonedDateTime
object Process {fun myUid()=10001}
object Build {object VERSION {var SDK_INT=35}}
class UserManager(var isUserUnlocked:Boolean=true)
class AppOpsManager(var allow:Boolean=true){
 companion object {const val MODE_ALLOWED=0;const val OPSTR_GET_USAGE_STATS="usage"}
 fun unsafeCheckOpNoThrow(op:String,uid:Int,pkg:String)=if(allow) 0 else 1
 fun checkOpNoThrow(op:String,uid:Int,pkg:String)=if(allow) 0 else 1
}
class Context {
 val packageName="com.example.focus"
 val ops=AppOpsManager()
 val manager=UsageStatsManager()
 val user=UserManager()
 fun<T>getSystemService(type:Class<T>):T?=when(type){
  AppOpsManager::class.java->ops as T
  UsageStatsManager::class.java->manager as T
  UserManager::class.java->user as T
  else->null
 }
}
class UsageEvents(val sequence:List<Event>){
 data class Event(var eventType:Int=0,var timeStamp:Long=0,var packageName:String?=null,var className:String?=null)
 var cursor=0
 fun hasNextEvent()=cursor<sequence.size
 fun getNextEvent(e:Event):Boolean{
  val a=sequence[cursor++];e.eventType=a.eventType;e.timeStamp=a.timeStamp;e.packageName=a.packageName;e.className=a.className;return true
 }
}
class UsageStatsManager {
 var sequence:List<UsageEvents.Event>?=emptyList()
 var error=false
 var reads=0
 fun queryEvents(start:Long,end:Long): UsageEvents? {
  reads++
  if(error)throw SecurityException("fixture denial")
  return sequence?.let{ UsageEvents(it.filter{e->e.timeStamp>=start && e.timeStamp<end}) }
 }
 fun queryEvents(q:android.app.usage.UsageEventsQuery)=queryEvents(q.start,q.end)
}
'''
# Use wall timestamps generated from a fixed, explicit UTC instant, with java.time in the
# extracted reader redirected only at its system clock call (no branch logic changed).
assert 'val now = ZonedDateTime.now()' in reader
reader=reader.replace('val now = ZonedDateTime.now()','val now = TestWall.now')
query='''package android.app.usage
class UsageEventsQuery(val start:Long,val end:Long){
 class Builder(val start:Long,val end:Long){
  fun setEventTypes(vararg args:Int)=this
  fun build()=UsageEventsQuery(start,end)
 }
}
'''
tests='''object TestWall {val now=ZonedDateTime.parse("2026-12-29T12:00:00Z")}
fun main(){
 var n=0;var fail=0
 val pkg="com.example.target";val peer="com.example.other"
 val start=TestWall.now.toLocalDate().atStartOfDay(TestWall.now.zone).toInstant().toEpochMilli()
 val end=TestWall.now.toInstant().toEpochMilli()
 fun event(t:Long,kind:Int,p:String?=null,c:String?="A")=UsageEvents.Event(kind,t,p,c)
 fun test(label:String,got:Any?,expected:Any?){n++;if(got!=expected){fail++;println("FAIL $label expected=$expected got=$got")}}
 fun sample(events:List<UsageEvents.Event>?,access:Boolean=true,unlocked:Boolean=true,throwing:Boolean=false):Long?{
  val c=Context();c.manager.sequence=events;c.manager.error=throwing;c.ops.allow=access;c.user.isUserUnlocked=unlocked
  return UsageReader.usedTodayMs(c,pkg)
 }
 for(api in listOf(28,35)){
  Build.VERSION.SDK_INT=api
  val peers=listOf(event(start+100,1,peer),event(start+200,2,peer))
  val first=listOf(event(end-1,1,pkg))
  val genuineZero=listOf(event(start+100,1,pkg),event(start+100,2,pkg))
  val mixed=listOf(event(start+100,1,peer),event(start+200,1,pkg),event(start+850,2,pkg),event(start+900,2,peer))
  val pre=listOf(event(start-1000,1,pkg),event(start+500,2,pkg))
  test("$api unrelated activity cannot manufacture target zero",sample(peers),null)
  test("$api lone target pause cannot manufacture a zero history",sample(listOf(event(start+100,2,pkg))),null)
  test("$api lone target stop cannot manufacture a zero history",sample(listOf(event(start+100,23,pkg))),null)
  test("$api foreign resume and target stop still not proof of zero",sample(listOf(event(start+100,1,peer),event(start+200,23,pkg))),null)
  test("$api whole stream no events",sample(emptyList()),null)
  test("$api locked user",sample(mixed,unlocked=false),null)
  test("$api permission unavailable",sample(mixed,access=false),null)
  test("$api query denied",sample(mixed,throwing=true),null)
  test("$api null query",sample(null),null)
  test("$api genuinely queried target zero",sample(genuineZero),0L)
  test("$api first-use resume immediately before current sample",sample(first),1L)
  test("$api mixed package durations kept separate",sample(mixed),650L)
  test("$api midnight pre-day open activity",sample(pre),500L)
  val across=listOf(event(start-1000,1,pkg),event(start-500,16),event(start+100,15),event(start+200,2,pkg))
  test("$api seeded screen-off and later resume",sample(across),100L)
  val c=Context()
  c.manager.sequence=peers
  test("$api all-app UI historical aggregate still works",UsageReader.today(c),mapOf(peer to 100L))
 }
 println("Usage evidence: ${n-fail}/$n, failures=$fail (host; production reader clock stub only)")
 check(fail==0)
}
'''
with tempfile.TemporaryDirectory() as d:
    d=Path(d); f=d/'Fixture.kt'; f.write_text(stub+reader+tests)
    q=d/'Query.kt'; q.write_text(query);lib=next(args.kotlin.glob('kotlin-stdlib-[0-9]*.jar'));out=d/'fixture.jar'
    subprocess.run(['java','-XX:ActiveProcessorCount=2','-Xmx400m','-cp',str(args.kotlin/'*'),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-reflect','-no-stdlib','-jvm-target','1.8','-classpath',str(lib),'-d',str(out),str(src/'Core.kt'),str(f),str(q)],check=True)
    raise SystemExit(subprocess.call(['java','-cp',f'{out}:{lib}','com.shaanguard.studyfocus.FixtureKt']))
