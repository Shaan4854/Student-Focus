"""Portable check of the shipped SQLite DDL and daily-counter DML (not an Android device test)."""
from pathlib import Path
import re, sqlite3, tempfile, concurrent.futures

s=(Path(__file__).resolve().parents[1]/'app/src/main/java/com/shaanguard/studyfocus/FocusStore.kt').read_text()
ddl=re.findall(r'db.execSQL\("""(CREATE.*?)"""\)',s,re.S)+re.findall(r'db.execSQL\("(CREATE[^"]+)"\)',s)
upd=re.findall(r'db.execSQL\("((?:INSERT OR IGNORE INTO interventions|UPDATE interventions SET|DELETE FROM interventions WHERE)[^"]+)"',s)
assert len(ddl)==3 and len(upd)==3
with tempfile.TemporaryDirectory() as d:
    path=Path(d)/'test.sqlite'
    with sqlite3.connect(path) as con:
        for sql in ddl: con.execute(sql)
        assert {r[0] for r in con.execute("SELECT name FROM sqlite_master WHERE type='table'")} >= {'rules','interventions'}
        args=('com.example.demo',"O'Brian " + '測試',"BLOCK",30,10,0,0,127,1,0,'')
        sql='INSERT INTO rules(pkg,label,mode,minutes,delay_secs,start_min,end_min,days,enabled,during_focus,target) VALUES(?,?,?,?,?,?,?,?,?,?,?)'
        first=con.execute(sql,args).lastrowid
        assert first==1 and con.execute('SELECT label FROM rules WHERE id=?',(first,)).fetchone()==(args[1],)
        assert con.execute("UPDATE rules SET enabled=0 WHERE id=?",(first,)).rowcount==1
        assert con.execute('SELECT enabled FROM rules WHERE id=?',(first,)).fetchone()==(0,)
        assert con.execute('DELETE FROM rules WHERE id=?',(first,)).rowcount==1
        assert con.execute("UPDATE rules SET enabled=0 WHERE id=?",(first,)).rowcount==0
        second=con.execute(sql,args).lastrowid
        assert second!=first # Never re-attach an already deleted rule ID to a different row.
        con.execute("INSERT INTO interventions VALUES('2026-01-01',8)")
    def add(day):
        with sqlite3.connect(path,timeout=10) as con:
            con.execute(upd[0],(day,)); con.execute(upd[1],(day,)); con.execute(upd[2],('2026-10-01',))
    with concurrent.futures.ThreadPoolExecutor(6) as pool:
        list(pool.map(add,['2026-12-28']*50 + ['2026-12-29']*25))
    with sqlite3.connect(path) as con:
        assert con.execute("SELECT day,n FROM interventions ORDER BY day").fetchall()==[('2026-12-28',50),('2026-12-29',25)]
        con.execute("UPDATE interventions SET n=2147483647 WHERE day='2026-12-29'")
    add('2026-12-29')
    with sqlite3.connect(path) as con:
        assert con.execute("SELECT n FROM interventions WHERE day='2026-12-29'").fetchone()==(2147483647,)
        assert con.execute('PRAGMA integrity_check').fetchone()==('ok',)
print('PASS shipped SQLite schema, bound strings/roundtrip, edit/delete/stale IDs, retention, 75 concurrent counter updates, saturation, integrity check. Host SQLite, not Android instrumentation.')
