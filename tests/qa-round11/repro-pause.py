#!/usr/bin/env python3
"""Actual service evaluate + pause, settings mutation and status reader expressions.
Synthetic activity/window proof, OS/prefs/clock ports. No Android/phone claims."""
from pathlib import Path
import argparse, importlib.util, tempfile, subprocess,re
here=Path(__file__).resolve().parent
p=argparse.ArgumentParser();p.add_argument("source",type=Path);p.add_argument("--kotlin",type=Path,required=True);a=p.parse_args()
src=a.source.resolve()/"app/src/main/java/com/shaanguard/studyfocus"
spec=importlib.util.spec_from_file_location("wake",here.parent/"guard-wake/repro.py")
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
s=m.code(src,here.parent/"repro-selective-recovery.py").split("\nfun main(){",1)[0]
g=(src/"GuardService.kt").read_text();ui=(src/"MainActivity.kt").read_text();status=(src/"ProtectionStatus.kt").read_text()
assert "Emergency pause now · 5 min" in g and '"Pause for 15 minutes"' in ui
w="TestClock.now().toInstant().toEpochMilli()"
pause=m.extract(g,"    private fun pause()")
tap=ui.split("pauseActionUsed=true\n",1)[1].split("\n            }",1)[0].replace("Platform.updateSurfaces(this)","Unit")
readUI=re.search(r"private fun pauseUntil\([^\n]+",ui).group(0)
readStatus=re.search(r'prefs.getLong\(FocusStore.RULES_REVISION,0L\),([^\n]+)\)\n',status).group(1)
adapter='''
    fun setPrefs(block:Prefs.Edit.()->Unit){store.prefs.edit().apply(block).apply()}
    fun refresh(){}
    fun overlayPause(){pause()}
    fun settingsTap(expected:Boolean){val now=System.currentTimeMillis()
'''+tap+'''
    }
    fun uiDeadline()=pauseUntil()
    fun statusDeadline():Long{val prefs=store.prefs;val context=this;val now=TestClock.now();return '''+readStatus+'''}
'''+readUI+"\n"+pause+"\n"
s=s.replace('    fun tick()=evaluate()',adapter+'    fun tick()=evaluate()')
# No platform calls actually run here. The baseline has no use for a boot identity.
if "object LocalRetention" not in s:s+='\nobject LocalRetention {var key="boot:41"}\n'
s=s.replace("System.currentTimeMillis()",w)
s+="\n"+(here/"PauseCases.kt").read_text()
with tempfile.TemporaryDirectory() as d:
 d=Path(d);kt=d/"Round11.kt";kt.write_text(s);lib=next(a.kotlin.glob("kotlin-stdlib-[0-9]*.jar"));jar=d/"r11.jar"
 subprocess.run(["java","-XX:ActiveProcessorCount=2","-Xmx500m","-cp",str(a.kotlin/"*"),"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-nowarn","-no-reflect","-no-stdlib","-jvm-target","1.8","-classpath",str(lib),"-d",str(jar),str(kt),str(src/"Core.kt"),str(src/"StrictFocus.kt"),str(src/"GuardDiagnosticProbe.kt")],check=True)
 r=subprocess.run(["java","-cp",f"{jar}:{lib}","com.shaanguard.studyfocus.Round11Kt"])
 raise SystemExit(r.returncode)
