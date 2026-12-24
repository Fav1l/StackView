from PIL import Image, ImageDraw, ImageFont
import csv, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
def F(sz=18):
    try: return ImageFont.truetype(r'C:\Windows\Fonts\arial.ttf', sz)
    except: return ImageFont.load_default()
rows=list(csv.DictReader(open(os.path.join(base,'fold-track-turn1.csv'))))
def num(v):
    try: return float(v)
    except: return None
# ---------- chart 1 fold track ----------
W,H=1200,840; im=Image.new('RGB',(W,H),'white'); d=ImageDraw.Draw(im)
x0,x1=90,1160; ytop,ybot=70,430; pt=1100
d.text((x0,14),'iReader 8.7.5.2 simulation turn, 1080x1920, screenrecord @60fps: horizontal swipe (1000,1200)->(100,1200), 350 ms',fill='black',font=F(20))
# top axes
for gx in range(0,551,50):
    px=x0+(x1-x0)*gx/540; d.line([(px,ytop),(px,ybot)],fill=(230,230,230)); d.text((px-20,ybot+4),str(gx),fill='black',font=F(14))
for gy in range(0,1081,200):
    py=ybot-(ybot-ytop)*gy/1080; d.line([(x0,py),(x1,py)],fill=(230,230,230)); d.text((x0-52,py-8),str(gy),fill='black',font=F(14))
d.text((x1-250,ytop-30),'time (ms) ->',fill='black',font=F(16)); d.text((8,ytop),'x of crease (px)',fill='black',font=F(16))
seq=[(num(r['t_ms']),num(r['x_fold']),int(r['frame'])) for r in rows]
pts=[(x0+(x1-x0)*t/540, ybot-(ybot-ytop)*xf/1080) for t,xf,_ in seq]
d.line(pts,fill=(30,90,200),width=3)
for (px,py),r in zip(pts,seq):
    d.ellipse([px-3,py-3,px+3,py+3],fill=(30,90,200))
# mark release and snapback
rx=x0+(x1-x0)*350/540; d.line([(rx,ytop),(rx,ybot)],fill=(220,60,60),width=2); d.text((rx-150,ytop-26),'swipe UP at 350 ms',fill=(220,60,60),font=F(16))
d.text((x0+8,444),'drag: x_crease ~= x_touch - 56 px (after ~70 ms);  ~2.57 px/ms',fill=(30,90,200),font=F(17))
d.text((x0+8,470),'release: fold snaps x 25 -> 264 then completes in 133 ms  (no backface plateau)',fill=(150,60,0),font=F(17))
# bottom widths
ytop2,ybot2=600,800
for gx in range(0,551,50):
    px=x0+(x1-x0)*gx/540; d.line([(px,ytop2),(px,ybot2)],fill=(235,235,235)); d.text((px-20,ybot2+4),str(gx),fill='black',font=F(14))
for gy in range(0,301,100):
    py=ybot2-(ybot2-ytop2)*gy/300; d.line([(x0,py),(x1,py)],fill=(235,235,235)); d.text((x0-40,py-8),str(gy),fill='black',font=F(14))
d.text((8,ytop2),'band width (px)',fill='black',font=F(16))
pw=[(num(r['t_ms']),num(r['plateau_w'])) for r in rows if num(r['plateau_w']) is not None]
sw=[(num(r['t_ms']),num(r['shadow_w'])) for r in rows if 7<=int(r['frame'])<=29 and num(r['shadow_w']) is not None]
d.line([(x0+(x1-x0)*t/540, ybot2-(ybot2-ytop2)*w/300) for t,w in sw],fill=(230,130,30),width=3)
d.line([(x0+(x1-x0)*t/540, ybot2-(ybot2-ytop2)*w/300) for t,w in pw],fill=(30,90,200),width=3)
d.text((x0+10,ytop2+8),'orange = shadow trough width (converges ~258 px)',fill=(200,110,20),font=F(16))
d.text((x0+10,ytop2+34),'blue = white backface plateau width (0 -> 242 px at 367 ms, then absent)',fill=(30,90,200),font=F(16))
d.text((x0,ytop2-24),'Visible band widths at blank row y=1000 (same x-scroll as above)',fill='black',font=F(16))
im.save(os.path.join(base,'fold-track-turn1.png')); print('chart1 ok')
# ---------- chart 2 band profile f018 ----------
from PIL import Image as I
import numpy as np
g=np.asarray(I.open(os.path.join(base,'turn1-frames','f018.png')).convert('L')).astype(int)[1000]
W,H=1200,480; im=I.new('RGB',(W,H),'white'); d=ImageDraw.Draw(im)
x0,x1=80,1160; xr0,xr1=240,700; y0,y1=70,400; vmax=260
for v in range(120,261,20):
    py=y1-(y1-y0)*(v-120)/(vmax-120); d.line([(x0,py),(x1,py)],fill=(230,230,230)); d.text((x0-55,py-8),str(v),fill='black',font=F(14))
for x in range(250,701,50):
    px=x0+(x1-x0)*(x-xr0)/(xr1-xr0); d.line([(px,y0),(px,y1)],fill=(240,240,240)); d.text((px-15,y1+4),str(x),fill='black',font=F(14))
# band shading
for xa,xb,col in [(256,279,(255,220,220)),(280,406,(220,235,255)),(406,664,(235,235,235))]:
    pa=x0+(x1-x0)*(xa-xr0)/(xr1-xr0); pb=x0+(x1-x0)*(xb-xr0)/(xr1-xr0); d.rectangle([pa,y0,pb,y0+22],fill=col)
d.text((x0,y0-30),'Luminance across fold, frame 18 (t=267 ms), blank row y=1000',fill='black',font=F(20))
pp=[(x0+(x1-x0)*(x-xr0)/(xr1-xr0), y1-(y1-y0)*(g[x]-120)/(vmax-120)) for x in range(xr0,xr1+1)]
d.line(pp,fill=(20,20,20),width=3)
d.text((x0+40,y0+28),'crease 24px, Lmin 145',fill=(160,0,0),font=F(16))
d.text((x0+270,y0+28),'backface plateau 126px, ghost ink ~183',fill=(0,60,160),font=F(16))
d.text((x0+640,y0+28),'shadow 258px, min 154 @x=555',fill=(60,60,60),font=F(16))
d.text((x0+40,y0+52),'old page (front)',fill='black',font=F(16))
d.text((x0+960,y0+52),'new page',fill='black',font=F(16))
d.text((x0,y1+30),'x on screen (px)',fill='black',font=F(16))
d.text((6,y0+60),'L',fill='black',font=F(16))
im.save(os.path.join(base,'band-profile-turn1-f018.png')); print('chart2 ok')
# ---------- chart 3 diagonal contour ----------
cr=list(csv.DictReader(open(os.path.join(base,'crease-contour-turn2-f035.csv'))))
W,H=620,900; im=I.new('RGB',(W,H),'white'); d=ImageDraw.Draw(im)
ax0,ax1=60,520; ay0,ay1=50,850
d.rectangle([ax0,ay0,ax1,ay1],outline=(150,150,150))
for yy in range(0,1921,200):
    py=ay1-(ay1-ay0)*yy/1920; d.line([(ax0,py),(ax1,py)],fill=(235,235,235)); d.text((ax0-48,py-8),str(yy),fill='black',font=F(14))
for xx in range(0,1081,200):
    px=ax0+(ax1-ax0)*xx/1080; d.line([(px,ay0),(px,ay1)],fill=(235,235,235)); d.text((px-15,ay1+4),str(xx),fill='black',font=F(14))
pts=[(ax0+(ax1-ax0)*int(r['x_crease'])/1080, ay1-(ay1-ay0)*int(r['y'])/1920) for r in cr]
d.line(pts,fill=(30,90,200),width=4)
for y in [150,500,1000,1350,1600,1700,1800]:
    r=min(cr,key=lambda r:abs(int(r['y'])-y)); xx=int(r['x_crease']); yy=int(r['y'])
    px=ax0+(ax1-ax0)*xx/1080; py=ay1-(ay1-ay0)*yy/1920; d.ellipse([px-4,py-4,px+4,py+4],fill=(220,60,60)); d.text((px+8,py-22),'x=%d,y=%d'%(xx,yy),fill=(180,30,30),font=F(14))
d.text((ax0,14),'turn2 f035 (t=+17ms after burst): diagonal crease contour x(y)',fill='black',font=F(20))
d.text((ax0,ay1+28),'x crease (px)',fill='black',font=F(16)); d.text((8,ay0),'y (px)',fill='black',font=F(16))
d.text((ax0+20,ay1-70),'slope dx/dy: -0.40 (top) -> -0.84 (mid)',fill=(30,90,200),font=F(16))
d.text((ax0+20,ay1-46),'bottom dog-ear turns back: 108 -> 293',fill=(220,60,60),font=F(16))
im.save(os.path.join(base,'diagonal-crease-contour-turn2-f035.png')); print('chart3 ok')