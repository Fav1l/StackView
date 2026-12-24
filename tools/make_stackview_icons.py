from pathlib import Path
from PIL import Image, ImageDraw
res = Path(r'E:\MangaStack\apps\android\app\src\main\res')
src = Image.open(r'E:\MangaStack\docs\assets\stackview-platform-icon.png').convert('RGBA')
print('source icon', src.size, src.mode, src.getpixel((0, 0)), src.getchannel('A').getextrema())
sizes = {'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
mask = Image.new('L', src.size, 0); ImageDraw.Draw(mask).ellipse((0, 0, src.width - 1, src.height - 1), fill=255)
round_src = Image.new('RGBA', src.size, (0,0,0,0)); round_src.paste(src, mask=mask)
for d, sz in sizes.items():
    out = res / ('mipmap-' + d)
    src.resize((sz, sz), Image.Resampling.LANCZOS).save(out / 'ic_launcher.webp', 'WEBP', quality=95)
    round_src.resize((sz, sz), Image.Resampling.LANCZOS).save(out / 'ic_launcher_round.webp', 'WEBP', quality=95)
print('legacy icons updated')
def rr(x, y, w, h, r):
    return f'M{x+r:.2f},{y:.2f} H{x+w-r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+w:.2f},{y+r:.2f} V{y+h-r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+w-r:.2f},{y+h:.2f} H{x+r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x:.2f},{y+h-r:.2f} V{y+r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+r:.2f},{y:.2f} Z'
lines = [
    '<?xml version="1.0" encoding="utf-8"?>',
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
    '    android:width="108dp" android:height="108dp"',
    '    android:viewportWidth="108" android:viewportHeight="108">',
    '    <group android:translateX="12.0" android:translateY="14.9" android:scaleX="0.289" android:scaleY="0.289">',
    '        <path android:fillColor="#FBF8F2" android:pathData="' + rr(38, 32, 112, 112, 26) + '" />',
    '        <path android:fillColor="#2B2E29" android:pathData="' + rr(134, 106, 84, 84, 24) + '" />',
    '        <group android:rotation="45" android:pivotX="196" android:pivotY="182">',
    '            <path android:fillColor="#EBA24E" android:pathData="' + rr(156, 142, 80, 80, 18) + '" />',
    '        </group>',
    '        <group android:rotation="45" android:pivotX="184" android:pivotY="170">',
    '            <path android:fillColor="#D95C36" android:pathData="' + rr(142, 128, 84, 84, 20) + '" />',
    '        </group>',
    '    </group>',
    '</vector>',
    '',
]
(res / 'drawable' / 'ic_launcher_foreground.xml').write_text('\n'.join(lines), encoding='utf-8')
bg = '\n'.join(['<?xml version="1.0" encoding="utf-8"?>','<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">','    <solid android:color="#191C19" />','</shape>',''])
(res / 'drawable' / 'ic_launcher_background.xml').write_text(bg, encoding='utf-8')
print('adaptive foreground updated (DEFLECT dark variant)')
