#!/usr/bin/env python3
"""Stage distinct install identities without changing the canonical Kotlin namespace.
No user data copied. Original mode preserves package ID and demands the original signer.
"""
import sys, shutil, re, xml.etree.ElementTree as ET
from pathlib import Path
source,dest,variant=Path(sys.argv[1]),Path(sys.argv[2]),sys.argv[3]
assert variant in ('original','themes','lab')
shutil.copytree(source,dest)
if variant in ('themes','lab'):
    orig='com.shaanguard.studyfocus'; new=orig+'.'+variant
    A='{http://schemas.android.com/apk/res/android}'
    ET.register_namespace('android',A.strip('{}'))
    m=dest/'AndroidManifest.xml'; t=ET.parse(m); root=t.getroot(); assert root.get('package')==orig
    root.set('package',new)
    # Android component short names resolve against the install ID. Resolve explicitly
    # against the unchanged source namespace before setting the new manifest package.
    for component in root.find('application'):
        if component.tag in ('activity','activity-alias','service','receiver','provider'):
            for attribute in ['name','targetActivity']:
                k=A+attribute; x=component.get(k)
                if x and x.startswith('.'): component.set(k,orig+x)
            assert component.get(A+'authorities') is None,'Review authority collision before building.'
    t.write(m,encoding='utf-8',xml_declaration=True)
    # Explicitly identify permission surfaces and launcher label as the separate preview.
    vals=dest/'res/values/strings.xml'; t=ET.parse(vals)
    values={'app_name':'Student Focus Themes','guard_name':'Student Focus Themes · app rules','admin_label':'Student Focus Themes · uninstall reminder','widget_name':'Themes timer shortcut','tile_name':'Themes focus timer','widget_description':'Open the Student Focus Themes timer'}
    for el in t.getroot():
        if el.get('name') in values:el.text=values[el.get('name')].replace('Themes','Lab' if variant=='lab' else 'Themes')
    t.write(vals,encoding='utf-8',xml_declaration=True)
    platform=dest/'java/com/shaanguard/studyfocus/Platform.kt'
    s=platform.read_text(); s=s.replace('.setAction("com.shaanguard.studyfocus.OPEN_FOCUS")','.setAction(context.packageName + ".OPEN_FOCUS")')
    platform.write_text(s)
    # A pair of co-installed focus apps must not be able to accidentally cover each
    # other's permission/recovery UI. Both package IDs are essential in preview rules.
    core=dest/'java/com/shaanguard/studyfocus/Core.kt'
    s=core.read_text().replace('packageName == ownPackage || packageName in essential', f'packageName == ownPackage || packageName == "{orig}" || packageName == "{orig}.themes" || packageName == "{orig}.lab" || packageName in essential')
    core.write_text(s)

    if variant=='lab':
        t=ET.parse(m)
        for perm in t.getroot().findall('uses-permission'):
            if perm.get(A+'name')=='android.permission.INTERNET': t.getroot().remove(perm)
        t.write(m,encoding='utf-8',xml_declaration=True)
