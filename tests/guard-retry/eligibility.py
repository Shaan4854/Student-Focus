#!/usr/bin/env python3
"""Run the exact package eligibility gate and actual Rules.isEssential with synthetic Android metadata.
No package/permission is installed and OEM preinstallation is not inferred. Kotlin 2.1.20 CLI needed."""
import argparse, pathlib, tempfile, subprocess
p=argparse.ArgumentParser();p.add_argument('--kotlin',required=True,type=pathlib.Path);p.add_argument('--root',type=pathlib.Path,default=pathlib.Path(__file__).resolve().parents[2]);a=p.parse_args()
src=a.root/'app/src/main/java/com/shaanguard/studyfocus'
g=(src/'GuardService.kt').read_text(); guard=g[g.index('object GuardEligibility {'):]
spec=guard[guard.index('    private val consumerSystem'):guard.index('    fun protectedRoles')]
gate=guard[guard.index('    fun allowed(ai:'):]
h="""package com.shaanguard.studyfocus
class ApplicationInfo(val packageName:String?, val flags:Int,val enabled:Boolean,val uid:Int){
 companion object {const val FLAG_SYSTEM=1;const val FLAG_UPDATED_SYSTEM_APP=128}
}
object GuardEligibility {
"""+spec+gate+'''
fun main(){
 val own="com.shaanguard.studyfocus.hardened.lab"
 var n=0;var failures=0
 fun test(label:String,want:Boolean,pkg:String?,flags:Int=0,id:Int=10001,on:Boolean=true,roles:Set<String>?=emptySet()){
  val got=GuardEligibility.allowed(ApplicationInfo(pkg,flags,on,id),own,roles);n++
  if(got!=want){failures++;println("FAIL $label package=$pkg flags=$flags expected=$want actual=$got")}
 }
 val declared=listOf("com.google.android.youtube","com.android.chrome","com.google.android.apps.youtube.music","com.instagram.android","com.facebook.katana","com.snapchat.android","com.microsoft.emmx","org.mozilla.firefox")
 for(p in declared) for(f in listOf(0,1,128,129)){
  test("ordinary consumer",true,p,f)
  test("secondary-user ordinary UID",true,p,f,1010001)
  test("explicit protected role",false,p,f,roles=setOf(p))
  test("role evidence missing",false,p,f,roles=null)
  test("disabled",false,p,f,on=false)
  test("system UID",false,p,f,1000)
  test("secondary-user low UID",false,p,f,1001000)
 }
 for(p in listOf("com.unknown.launcher","com.instagram.android.extra","org.mozilla.firefox.fake","com.android.shell")) for(f in listOf(1,128,129))test("unlisted preload",false,p,f)
 for(p in listOf("com.android.settings","com.android.systemui","com.android.settings.intelligence",own))for(f in listOf(0,1,128,129))test("never essential/self",false,p,f)
 for(p in listOf<String?>("",null))test("missing package",false,p,0)
 println("Package eligibility: ${n-failures}/$n passed; $failures failures (host synthetic flags)")
 check(failures==0)
}
'''
with tempfile.TemporaryDirectory() as dir:
 d=pathlib.Path(dir);k=d/'Eligibility.kt';k.write_text(h);j=d/'gate.jar';lib=next(a.kotlin.glob('kotlin-stdlib-[0-9]*.jar'))
 subprocess.run(['java','-XX:ActiveProcessorCount=2','-Xmx450m','-cp',str(a.kotlin/'*'),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-reflect','-no-stdlib','-jvm-target','1.8','-classpath',str(lib),'-d',str(j),str(src/'Core.kt'),str(k)],check=True)
 raise SystemExit(subprocess.call(['java','-cp',f'{j}:{lib}','com.shaanguard.studyfocus.EligibilityKt']))
