import pathlib,re,sys
source=pathlib.Path(sys.argv[1]);out=pathlib.Path(sys.argv[2])
src=source/'app/src/main/java/com/shaanguard/studyfocus'
platform=(src/'Platform.kt').read_text()
main=(src/'MainActivity.kt').read_text()
def block(s,start):
    a=s.index(start);b=s.index('{',a);depth=0
    for i in range(b,len(s)):
        if s[i]=='{':depth+=1
        elif s[i]=='}':
            depth-=1
            if depth==0:return s[a:i+1]
    raise ValueError(start)
disclosure=block(main,'private fun disclosure()')
if 'private fun showAdminControls()' in main:
    admin=block(main,'private fun showAdminControls()')
else:
    row=block(main,'val adminRow=trustRow(c,"Device Admin"')
    admin='private fun showAdminControls()'+row[row.index('{'):]
tail=main[main.index('fun updateTrust(s:ProtectionSnapshot)'):]
pause_expr=re.search(r'pauseView\?\.visibility=([^\n]+)',tail)
if pause_expr:
    visibility='internal fun pauseShown(s:ProtectionSnapshot):Boolean {val pauseView=View();pauseView?.visibility='+pause_expr.group(1)+';return pauseView.visibility==View.VISIBLE}'
else:
    visibility='internal fun pauseShown(s:ProtectionSnapshot)=true'
resources={}
for typ,name in re.findall(r'R\.(\w+)\.(\w+)',platform):
    resources.setdefault(typ,set()).add(name)
(out/'Resources.kt').write_text('package com.shaanguard.studyfocus\nobject R{\n'+'\n'.join('object '+t+'{'+ ';'.join('const val '+n+'='+str(i) for i,n in enumerate(sorted(names),1))+'}' for t,names in sorted(resources.items()))+'\n}\n')
methods='''package com.shaanguard.studyfocus
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.Prefs
import android.provider.Settings
class View {var visibility=VISIBLE; companion object{const val VISIBLE=0;const val GONE=8}}
class MainActivity:Activity(){
 val hints=mutableListOf<String>();var refreshes=0
 val main=Handler();val repaint=Runnable{}
 class Handler{fun postDelayed(r:Runnable,t:Long){}}
 fun setPrefs(f:Prefs.Editor.()->Unit){Prefs.Editor(preferences).apply(f)}
 fun accessSettingsHelp(){hints.add("Accessibility help")}
 fun notice(t:String,s:String){hints.add(t+": "+s)}
 fun toast(s:String){hints.add(s)}
 fun refresh(){refreshes++}
 fun showDisclosure()=disclosure()
 fun showAdmin()=showAdminControls()
'''
# Future method references can use existing native fallback without replacing real callback behavior.
if 'private fun adminSettings()' in main:
    methods+=block(main,'private fun adminSettings()')+'\n'
methods+=disclosure+'\n'+admin+'\n'+visibility+'\n}\n'
(out/'MainActivity.kt').write_text(methods)
has_state='fun adminState(' in platform
calls='''package com.shaanguard.studyfocus
import android.app.Activity
import android.content.Context
'''
if has_state:
    calls+='fun adminRead(c:Context)=Platform.adminState(c).name\n'
    calls+='fun setup(c:Activity)=Platform.setupAdmin(c).name\nfun remove(c:Context)=Platform.removeAdmin(c).name\n'
else:
    calls+='fun adminRead(c:Context)=if(Platform.isAdmin(c))"ACTIVE" else "INACTIVE"\n'
    calls+='fun setup(c:Activity)=if(Platform.setupAdmin(c))"AMBIGUOUS_SUCCESS" else "UNAVAILABLE"\nfun remove(c:Context)=if(Platform.removeAdmin(c))"AMBIGUOUS_SUCCESS" else "UNAVAILABLE"\n'
(out/'Calls.kt').write_text(calls)
