"""Check that only the reviewed production lines changed vs the published Round 11 source."""
from pathlib import Path
import sys,hashlib,json
b,c=map(Path,sys.argv[1:3]);src=Path('app/src/main/java/com/shaanguard/studyfocus')
def blobs(root):return {p.relative_to(root):p.read_bytes() for p in (root/'app').rglob('*') if p.is_file()}
old,new=blobs(b),blobs(c);assert old.keys()==new.keys()
changed={k for k in old if old[k]!=new[k]}
assert changed=={src/'Core.kt',src/'FocusStore.kt'},changed
# Reversing precisely these two additions restores both complete original files.
k=src/'Core.kt';a=new[k].decode();i=a.index('    /** At the exact first instant');j=a.index('    fun finish(): Map<String, Long>',i)
assert i<j and a[i:j].count('fun ')==1 and a[:i]+a[j:]==old[k].decode()
k=src/'FocusStore.kt';z='''            if (usable || data.isNotEmpty()) data
            else if (target != null && evidence.atDayStartInForeground(target)) mapOf(target to 0L)
            else null'''
assert new[k].decode().count(z)==1 and new[k].decode().replace(z,'            if (usable || data.isNotEmpty()) data else null')==old[k].decode()
theme='tests/theme_baseline_contract.json';x=json.loads((b/theme).read_text());y=json.loads((c/theme).read_text())
for path in changed:
 k=str(path);assert x['sha256'][k]==hashlib.sha256(old[path]).hexdigest();x['sha256'][k]=hashlib.sha256(new[path]).hexdigest()
assert x==y
print(f'PASS: {len(old)-2}/{len(old)} app files byte-identical; the two reviewed additions and two matching source digests are the whole production change.')
