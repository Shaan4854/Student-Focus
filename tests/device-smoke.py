#!/usr/bin/env python3
"""Disposable synthetic-emulator smoke QA; never a migration test.

The setup phase erases the candidate app's test data, and collect uninstalls it.
Only use a sterile AOSP debug emulator with no personal data or alternate active guard.
"""
import argparse,json,subprocess,time,shlex,re,sys,hashlib,os,io,csv,unicodedata,shutil
from pathlib import Path
from smoke_preflight import (validate_intent, verify_apk, verify_disposable_device,
                              verify_installed, prepare_output, require)
p=argparse.ArgumentParser()
p.add_argument('--serial',required=True)
p.add_argument('--fresh-disposable',action='store_true',required=True,
    help="Confirm a sterile synthetic AOSP emulator; never a user's device.")
p.add_argument('--erase-test-data',action='store_true',
    help="Explicitly allow setup to clear the synthetic app data or collect to uninstall it.")
p.add_argument('--phase',choices=['setup','base','offline','timer','rules','settings','insights','showcase','admin','guard','collect','system-settings','themes','ensure-rule'],required=True)
p.add_argument('--out',required=True)
p.add_argument('--apk',default=os.environ.get('FOCUS_QA_APK'),help="Explicit candidate APK path (or FOCUS_QA_APK).")
p.add_argument('--apk-sha256',default=os.environ.get('FOCUS_QA_APK_SHA256'),help="Independently expected SHA-256 (or FOCUS_QA_APK_SHA256).")
p.add_argument('--version-name',default=os.environ.get('FOCUS_QA_VERSION_NAME'),help="Expected version name (or FOCUS_QA_VERSION_NAME).")
p.add_argument('--version-code',type=int,default=os.environ.get('FOCUS_QA_VERSION_CODE'),help="Expected version code (or FOCUS_QA_VERSION_CODE).")
p.add_argument('--aapt2',default=os.environ.get('FOCUS_QA_AAPT2'),help="SDK aapt2 path (or FOCUS_QA_AAPT2).")
args=p.parse_args()
require(__debug__,"Run Python without -O; existing smoke scenario assertions must stay enabled.")
P=Path(__file__).resolve().parent.parent
O=Path(args.out)
source_ns='com.shaanguard.studyfocus'
pk=os.environ.get('FOCUS_QA_PACKAGE',source_ns+'.hardened.lab')
act=pk+'/'+source_ns+'.MainActivity';fx='org.focusqa.fixture'
validate_intent(args.serial,args.fresh_disposable,args.erase_test_data,args.phase,pk)
require(bool(args.apk),"Pass --apk or FOCUS_QA_APK; no previous-version fallback.")
app=Path(args.apk).resolve()
sdk=os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
if sdk is None and os.environ.get("FOCUS_TOOLCHAIN"):
    sdk=str(Path(os.environ["FOCUS_TOOLCHAIN"])/"sdk")
aapt=args.aapt2 or shutil.which("aapt2") or (str(Path(sdk)/"build-tools/35.0.0/aapt2") if sdk else None)
require(bool(aapt),"Provide --aapt2, FOCUS_QA_AAPT2, or the bootstrapped Android SDK.")
def badging(path):
    return subprocess.check_output([aapt,'dump','badging',str(path)],text=True,stderr=subprocess.STDOUT,timeout=30)
candidate=verify_apk(app,args.apk_sha256,pk,args.version_name,args.version_code,badging)
def adb(*a,limit=120,binary=False):
 x=subprocess.run(['adb','-s',args.serial,*map(str,a)],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=limit)
 if x.returncode: raise RuntimeError(x.stdout.decode(errors='replace'))
 return x.stdout if binary else x.stdout.decode(errors='replace').strip()
def shell(*a,limit=120):return adb('shell',shlex.join(list(map(str,a))),limit=limit)
def installed_path(package):
 # On stock Android, pm path for a missing package can return code 1 *with empty output*.
 # Treat only that specific normal absence as absent; transport, permission and other
 # command errors are still failures.
 x=subprocess.run(['adb','-s',args.serial,'shell',shlex.join(['pm','path',package])],
    stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=120)
 q=x.stdout.decode(errors='replace').strip()
 if x.returncode==1 and not q:return ''
 if x.returncode:raise RuntimeError(q or f'pm path exit {x.returncode}')
 return q
def installed_digest(package):
    paths=installed_path(package).splitlines()
    if not paths:return None
    require(len(paths)==1 and paths[0].startswith('package:') and len(paths[0])>8,
            "Expected exactly one standalone installed APK, not a split or ambiguous package.")
    return hashlib.sha256(adb('exec-out','cat',paths[0][8:],binary=True)).hexdigest()
# Device proof is read only; no screenshot, Settings mutation, install, data clear,
# permission change or uninstall can happen before local and emulator gates pass.
verify_disposable_device(lambda key:shell('getprop',key))
if args.phase!='setup':verify_installed(candidate,installed_digest(pk))
context=prepare_output(O,candidate,args.serial,args.phase)
def probe(op,key='',scroll=False):
 s=shell('am','instrument','-w','-e','op',op,'-e','key',key,'-e','scroll','yes' if scroll else 'no','org.focusqa.probe/.UiProbe'); return s
def pixels(key):
 # UIAutomator can briefly lack the active dialog window on software AOSP. Locate live text on actual pixels; never tap guessed coordinates.
 if not __import__('shutil').which('tesseract'):return None
 png=adb('exec-out','screencap','-p',binary=True)
 q=subprocess.run(['tesseract','stdin','stdout','--psm','11','tsv'],input=png,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL)
 norm=lambda v:re.sub(r'[^a-z0-9]+','',unicodedata.normalize('NFKD',v.lower()))
 lines={}
 for w in csv.DictReader(io.StringIO(q.stdout.decode()),delimiter='\t'):
  if w.get('level')=='5':
   lines.setdefault(tuple(w[v] for v in ['page_num','block_num','par_num','line_num']),[]).append(w)
 for words in lines.values():
  for i in range(len(words)):
   for j in range(i+1,len(words)+1):
    part=words[i:j]
    if norm(' '.join(w['text'] for w in part))==norm(key):
     x=min(int(w['left']) for w in part);r=max(int(w['left'])+int(w['width']) for w in part);y=min(int(w['top']) for w in part);b=max(int(w['top'])+int(w['height']) for w in part)
     return ((x+r)//2,(y+b)//2)
 return None
def tap(key,scroll=False):
 s=probe('tap',key,scroll)
 if f'tap({key})=true' in s:return
 pt=pixels(key)
 if pt: shell('input','tap',*pt);print('real pixel tap:',key,pt,flush=True);return
 raise AssertionError('No tappable "'+key+'": '+s)
def has(key,scroll=False):
 s=probe('has',key,scroll)
 if f'has({key})=true' not in s and pixels(key) is None:raise AssertionError('No visible "'+key+'": '+s)
def launch(tab=None):
 s=shell('am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-n',act,*(['--es','tab',tab] if tab else []));assert 'Error' not in s, s
def shot(n):
 png=adb('exec-out','screencap','-p',binary=True);(O/(n+'.png')).write_bytes(png)
 d=probe('dump')
 if __import__('shutil').which('tesseract'):
  ocr=subprocess.run(['tesseract','stdin','stdout','--psm','11'],input=png,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL);d+='\nOCR of saved screenshot:\n'+ocr.stdout.decode(errors='replace')
 (O/(n+'.txt')).write_text(d);return d
def settled_shot(name,phrases):
 # Service metadata may predate the visible composed frame. Re-capture until its pixels show expected text.
 for i in range(4):
  d=shot(name);ocr=d.rsplit('OCR of saved screenshot:',1)[-1]
  norm=lambda v:re.sub('[^a-z0-9]','',v.lower())
  if any(norm(k) in norm(ocr) for k in phrases):return d
  time.sleep(.4)
 raise AssertionError('Pixels did not settle for '+name)
def step(n,f):
 print('BEGIN',n,flush=True); t=time.monotonic()
 try:
  if args.phase!='setup':verify_installed(candidate,installed_digest(pk))
  f()
  if args.phase!='collect':verify_installed(candidate,installed_digest(pk))
  r=dict(context,scenario=n,outcome='PASS',elapsed_host_s=round(time.monotonic()-t,1))
 except Exception as e:
  r=dict(context,scenario=n,outcome='FAIL',detail=str(e),elapsed_host_s=round(time.monotonic()-t,1));print(r,flush=True)
  try:
   verify_installed(candidate,installed_digest(pk));shot('FAILED-'+n)
  except Exception:pass
  with (O/'results.jsonl').open('a') as h:h.write(json.dumps(r)+'\n')
  raise
 with (O/'results.jsonl').open('a') as h:h.write(json.dumps(r)+'\n')
 print('PASS',n,r['elapsed_host_s'],flush=True)
def package_info():
 meta=dict(context,installed_apk_sha256=installed_digest(pk),
    api=shell('getprop','ro.build.version.sdk'), fingerprint=shell('getprop','ro.build.fingerprint'),
    data_cleared_by_setup=True, test_fixture='separate ephemeral signed APK; not part of shipped package')
 verify_installed(candidate,meta['installed_apk_sha256'])
 (O/'device.json').write_text(json.dumps(meta,indent=2)); print(meta,flush=True)
def prep():
 verify_disposable_device(lambda key:shell('getprop',key))
 require(hashlib.sha256(app.read_bytes()).hexdigest()==candidate.apk_sha256,
         "Candidate file changed since preflight.")
 shell('input','keyevent','KEYCODE_WAKEUP');shell('wm','dismiss-keyguard')
 for k in ('window_animation_scale','transition_animation_scale','animator_duration_scale'):shell('settings','put','global',k,'0')
 shell('settings','put','system','screen_off_timeout','2147483647')
 if installed_digest(pk)!=candidate.apk_sha256:
  require('Success' in adb('install','-r',app,limit=360),"Candidate installation did not succeed.")
 # Installation output by itself does not prove the correct build; check device bytes.
 verify_installed(candidate,installed_digest(pk))
 for installed_pkg,name in [(fx,'test-fixture'),('org.focusqa.probe','test-probe')]:
  fixture=P/f'build/qa/{name}.apk'
  digest=hashlib.sha256(fixture.read_bytes()).hexdigest()
  if installed_digest(installed_pkg)!=digest:
   require('Success' in adb('install','-r','-t',fixture,limit=360),"Synthetic fixture installation failed.")
  require(installed_digest(installed_pkg)==digest,"Installed synthetic fixture differs from its test APK.")
 # Clear only the intended verified standalone test app on the explicit synthetic setup path.
 verify_disposable_device(lambda key:shell('getprop',key))
 verify_installed(candidate,installed_digest(pk))
 require(args.erase_test_data and args.fresh_disposable,"Test-data erase consent missing.")
 require(shell('pm','clear',pk)=='Success',"Synthetic test-data clear failed.")
 package_info()
def fresh():
 shell('am','force-stop',pk);launch('today');ss=settled_shot('01-Today',['Your orbit','One clear stretch','Ready for takeoff','Find your flow','Find your signal','Study time','Lock in']);assert 'Not set up' in ss or 'has(Protection · Not set up)=true' in probe('has','Protection · Not set up',True)
def airplane():
 shell('cmd','connectivity','airplane-mode','disable');shell('cmd','connectivity','airplane-mode','enable');assert shell('cmd','connectivity','airplane-mode')=='enabled';shell('svc','wifi','disable');shell('svc','data','disable');time.sleep(.75); state=shell('dumpsys','connectivity');(O/'offline-connectivity.txt').write_text(state);assert ('Active default network: none' in state or 'mActiveDefaultNetwork=null' in state or 'Active default network: null' in state), 'Default network still present'
def timer():
 shell('am','force-stop',pk);launch('focus')
 # App preserves the vertical scroll position. After using the lower Start control, return to top to see the live dial/actions.
 def top(): shell('input','swipe','300','220','300','770','170');shell('input','swipe','300','220','300','770','170')
 top()
 if 'has(Pause session)=true' in probe('has','Pause session'):
  tap('End & save',True);tap('End & save')
 tap('Start session',True);top();has('Pause session');tap('Pause session');has('Resume session');shell('am','force-stop',pk);launch('focus');has('Resume session');tap('Resume session');has('Pause session');shot('02-Focus-timer');tap('End & save',True);tap('End & save')
 # Real 0.4.2 displays a receipt on successful save. Start session is behind
 # that modal, so verifying it first creates a false negative.
 has('Done');settled_shot('02b-Session-saved',['Session saved']);tap('Done')
 top();has('Start session',True)
def rules():
 shell('am','force-stop',pk);launch('rules');tap('Add an app rule');tap('Study Test Fixture',True);tap('Save');has('Study Test Fixture');shot('03-Rules');shell('am','force-stop',pk);launch('rules');has('Study Test Fixture')
def settings():
 shell('am','force-stop',pk);launch('settings');has('Set up app protection',True);shot('04-Settings');tap('Set up app protection',True);has('Allow app protection?');tap('Not now');has('Set up app protection',True)
def admin():
 shell('am','force-stop',pk);launch('settings');tap('Device Admin · Off',True);tap('Continue to Android');d=settled_shot('05-Admin-system-prompt',['Activate this device admin','Activate device admin']);assert 'Activate this device admin' in d or 'Activate this device' in d or 'ACTIVATE' in d.upper(),d
 labels=['Activate this device admin app','Activate this device administrator','Activate','Activate app'];ok=False
 for l in labels:
  if f'tap({l})=true' in probe('tap',l,True):ok=True;break
  pt=pixels(l)
  if pt: shell('input','tap',*pt);ok=True;break
 assert ok,'No Android activation label found';time.sleep(.75)
 adminpart=shell('dumpsys','device_policy');(O/'device-admin-active.txt').write_text(adminpart);assert pk+'/.FocusAdminReceiver' in adminpart or pk+'/'+source_ns+'.FocusAdminReceiver' in adminpart
 launch('settings');tap('Device Admin · On',True);tap('Deactivate');time.sleep(1);launch('settings');has('Device Admin · Off',True);(O/'device-admin-removed.txt').write_text(shell('dumpsys','device_policy'))
def consent_and_guard():
 shell('am','force-stop',pk);launch('settings');tap('Set up app protection',True);tap('Agree & continue');d=settled_shot('06-Accessibility-system-prompt',['Downloaded apps','Downloaded services','Screen readers','Volume key shortcut','Installed apps','Installed services']);assert 'Accessibility' in d,d
 # Use stock Settings to obtain consent; on 13+ restricted sideloads remain subject to device confirmation.
 shell('input','keyevent','BACK');launch('settings')
 # Explicit test fixture precondition: enable only the suite app's service on this sterile emulator; separately tested real disclosure and OS Settings presentation.
 comp=pk+'/'+source_ns+'.GuardService';shell('settings','put','secure','enabled_accessibility_services',comp);shell('settings','put','secure','accessibility_enabled','1');time.sleep(1.5); launch('settings')
 has('Protection · Connected',True);dd=shot('07-Guard-connected');assert 'Connected' in dd,dd
 shell('am','start','-W','-n',fx+'/.Fixture');time.sleep(1);d=settled_shot('08-Guard-fixture',['Return to my home screen','Pause all protection','INTENTIONAL PAUSE']);assert 'Return to my home screen' in d,d
 # UiAutomation is targeted at the fixture in this suite; overlay is not part of the application window. Tap the actual overlay bounds recorded by accessibility.
 rr=re.search(r'Pause all protection for 5 min[^|]*?\[(\d+),(\d+)\]\[(\d+),(\d+)\]',d)
 if rr:
  x,y,x2,y2=map(int,rr.groups());pt=((x+x2)//2,(y+y2)//2)
 else:pt=pixels('Pause all protection for 5 min')
 assert pt,d
 shell('input','tap',*pt);time.sleep(.4);d=shot('09-Fixture-uncovered');assert 'Return to my home screen' not in d
 launch('settings');tap('Resume now',True)
 shell('am','start','-W','-n',fx+'/.Fixture');time.sleep(1)
 d=settled_shot('09b-Guard-return-home',['Return to my home screen','Pause all protection','INTENTIONAL PAUSE'])
 rr=re.search(r'Return to my home screen[^|]*?\[(\d+),(\d+)\]\[(\d+),(\d+)\]',d)
 if rr:
  x,y,x2,y2=map(int,rr.groups());pt=((x+x2)//2,(y+y2)//2)
 else:pt=pixels('Return to my home screen')
 assert pt,d;shell('input','tap',*pt);time.sleep(2)
 home=shell('cmd','package','resolve-activity','--brief','-a','android.intent.action.MAIN','-c','android.intent.category.HOME').splitlines()[-1].split('/')[0]
 activity=shell('dumpsys','activity','activities'); assert any(home in line for line in activity.splitlines() if 'mResumedActivity' in line or 'topResumedActivity' in line), 'Did not return to default home app'
 shell('am','start','-W','-a','android.settings.SETTINGS');d=shot('10-System-settings');assert 'Return to my home screen' not in d
 shell('settings','delete','secure','enabled_accessibility_services');shell('settings','put','secure','accessibility_enabled','0');launch('settings');assert 'Permission is off' in shot('11-Revoked')
def insights():
 shell('am','force-stop',pk);launch('insights');has('Independent study',True);d=shot('12-Saved-session');assert 'Independent study' in d,d
def showcase():
 shell('am','force-stop',pk);launch();has('Your orbit.');settled_shot('01-V2-Home',['Your orbit','Launch pad'])
 tap('45 min');has('Start 45 min');tap('Orbit seed. Tap for a short study cue.');has('Pick one page to finish.');tap('Orbit badges',True);has('Your orbit badges');tap('Got it')
 launch('focus');has('Focus time');settled_shot('02-V2-Ready',['Focus time','Countdown'])
 tap('Pomodoro');has('Start session');tap('Stopwatch');has('Start session');tap('Countdown')
 launch('insights');settled_shot('03-V2-Insights',['Insights','7 days','Pulse'])
 launch('settings');settled_shot('04-V2-Settings',['Settings','Orbit theme']);tap('Midnight theme');settled_shot('05-V2-Midnight',['Settings','Orbit theme']);tap('Midnight theme')
def collect():
 verify_disposable_device(lambda key:shell('getprop',key))
 require(args.erase_test_data and args.fresh_disposable,"Test-app uninstall consent missing.")
 verify_installed(candidate,installed_digest(pk))
 (O/'package.txt').write_text(shell('dumpsys','package',pk));(O/'fatal.txt').write_text(shell('logcat','-b','crash','-d','-t','100')); r=adb('uninstall',pk);assert 'Success' in r,r
if args.phase=='setup':step('synthetic-fresh-setup-clear-test-data-not-migration',prep)
if args.phase=='base':
 step('fresh-state-not-active',fresh);step('airplane-mode',airplane);step('offline-timer-pause-process-restart-resume-save',timer);step('offline-rule-create-persist',rules);step('optional-disclosure-decline',settings)
if args.phase=='offline':step('airplane-mode',airplane)
if args.phase=='timer':step('offline-timer-pause-process-restart-resume-save',timer)
if args.phase=='rules':step('offline-rule-create-persist',rules)
if args.phase=='settings':step('optional-disclosure-decline',settings)
if args.phase=='insights':step('finished-session-visible-in-insights',insights)
if args.phase=='showcase':step('v2-preset-mascot-badges-modes-night-toggle',showcase)
if args.phase=='admin':step('system-admin-activation-and-voluntary-removal',admin)
if args.phase=='guard':step('guard-optin-fixture-pause-escape-revoke',consent_and_guard)
if args.phase=='collect':step('uninstall-after-admin-deactivation',collect)

def access_system():
 shell('am','force-stop',pk);launch('settings');tap('Accessibility settings',True)
 resumed=shell('dumpsys','activity','activities')
 assert any('com.android.settings' in q and 'Accessibility' in q for q in resumed.splitlines() if 'mResumedActivity' in q or 'topResumedActivity' in q), 'System accessibility activity is not foreground'
 (O/'system-accessibility-activity.txt').write_text('\n'.join(q for q in resumed.splitlines() if 'mResumedActivity' in q or 'topResumedActivity' in q)+'\n')
 d=settled_shot('13-Actual-Android-Accessibility',['Downloaded services','Volume key shortcut','Screen readers','Installed apps','Installed services']);assert 'Accessibility' in d
if args.phase=='system-settings':step('real-android-accessibility-settings-after-revoke',access_system)

def ensure_rule():
 shell('am','force-stop',pk);launch('rules')
 # Check already persisted fixture before adding it; QA may have run earlier.
 if f'has(Study Test Fixture)=true' not in probe('has','Study Test Fixture',True):
  tap('Add an app rule');tap('Study Test Fixture',True)
  # The selected app label can already be visible in the unsaved editor.
  # Explicitly require the Save control, confirm it, and verify saved list state.
  has('Save',True);shot('Rule-editor-before-save');tap('Save',True)
  before=settled_shot('Rules-fixture-before-restart',['Study Test Fixture'])
  assert '1 enabled' in before or '1 enabled' in probe('dump'),before
  has('Study Test Fixture',True)
 shell('am','force-stop',pk);launch('rules');has('Study Test Fixture',True)
 settled_shot('Rules-fixture',['Study Test Fixture','Add an app rule'])
if args.phase=='ensure-rule':step('persist-selected-test-rule',ensure_rule)

def themes():
 names=['Little Orbit','Paper Skies','Koi','Signal','After School','Pop Press']
 keys=['orbit','paper','koi','signal','after','pop']
 # Settings, database, code package and installed artifact reflect the preview only.
 verify_installed(candidate,installed_digest(pk))
 original=installed_path(source_ns)
 old_sha=None
 if original.startswith('package:'):
  old_sha=shell('sha256sum',original.splitlines()[0][8:]).split()[0]
  if os.environ.get('FOCUS_QA_ORIGINAL_SHA256'):assert old_sha==os.environ['FOCUS_QA_ORIGINAL_SHA256']
 headlines={'orbit':'Your orbit','paper':'Ready for takeoff','koi':'Find your flow','signal':'Find your signal','after':'Study time','pop':'Lock in'}
 def snap(n):
  import statistics
  from PIL import Image
  key,mode,tab=n.split('-')
  required='Focus time' if tab=='focus' else headlines[key]
  # Capture genuine app pixels after the exported tab UI settles. Avoid relying on screenshot alone for selected theme.
  for i in range(6):
   png=adb('exec-out','screencap','-p',binary=True)
   txt=subprocess.run(['tesseract','stdin','stdout','--psm','11'],input=png,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL).stdout.decode(errors='replace')
   norm=re.sub('[^a-z0-9]','',txt.lower())
   img=Image.open(io.BytesIO(png)).convert('RGB')
   # Sample safe gutters; verify that day/night really changed native background.
   lum=statistics.median(sum(img.getpixel((3,y)))/3 for y in range(120,min(825,img.height-100),7))
   wanted_day=(mode=='day' and lum>160) or (mode=='night' and lum<100)
   if re.sub('[^a-z0-9]','',required.lower()) in norm and wanted_day:
    (O/(n+'.png')).write_bytes(png);(O/(n+'-ocr.txt')).write_text(txt);return
   time.sleep(.4)
  raise AssertionError('App screenshot did not settle for '+n)
 for theme,key in zip(names,keys):
  shell('am','force-stop',pk);launch('settings');tap('Choose a visual theme',True);tap(theme,True)
  has(theme,True);has('Daylight',True) # selected label and explicit mode in Settings
  launch('today');snap(key+'-day-today')
  launch('focus');snap(key+'-day-focus')
  launch('settings');tap('Midnight theme',True)
  launch('today');snap(key+'-night-today')
  launch('focus');snap(key+'-night-focus')
  shell('am','force-stop',pk);launch('settings')
  has(theme,True);has('Midnight',True);has('Midnight theme',True)
  tap('Midnight theme',True)
  print('verified theme choice and restart:',theme,flush=True)
  with (O/'theme-matrix.jsonl').open('a') as h:h.write(json.dumps({'theme':theme,'choice_persisted_after_restart':True,'daylight_pixels':key+'-day-today.png','midnight_pixels':key+'-night-today.png'})+'\n')
 # Previous signed app remains installed exactly and does not share local histories.
 if old_sha is not None:
  assert shell('sha256sum',shell('pm','path',source_ns).splitlines()[0][8:]).split()[0]==old_sha
  (O/'original-apk-sha256.txt').write_text(old_sha+'\n')
if args.phase=='themes':step('all-six-selectable-styles-both-modes-restart-side-by-side',themes)
