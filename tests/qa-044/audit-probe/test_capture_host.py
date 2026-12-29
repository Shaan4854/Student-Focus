import importlib.util, unittest
from pathlib import Path
H=Path(__file__).resolve().parent
def mod(name,path):
    sp=importlib.util.spec_from_file_location(name,path)
    m=importlib.util.module_from_spec(sp);sp.loader.exec_module(m);return m
c=mod("capture",H/"capture.py")
t=mod("target",H/"screen-target-audit.py")
class Tests(unittest.TestCase):
    def test_readonly_capture(self):self.assertEqual(c.parse_plan("expect:Today;capture:x01",False),["x01"])
    def test_tap_requires_allow(self):
        with self.assertRaises(RuntimeError):c.parse_plan("tap:Rules;capture:x01",False)
    def test_destructive_tap_denied(self):
        for x in ("Delete plan","Reset local data","Clear all","Uninstall"):
            with self.subTest(x=x), self.assertRaises(RuntimeError):c.parse_plan("tap:"+x+";capture:x01",True)
    def test_burst_explicit(self):
        self.assertEqual(c.parse_plan("burst:Start 25 min;capture:x",True),["x"])
        with self.assertRaises(RuntimeError):c.parse_plan("burst:Start 25 min;capture:x",False)
        with self.assertRaises(RuntimeError):c.parse_plan("burst:Delete plan;capture:x",True)
    def test_synthetic_type(self):
        self.assertEqual(c.parse_plan("type:Subject=QA Algebra;capture:x",True),["x"])
        with self.assertRaises(RuntimeError):c.parse_plan("type:Subject=QA Algebra;capture:x",False)
        with self.assertRaises(RuntimeError):c.parse_plan("type:Subject=invalid;tap:Delete;capture:x",True)
        with self.assertRaises(RuntimeError):c.parse_plan("type:Subject=bad@value;capture:x",True)
    def test_no_shell(self):
        with self.assertRaises(RuntimeError):c.parse_plan("shell:pm clear something;capture:x",True)
    def test_invalid_tags(self):
        for q in ("capture:../outside","capture:x;capture:x","capture:"):
            with self.subTest(q=q), self.assertRaises(RuntimeError):c.parse_plan(q,True)
    def test_screen_target_flags_actual_bound(self):
        rpt={"density":2,"nodes":[
            {"path":"0","visible":True,"enabled":True,"clickable":True,"left":0,"right":100,"top":0,"bottom":100},
            {"path":"0/1","visible":True,"enabled":True,"clickable":True,"left":0,"right":30,"top":0,"bottom":60,"text":"Small"},
            {"path":"0/2","visible":False,"enabled":True,"clickable":True,"left":0,"right":30,"top":0,"bottom":30},
            {"path":"0/3","visible":True,"enabled":False,"clickable":True,"left":0,"right":5,"top":0,"bottom":5}
        ]}
        a=t.candidates(rpt);self.assertEqual(len(a),1);self.assertEqual(a[0]["width_dp"],15);self.assertTrue(a[0]["larger_clickable_parent"])
        self.assertEqual(a[0]["status"],"MANUAL_VERIFY_ACTUAL_HIT_REGION_OR_SCROLL")
if __name__=="__main__":unittest.main()
