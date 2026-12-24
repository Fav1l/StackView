import csv, os
from PIL import Image, ImageDraw, ImageFont
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
# add valid column to threshold csv
p=os.path.join(base,'r2-threshold.csv'); rows=list(csv.reader(open(p)))
if 'valid' not in rows[0]:
    rows[0].append('valid'); out=[rows[0]]
    for r in rows[1:]: out.append(r+['INVALID_longpress' if r[2]=='2000' else 'ok'])
    csv.writer(open(p,'w',newline='')).writerows(out)
# tap chart
t=list(csv.DictReader(open(os.path.join(base,'r2-tap-track.csv'))))
W,H=1100,460; im=Image.new('RGB',(W,H),'white'); d=ImageDraw.Draw(im)
def F(sz=18):
    try: return ImageFont.truetype(r'C:\Windows\Fonts\arial.ttf',sz)
    except: return ImageFont.load_default()
x0,x1=70,1060; y0,y1=70,390
d.text((x0,14),'iReader tap right zone (950,1000): fold x(t) from 60fps screenrecord (18 frames, 1.9881-2.2376s)',fill='black',font=F(20))
for i in range(0,260,25):
    px=x0+(x1-x0)*i/260; d.line([(px,y0),(px,y1)],fill=(230,230,230)); d.text((px-12,y1+4),str(i),fill='black',font=F(13))
for v in range(0,1081,200):
    py=y1-(y1-y0)*v/1080; d.line([(x0,py),(x1,py)],fill=(230,230,230)); d.text((x0-40,py-8),str(v),fill='black',font=F(13))
pts=[(x0+(x1-x0)*float(r['t_ms_rel'])/260, y1-(y1-y0)*float(r['x_fold_median'])/1080) for r in t if r['x_fold_median'] not in ('','None')]
d.line(pts,fill=(30,90,200),width=3)
for r in t:
    if r['x_fold_median'] not in ('','None'):
        px=x0+(x1-x0)*float(r['t_ms_rel'])/260; py=y1-(y1-y0)*float(r['x_fold_median'])/1080; d.ellipse([px-3,py-3,px+3,py+3],fill=(30,90,200))
d.text((x0+380,y0+5),'phase1 0-83ms: 987->225  (accelerating); 83-100ms reset 225->280; phase2 100-150ms: 280->0 (near-linear)',fill=(30,60,150),font=F(14))
d.text((x0,y1+24),'t relative to first change (ms)',fill='black',font=F(15)); d.text((6,y0),'x_fold',fill='black',font=F(15))
im.save(os.path.join(base,'r2-tap-track.png'))
# small crops
for src,dst,box in [('r2tap-frames/f005.png','crops/r2-tap-f005-mid.png',(330,300,760,730)),('r2zone-top-frames/f010.png','crops/r2-zone-top-f010-mid.png',(380,300,810,730)),('r2zone-bottom-frames/f020.png','crops/r2-zone-bottom-f020-mid.png',(220,300,650,730))]:
    Image.open(os.path.join(base,src)).convert('RGB').crop(box).save(os.path.join(base,dst))
print('ok')