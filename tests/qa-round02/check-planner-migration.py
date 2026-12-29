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
# Round06 separately reviewed the archive recovery tail; the original
# non-DDL prefix is byte-identical to the Round05 predecessor.
export_mark=outside.index('    /** Export completed timer records and plans; deliberately no system app usage or app rules. */')
assert hashlib.sha256(outside[:export_mark].encode()).hexdigest()=='c9824a6e6e482ad7312493a9594c429c2a257f607ed8ad5cdd35974a0040478d', 'unreviewed behavior outside Ledger and approved archive tail'
assert hashlib.sha256(outside[export_mark:].encode()).hexdigest()=='e78775d523176d1c14322de9d107cb1c6fa9ced2ea59635c2104595c6530bd1d', 'unreviewed archive tail change'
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
print('Narrow source gate passed: v3 planner identity/migration and separately reviewed Round06 archive tail only; all other SessionStore code and v1/v2 fixtures remain frozen.')
