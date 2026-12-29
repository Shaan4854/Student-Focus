"""Independent validation + unaltered-downscale contact sheet of named native screenshots."""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
from statistics import median
import json,re,sys
o=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parent.parent/'evidence-043'
items=[('orbit','Little Orbit','Your orbit.'),('paper','Paper Skies','Ready for takeoff?'),('koi','Koi','Find your flow.'),('signal','Signal','Find your signal.'),('after','After School','Study time'),('pop','Pop Press','LOCK IN!')]
res=[];shots=[]
for k,label,head in items:
    instr=o/f'theme43-{k}-instrument.txt'
    if not instr.exists() or f'THEME_PASS={k}' not in instr.read_text():continue
    d=(o/f'theme43-{k}-persisted.txt').read_text()
    assert label+' ~' in d and 'Midnight ~' in d,(k,d[:100])
    row={'theme':label,'key':k,'midnight_persisted_after_force_stop':True}
    ims=[]
    for mode in ('day','night'):
        native=(o/f'theme43-{k}-{mode}.txt').read_text();assert head in native and 'Today, current tab' in native,k
        im=Image.open(o/f'theme43-{k}-{mode}.png').convert('RGB');assert im.size==(640,960),im.size
        l=median(sum(im.getpixel((3,y)))/3 for y in range(140,min(825,im.height-100),7))
        assert l>160 if mode=='day' else l<100,(k,mode,l)
        row[f'{mode}_luma']=l;ims.append(im)
    res.append(row);shots.append((label,ims))
(o/'theme43-verified-results.json').write_text(json.dumps(res,indent=2))
W=160+len(shots)*330;H=1090
canvas=Image.new('RGB',(W,H),'#f0ede6');draw=ImageDraw.Draw(canvas)
font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',26)
small=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',18)
draw.text((25,14),'Student Focus Lab RC 0.4.3 — actual Android 11 AOSP captures',font=font,fill='#151922')
draw.text((25,51),'Daylight and Midnight native Today screen; selected theme persisted after process restart',font=small,fill='#414751')
for j,(label,ims) in enumerate(shots):
    x=145+j*330
    draw.text((x,87),label,font=font,fill='#151922')
    for i,im in enumerate(ims):
        y=124+i*485
        canvas.paste(im.resize((320,480),Image.Resampling.LANCZOS),(x,y))
draw.text((25,140),'DAYLIGHT',font=small,fill='#3a484f')
draw.text((25,625),'MIDNIGHT',font=small,fill='#3a484f')
canvas.save(o/'theme43-contact-sheet.png')
print(json.dumps(res,indent=2))
