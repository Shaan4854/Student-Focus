#!/usr/bin/env python3
"""Host-side SQLite and PCM verification; no Android-grant or subjective playback claim."""
import re, sqlite3, shutil, wave, struct, math
from pathlib import Path
P=Path(__file__).resolve().parents[1]
source=(P/'app/src/main/java/com/shaanguard/studyfocus/SessionStore.kt').read_text()
# Execute the actual CREATE/SELECT/prune SQL strings from SessionStore.kt using an in-memory SQLite database.
def query(prefix):
    strings=re.findall(r'"([^"\n]+)"',source)
    q=next(x for x in strings if x.startswith(prefix))
    return q
conn=sqlite3.connect(':memory:')
for init in re.findall(r'db\.execSQL\("(CREATE [^"]+)"',source):
    conn.execute(init)
# Ledger v3 adds SQLite's built-in allocator metadata, not a new study-record table.
assert set(x[0] for x in conn.execute("SELECT name FROM sqlite_master WHERE type='table'"))=={'live','journal','plans','weekly','sqlite_sequence'}
assert [r[1] for r in conn.execute("PRAGMA table_info(sqlite_sequence)")]==['name','seq']
assert list(conn.execute("SELECT name,seq FROM sqlite_sequence"))==[]
conn.execute("INSERT INTO live(slot,id,mode) VALUES(1,'s1','Pomodoro')")
try: conn.execute("INSERT INTO live(slot,id,mode) VALUES(2,'s2','Countdown')")
except sqlite3.IntegrityError: pass
else: raise AssertionError("Multiple active slots accepted")
def entry(i,day,work):
    conn.execute("INSERT INTO journal VALUES(?,?,?,?,?,?,?,?)",(i,110,200,day,'Maths','Countdown',work,'Completed'))
entry('expired','2025-01-01',100)
entry('boundary','2025-01-02',321)
entry('new','2026-01-01',123)
conn.execute(query('DELETE FROM journal WHERE day <'),('2025-01-02',))
assert {r[0] for r in conn.execute("SELECT id FROM journal")}=={'boundary','new'}
entry('second','2026-01-01',77)
assert list(conn.execute(query('SELECT day,SUM(study)'),('2025-12-26','2026-01-01')))==[('2026-01-01',200)]
conn.commit()
try:
    with conn:
        conn.execute("DELETE FROM live")
        entry('new','2026-01-01',999)
except sqlite3.IntegrityError: pass
else: raise AssertionError("Duplicate archive accepted")
assert list(conn.execute("SELECT id FROM live"))==[('s1',)]
conn.execute("INSERT INTO plans VALUES (2,'Maths','2026-03-07',20),(1,'Physics','2026-02-02',30)")
assert list(conn.execute(query('SELECT id,subject,day,goal FROM plans')))[0][1]=='Physics'
conn.execute("INSERT INTO weekly VALUES (1,'Maths',5,960,25),(2,'Physics',1,600,45)")
assert [r[1] for r in conn.execute(query('SELECT id,subject,weekday,at_min,length FROM weekly'))]==['Physics','Maths']
try: conn.execute("INSERT INTO weekly VALUES (3,'Bad',8,960,25)")
except sqlite3.IntegrityError: pass
else: raise AssertionError("Invalid weekly day accepted")
export=list(conn.execute(query('SELECT start,ended,day,subject,mode,study,result FROM journal ORDER BY ended,rowid')))
assert [r[5] for r in export]==[321,123,77]
conn.execute("DELETE FROM journal")
assert conn.execute("SELECT COUNT(*) FROM plans").fetchone()[0]==2
assert conn.execute("SELECT COUNT(*) FROM live").fetchone()[0]==1
assert dict(conn.execute("SELECT name,seq FROM sqlite_sequence"))=={'plans':2,'weekly':2}
conn.execute("DELETE FROM plans");conn.execute("DELETE FROM weekly")
assert dict(conn.execute("SELECT name,seq FROM sqlite_sequence"))=={'plans':2,'weekly':2}
conn.execute("INSERT INTO plans(subject,day,goal) VALUES('Replacement','2026-02-02',30)")
conn.execute("INSERT INTO weekly(subject,weekday,at_min,length) VALUES('Replacement',1,600,45)")
assert list(conn.execute("SELECT id FROM plans"))==[(3,)]
assert list(conn.execute("SELECT id FROM weekly"))==[(3,)]
with wave.open(str(P/'app/src/main/res/raw/quiet_rain.wav'),'rb') as wav:
    assert(wav.getframerate(),wav.getnchannels(),wav.getsampwidth(),wav.getnframes())==(16000,1,2,128000)
    pcm=struct.unpack('<128000h',wav.readframes(wav.getnframes()))
peak=max(abs(x) for x in pcm)
rms=(sum(x*x for x in pcm)/len(pcm))**.5
assert 500<peak<31000 and 0<rms<peak
assert abs(pcm[-1]-pcm[0])<0.09*32767
print(f'FOCUS STORAGE + PCM PASS: journal single-slot, prune, grouping, duplicate+rollback, sorted plans/timetable/export, selective reset, v3 non-recycled allocator; mono 16 kHz/8s, peak={20*math.log10(peak/32767):.2f}dBFS RMS={20*math.log10(rms/32767):.2f}dBFS, seam delta={abs(pcm[-1]-pcm[0])}/32767')
