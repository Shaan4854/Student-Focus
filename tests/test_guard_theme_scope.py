"""Source-level theme regression; optional exact comparison to the prior delivered ZIP.

Usage: python tests/test_guard_theme_scope.py [previous-source.zip]
This is not an Android compositor or device test.
"""
from pathlib import Path
from zipfile import ZipFile
import sys
import re
import unittest
ROOT = Path(__file__).resolve().parents[1]
SOURCE = (ROOT / "app/src/main/java/com/shaanguard/studyfocus/GuardService.kt").read_text()
BASELINE = Path(sys.argv.pop(1)) if len(sys.argv) == 2 and Path(sys.argv[1]).is_file() else None

def without_decoration(source):
    # Only button decoration and the header label are intended to differ. Preserve the helper's
    # callbacks, dimensions, click targets, and logic on both sides of each styling block.
    start = source.index('                text = title; isAllCaps=false; textSize=16f; minHeight=dp(52)\n')
    start += len('                text = title; isAllCaps=false; textSize=16f; minHeight=dp(52)\n')
    end = source.index('                stateListAnimator=null',start)
    source = source[:start] + '                /* style only */\n' + source[end:]
    a = source.index('        label("')
    b = source.index('\n',a)
    assert 'INTENTIONAL PAUSE' in source[a:b]
    return (source[:a]+'        /* theme name only */'+source[b:]).replace('import java.util.Locale\n','')

class GuardThemeScope(unittest.TestCase):
    def test_theme_decoration(self):
        self.assertIn('UiKit(this, store.prefs.getBoolean("dark", false))',SOURCE)
        self.assertIn('palette.skinName.uppercase(Locale.ROOT)',SOURCE)
        self.assertIn('if (primary) palette.skinAction else palette.soft',SOURCE)
        self.assertIn('if (primary) palette.skinActionInk else ink',SOURCE)
        self.assertIn('palette.skinRound.coerceIn(10,24)',SOURCE)

    def test_recovery_labels_and_target(self):
        self.assertIn('minHeight=dp(52)',SOURCE)
        self.assertIn('button("Return to my home screen",true)',SOURCE)
        self.assertIn('button("Pause all protection for 5 min",false) { pause() }',SOURCE)
        self.assertIn('WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE',SOURCE)
        self.assertIn('WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL',SOURCE)

    def test_no_policy_refresh_on_theme(self):
        start = SOURCE.index('override fun onSharedPreferenceChanged')
        end = SOURCE.index('private fun allowed()',start)
        listener = SOURCE[start:end]
        self.assertNotIn('theme_style',listener)
        self.assertNotIn('"dark"',listener)

    def test_button_contrast_fallback(self):
        self.assertIn('ratio(preferred) >= 4.5',SOURCE)
        self.assertIn('if (ratio(Color.WHITE) >= ratio(Color.BLACK)) Color.WHITE else Color.BLACK',SOURCE)
        for i in range(10001):
            luminance = i / 10000
            black = (luminance + .05)/.05
            white = 1.05/(luminance+.05)
            self.assertGreaterEqual(max(black,white),4.5)

    def test_all_actual_guard_palette_pairs(self):
        ui=(ROOT/"app/src/main/java/com/shaanguard/studyfocus/UiKit.kt").read_text()
        palettes=re.findall(r'SkinPalette\(("[^\n]+")\)',ui)
        self.assertEqual(len(palettes),12,"6 themes times 2 appearances")
        def luminance(color):
            rgb=[int(color[i:i+2],16)/255 for i in (1,3,5)]
            return sum(w*(v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4)
                for w,v in zip((.2126,.7152,.0722),rgb))
        def ratio(a,b):
            x,y=sorted((luminance(a),luminance(b)))
            return (y+.05)/(x+.05)
        checks=0
        low=21.
        for line in palettes:
            colors=re.findall(r'"(#[0-9a-fA-F]{6})"',line)
            self.assertEqual(len(colors),13)
            # Correspond to real paper/ink, action/actionInk and soft/ink pairs.
            for i,j in ((0,2),(7,8),(6,2)):
                n=ratio(colors[i],colors[j])
                self.assertGreaterEqual(n,4.5)
                low=min(low,n);checks+=1
        self.assertEqual(checks,36)
        print(f"{checks} actual guard palette pairs >= {low:.2f}:1")

    @unittest.skipUnless(BASELINE,'Pass previous-source.zip for a strict original comparison')
    def test_previous_policy_byte_identical(self):
        with ZipFile(BASELINE) as archive:
            path = next(p for p in archive.namelist() if p.endswith('/GuardService.kt'))
            prior = archive.read(path).decode()
        self.assertEqual(without_decoration(prior),without_decoration(SOURCE))

if __name__ == '__main__': unittest.main()
