#!/usr/bin/env python3
"""Narrow v3 migration source gate; fixtures and non-export, non-DDL code remain frozen."""
import hashlib,re,sqlite3,sys
from pathlib import Path
root=Path(sys.argv[1])
here=Path(__file__).resolve().parent
s=(root/'app/src/main/java/com/shaanguard/studyfocus/SessionStore.kt').read_text()
prefix=s.index('    private class Ledger(')
suffix=s.index('    private var ledger:Ledger?',prefix)
outside=s[:prefix]+s[suffix:]
# R7 reviewed only the functional exam read/recovery gate. The unchanged
# bytes before this region and between it and the R6 archive tail are
# independently pinned to the exact R6 source; DDL and historical fixtures
# retain their separate checks below.
start=outside.index('    internal data class UndatedExam(')
end=outside.index('    /** Edit one existing row',start)
export_mark=outside.index('    /** Export completed timer records and plans; deliberately no system app usage or app rules. */')
# R15 narrows the intentionally changed portion to the reviewed checkpoint block.
# Its surrounding timer/archive code is still pinned to byte-identical R14 values.
cp_start=outside.index('    private fun checkpoint(c:Context,minimum:')
cp_end=outside.index('    private fun current(c:Context,id:String,sequence:Long):',cp_start)
for region,digest in [
    (outside[:cp_start],'71bd478b502b6634a9b4f6bd9a49669dc47aa3e63a5df879b01d15bc12183e79'),
    (outside[cp_start:cp_end],'f1b2105ffed507167d5c5e3bcd63452953419ab20a7943000160f8b251803a4a'),
    (outside[cp_end:start],'8eba82ff1e8045984c23b74a503e320a759b4743b4229770239c100c1a2cec9f'),
    (outside[start:end],'f05ac48f6d7218470429ed88b2e84fe07ed532efc842c6525baf0c393f20c027'),
    (outside[end:export_mark],'d94053b65284dea4d118800f0469b3bfc08ffff98334f53399277c401898293d'),
    (outside[export_mark:],'e78775d523176d1c14322de9d107cb1c6fa9ced2ea59635c2104595c6530bd1d'),
]:
    assert hashlib.sha256(region.encode()).hexdigest()==digest, 'unreviewed non-DDL or archive change'
assert 'SQLiteOpenHelper(c,"study_ledger_v1.db",null,3)' in s
old_v1=(here/'legacy-ledger-v1.sql').read_text()
old_v2=(here/'legacy-ledger-v2.sql').read_text()
# Confirm fixtures are independent historical declarations, not generated v3 names.
assert old_v2.startswith(old_v1)
assert hashlib.sha256(old_v1.encode()).hexdigest()=='9ae7a544390cd873ac3855369715ac6fbe76df4b0571d9e349d42b212c81b9a6'
assert hashlib.sha256(old_v2.encode()).hexdigest()=='81638f9e498d4768da9546a1119de21e0b45ec3f514132c029da6fdeb9bfe9ca'
assert 'AUTOINCREMENT' not in old_v1 and 'AUTOINCREMENT' not in old_v2
fresh=re.findall(r'db.execSQL\("(CREATE (?:TABLE|INDEX) [^"]+)"\)',s[prefix:suffix])
assert len(fresh)==6
with sqlite3.connect(':memory:') as db:
    db.executescript(old_v2)
    old=db.execute("SELECT type,name,sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name").fetchall()
with sqlite3.connect(':memory:') as db:
    db.executescript(';'.join(fresh)+';')
    new=db.execute("SELECT type,name,sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name").fetchall()
assert len(new)==len(old)
for (ty,n,ddl),(nty,nn,nddl) in zip(old,new):
    assert (ty,n)==(nty,nn)
    expected=ddl.replace('INTEGER PRIMARY KEY','INTEGER PRIMARY KEY AUTOINCREMENT',1) if n in ('plans','weekly') else ddl
    assert nddl==expected,(n,ddl,nddl)
expected_migration=[
    'ALTER TABLE plans RENAME TO plans_identity_legacy',
    'INSERT INTO plans(id,subject,day,goal) SELECT id,subject,day,goal FROM plans_identity_legacy',
    'DROP TABLE plans_identity_legacy',
    'ALTER TABLE weekly RENAME TO weekly_identity_legacy',
    'INSERT INTO weekly(id,subject,weekday,at_min,length) SELECT id,subject,weekday,at_min,length FROM weekly_identity_legacy',
    'DROP TABLE weekly_identity_legacy',
]
actual_migration=re.findall(r'db.execSQL\("((?:ALTER|INSERT|DROP) [^"]+)"\)',s[prefix:suffix])
assert actual_migration==expected_migration
print('Narrow source gate passed: v3 planner identity/migration and reviewed archive-tail, exam-date and observed-work checkpoint regions; all other SessionStore code and v1/v2 fixtures remain frozen.')
