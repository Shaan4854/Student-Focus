"""Executable SQL and policy boundaries for the native study controls."""
from pathlib import Path
import datetime
import re
import sqlite3
import unittest

ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/'app/src/main/java/com/shaanguard/studyfocus'
store=(SRC/'SessionStore.kt').read_text()

def sql(prefix):
    return next(q for q in re.findall(r'"([^"\n]+)"',store) if q.startswith(prefix))

class StudyControls(unittest.TestCase):
    def test_indexed_count_subjects_and_pages(self):
        db=sqlite3.connect(':memory:')
        self.addCleanup(db.close)
        for statement in re.findall(r'db.execSQL\("(CREATE [^"]+)"',store):
            db.execute(statement)
        today=datetime.date(2026,12,28)
        rows=[(i,10,20,str(today-datetime.timedelta(days=i%10)),'Maths' if i%2==0 else 'English','Countdown',60000,'Completed') for i in range(10010)]
        db.executemany('INSERT INTO journal VALUES (?,?,?,?,?,?,?,?)',rows)
        n=sql('SELECT COUNT(*) FROM journal')
        plan=db.execute('EXPLAIN QUERY PLAN '+n,(str(today),)).fetchone()
        self.assertIn('journal_days',plan[-1])
        self.assertEqual(db.execute(n,(str(today),)).fetchone()[0],1001)
        args=(str(today-datetime.timedelta(days=6)),str(today))
        # Kotlin adds the canonical-date predicate for standard calendar ranges.
        # Resolve the actual constant rather than duplicating its SQL in the test.
        clause=re.search(r'private const val CALENDAR_DAY="([^"]+)"',store).group(1)
        aggregate=sql("SELECT subject,SUM").replace('${datedRange(from,through)}'," AND "+clause)
        self.assertEqual(db.execute(aggregate,args).fetchall(),
            [('Maths',4004*60000),('English',3003*60000)])
        self.assertEqual(len(db.execute(sql("SELECT day FROM journal"),args).fetchall()),7)
        page=sql('SELECT start,ended,day,subject,mode,study,result,id FROM journal ORDER BY ended DESC')
        page=page.replace('$max','13').replace('${offset.coerceAtLeast(0)}','?')
        a,b=[db.execute(page,(offset,)).fetchall() for offset in (0,12)]
        self.assertEqual(len(a),13)
        self.assertEqual(a[-1],b[0])
        self.assertEqual(a[0][2],str(today-datetime.timedelta(days=9)))
        db.execute('INSERT INTO journal VALUES (?,?,?,?,?,?,?,?)',('damaged',0,0,str(today-datetime.timedelta(days=1))+'?', 'Unassigned','Countdown',1234,'Ended'))
        self.assertEqual(db.execute(aggregate,args).fetchall(),[('Maths',4004*60000),('English',3003*60000)])

    def test_no_general_accessibility_text_capture(self):
        g=(SRC/'GranularClassifier.kt').read_text()
        s=(SRC/'GuardService.kt').read_text()
        # Package imports such as android.text.Spanned are not accessibility value reads.
        statements='\n'.join(line for line in g.splitlines() if not line.startswith('import '))
        self.assertEqual(len(re.findall(r'\.text\b',statements)),1)
        self.assertNotIn('contentDescription',g)
        self.assertNotIn('getText(',g)
        for boundary in ('it.mode in ContentRules.websites','it.mode in ContentRules.creators',
                'fieldId != null && id == fieldId','trustedLabelBounds?.contains(rect) == true && !control.isFocused && !control.isEditable',
                'control.isPassword','!control.isVisibleToUser','count > 96 - allocated','seen == 1 && label != null'):
            self.assertLess(g.index(boundary),g.index('label.text'))
        for boundary in ("b.intersect(trustedLabelBounds)", "if (control.isFocused) return Match()", 'local in incompatible && overlaps'):
            self.assertLess(g.index(boundary),g.index('label.text'))
        self.assertIn('value.length in 4..maxLength',g)
        self.assertIn('if(active.any{it.mode=="BLOCK"})emptyList()',s)
        for forbidden in ['Log.', 'println(', 'SharedPreferences', 'ContentValues','getContentDescription']:
            self.assertNotIn(forbidden,g)
        self.assertIn('mode in ContentRules.fields && !consent.isChecked',(SRC/'MainActivity.kt').read_text())

    def test_light_rendering_and_art(self):
        assets=ROOT/'app/src/main/assets/scenes'
        for name in ['koi','signal','after','pop','paper']:
            day,night=[(assets/(name+'_'+mode+'.webp')).read_bytes() for mode in ('day','night')]
            self.assertNotEqual(day,night)
            for data in (day,night):
                self.assertEqual(data[8:12],b'WEBP')
                self.assertLess(len(data),110*1024)
        ui=(SRC/'UiKit.kt').read_text()
        motion=(SRC/'NativeMotion.kt').read_text()
        for flag in ('isLowRamDevice','isPowerSaveMode','ValueAnimator.areAnimatorsEnabled()'):
            self.assertIn(flag,motion)
        for flag in ('inSampleSize=sample','2304*1024','WeakReference(view)','MotionPolicy.sample(dpHeight,ui.motion.profile())'):
            self.assertIn(flag,ui)
        self.assertNotIn('entries(this,10000)',(SRC/'MainActivity.kt').read_text())
