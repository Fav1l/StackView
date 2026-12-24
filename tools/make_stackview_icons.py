from pathlib import Path
from PIL import Image, ImageDraw
import math, html
res = Path(r'E:\MangaStack\apps\android\app\src\main\res')
src = Image.open(r'E:\MangaStack\docs\assets\stackview-brand-icon.png').convert('RGBA')
sizes = {'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
mask = Image.new('L', src.size, 0)
ImageDraw.Draw(mask).ellipse((0, 0, src.width - 1, src.height - 1), fill=255)
round_src = Image.new('RGBA', src.size, (0,0,0,0)); round_src.paste(src, mask=mask)
for d,sz in sizes.items():
    out = res / ('mipmap-' + d)
    src.resize((sz,sz), Image.Resampling.LANCZOS).save(out / 'ic_launcher.webp', 'WEBP', quality=95)
    round_src.resize((sz,sz), Image.Resampling.LANCZOS).save(out / 'ic_launcher_round.webp', 'WEBP', quality=95)
print('raster icons done')
def rr(x,y,w,h,r):
    return f'M{x+r:.2f},{y:.2f} H{x+w-r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+w:.2f},{y+r:.2f} V{y+h-r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+w-r:.2f},{y+h:.2f} H{x+r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x:.2f},{y+h-r:.2f} V{y+r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+r:.2f},{y:.2f} Z'
scale = 62.0 / 210.0
ox = (108 - 164 * scale) / 2 - 56 * scale
oy = (108 - 210 * scale) / 2 - 26 * scale
rects = [(56,26,146,202,16,'#2B2E29'),(68,33,140,198,16,'#EBA24E'),(80,40,140,196,16,'#FBF8F2'),(104,82,92,14,7,'#191C19'),(104,110,72,14,7,'#191C19'),(104,142,96,14,7,'#D95C36'),(104,180,58,14,7,'#191C19')]
paths=[]
for (x,y,w,h,r,color) in rects:
    paths.append('    <path android:fillColor="' + color + '" android:pathData="' + rr(ox + x*scale, oy + y*scale, w*scale, h*scale, r*scale) + '" />')
fg = '\n'.join(['<?xml version="1.0" encoding="utf-8"?>','<vector xmlns:android="http://schemas.android.com/apk/res/android"','    android:width="108dp"','    android:height="108dp"','    android:viewportWidth="108"','    android:viewportHeight="108">'] + paths + ['</vector>',''])
(res / 'drawable' / 'ic_launcher_foreground.xml').write_text(fg, encoding='utf-8')
bg = '\n'.join(['<?xml version="1.0" encoding="utf-8"?>','<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">','    <solid android:color="#191C19" />','</shape>',''])
(res / 'drawable' / 'ic_launcher_background.xml').write_text(bg, encoding='utf-8')
print('adaptive vector done')
