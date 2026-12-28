"""A host-side SQL microbenchmark, not an Android or battery benchmark."""
from pathlib import Path
import re,sqlite3,statistics,time
source=(Path(__file__).resolve().parents[1]/'app/src/main/java/com/shaanguard/studyfocus/SessionStore.kt').read_text()
db=sqlite3.connect(':memory:')
for ddl in re.findall(r'db.execSQL\("(CREATE [^"]+)"',source):
    db.execute(ddl)
db.executemany("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",(
    (str(i),i,i,"2026-12-28" if i%100==0 else "2026-12-27","Maths","Countdown",60000,"Ended")
    for i in range(10000)))
query=re.search(r'"(SELECT COUNT\(\*\) FROM journal WHERE day=\?)"',source)[1]
args=('2026-12-28',)
def before():
    data=db.execute('SELECT start,ended,day,subject,mode,study,result FROM journal ORDER BY ended DESC, rowid DESC LIMIT 10000').fetchall()
    return sum(row[2]==args[0] for row in data)
def after():
    return db.execute(query,args).fetchone()[0]
print(db.execute('EXPLAIN QUERY PLAN '+query,args).fetchone()[-1])
for fn in (before,after):
    assert fn()==100
    elapsed=[]
    for _ in range(31):
        start=time.perf_counter_ns()
        assert fn()==100
        elapsed.append((time.perf_counter_ns()-start)/1e6)
    print(fn.__name__,round(statistics.median(elapsed),4),'ms median host SQLite plus Python')
