"""Static integration/contrast check against the real theme catalogue in UiKit.kt, not device hosting."""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]/"app/src/main"
CODE=ROOT/"java/com/shaanguard/studyfocus"
RES=ROOT/"res"
A="{http://schemas.android.com/apk/res/android}"

def rel(color):
    rgb=[int(color[i:i+2],16)/255 for i in (1,3,5)]
    return sum(w*(c/12.92 if c<=0.04045 else ((c+0.055)/1.055)**2.4) for w,c in zip((.2126,.7152,.0722),rgb))
def contrast(a,b):
    x,y=sorted((rel(a),rel(b)));return (y+.05)/(x+.05)
class ThemeWidgetContract(unittest.TestCase):
    def test_all_twelve_backgrounds_and_real_palette_contrast(self):
        # SkinPalette order in UiKit.kt includes hero/background, heroInk, heroMuted, heroAccent.
        code=(CODE/"UiKit.kt").read_text()
        rows=re.findall(r'"(orbit|paper|koi|signal|after|pop)"\s+to SkinSpec(.*?)(?=\n\s*"(?:orbit|paper|koi|signal|after|pop)"\s+to SkinSpec|\n\)\n)',code,re.DOTALL)
        self.assertEqual(len(rows),6)
        for style,src in rows:
            palette=re.findall(r'SkinPalette\((.*?)\)',src)
            self.assertEqual(len(palette),2)
            for dark,line in enumerate(palette):
                tokens=re.findall(r'"(#[0-9A-Fa-f]{6})"',line)
                self.assertEqual(len(tokens),13)
                f="widget_back.xml" if style=="orbit" and not dark else f'widget_back_{style}_{"night" if dark else "day"}.xml'
                root=ET.parse(RES/"drawable"/f).getroot()
                bg=root.find("solid").get(A+"color")
                if bg.startswith("@color/"):
                    values=ET.parse(RES/"values/styles.xml").getroot()
                    bg=next(v.text for v in values if v.tag=="color" and v.get("name")==bg.split("/")[-1])
                if style!="orbit" or dark:self.assertEqual(bg.upper(),tokens[9].upper())
                for fg in (tokens[10],tokens[12] if style=="orbit" else tokens[11]):
                    ratio=contrast(bg,fg)
                    self.assertGreaterEqual(ratio,4.5,f"{style} {dark} contrast {ratio}")
    def test_theme_art_has_no_personalized_fields_or_polling(self):
        source=(CODE/"Platform.kt").read_text()
        for f in ["seed","plane","fish","wave","pixelcat","popstar"]:
            self.assertIn("R.drawable.widget_"+f,source)
            self.assertEqual(ET.parse(RES/"drawable"/f"widget_{f}.xml").getroot().tag,"vector")
        part=source[source.index("fun show(context"):source.index("class FocusTileService")]
        self.assertNotIn("setTextViewText",part)
        for token in ("SessionStore","SessionHistory","Handler","Timer","UpdateChecker"):
            self.assertNotIn(token,part)
        self.assertEqual(ET.parse(RES/"xml/widget_info.xml").getroot().get(A+"updatePeriodMillis"),"0")
        for idname in ("widget_title_text","widget_subtitle_text","widget_theme_art"):
            self.assertIn("@+id/"+idname,(RES/"layout/focus_widget.xml").read_text())
if __name__=="__main__":unittest.main(verbosity=2)
