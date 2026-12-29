#!/usr/bin/env python3
"""Couple the actual reader, reducer, service queue/cache and evaluation deadline.
Only Android services/window proof, OS event stream and the wall/elapsed clock
are supplied by deterministic host fixtures. No device or platform claim."""
import argparse, ast, importlib.util, pathlib, re, subprocess, tempfile
from pathlib import Path
here=Path(__file__).resolve().parent
p=argparse.ArgumentParser();p.add_argument('source',type=Path);p.add_argument('--kotlin',required=True,type=Path);a=p.parse_args()
src=a.source.resolve()/'app/src/main/java/com/shaanguard/studyfocus'
s1=importlib.util.spec_from_file_location('wake',here.parent/'guard-wake/repro.py')
m=importlib.util.module_from_spec(s1);s1.loader.exec_module(m)
s=m.code(src,here.parent/'repro-selective-recovery.py').split('\nfun main(){',1)[0]
g=(src/'GuardService.kt').read_text()
# Same transparent Android event/AppOps fakes as the older usage evidence matrix.
tree=ast.parse((here.parent/'guard-retry/usage-evidence.py').read_text())
constants={n.targets[0].id:n.value.value for n in tree.body if isinstance(n,ast.Assign) and isinstance(n.targets[0],ast.Name) and isinstance(n.value,ast.Constant) and isinstance(n.value.value,str)}
stub=constants['stub'];q=constants['query']
def once(s,old,new):
 assert s.count(old)==1,old
 return s.replace(old,new)
s=once(s,'const val SDK_INT=35','var SDK_INT=35')
s=once(s,'class AppOpsManager{fun stopWatchingMode(o:Any){}}',stub[stub.index('class AppOpsManager'):stub.index('class Context')].replace('companion object','fun stopWatchingMode(o:Any){}\n companion object'))
s=once(s,'class Context\n','class Context\n'+stub[stub.index('object Process'):stub.index('object Build')]+stub[stub.index('class UserManager'):stub.index('class AppOpsManager')]+stub[stub.index('class UsageEvents('):])
s=once(s,'AppOpsManager::class.java->AppOpsManager() as T','AppOpsManager::class.java->ops as T\n  UsageStatsManager::class.java->manager as T\n  UserManager::class.java->user as T')
s=once(s,'val main=Queue()','''val main=Queue(); val ops=AppOpsManager();val manager=UsageStatsManager();val user=UserManager()
    val worker=object{fun execute(f:()->Unit){main.post(f)}}'''.replace('val worker=','private val worker='))
s=once(s,'fun advance(ms:Long) {','fun post(f:()->Unit)=postDelayed(Runnable{f()},0L)\n    fun advance(ms:Long) {')
s=once(s,'fun invalidateUsage(){usageInvalidations++}',m.extract(g,'    private fun invalidateUsage(')+'\n    private val usageState=GuardUsageState()')
s=once(s,'    private fun usage(pkg:String,date:LocalDate,now:Long,midnight:Long,retryUnknown:Boolean)=usageValue',m.extract(g,'    private fun usage('))
reader=(src/'FocusStore.kt').read_text().split('object UsageReader {',1)[1]
reader=once(reader,'val now = ZonedDateTime.now()','val now = TestClock.now()')
# The Android Context type is represented by Harness, nothing else in the reader changes.
s+='\nobject UsageReader {'+reader.replace('context: Context','context: Harness')+'\n'+(here/'MidnightCases.kt').read_text()
with tempfile.TemporaryDirectory() as d:
 d=Path(d);kt=d/'Round12.kt';kt.write_text(s);query=d/'Query.kt';query.write_text(q)
 lib=next(a.kotlin.glob('kotlin-stdlib-[0-9]*.jar'));jar=d/'r12.jar'
 subprocess.run(['java','-XX:ActiveProcessorCount=2','-Xmx500m','-cp',str(a.kotlin/'*'),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-nowarn','-no-reflect','-no-stdlib','-jvm-target','1.8','-classpath',str(lib),'-d',str(jar),str(kt),str(query),*[str(src/n) for n in ['Core.kt','StrictFocus.kt','GuardDiagnosticProbe.kt','GuardUsageState.kt']]],check=True)
 raise SystemExit(subprocess.call(['java','-cp',f'{jar}:{lib}','com.shaanguard.studyfocus.Round12Kt']))
