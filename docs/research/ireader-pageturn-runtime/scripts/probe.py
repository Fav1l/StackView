from PIL import Image
import numpy as np, os
d = r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-frames'
def gray(i): return np.asarray(Image.open(os.path.join(d, f'f{i:03d}.png')).convert('L')).astype(np.int16)
for i in [1,6,12,18,24,32,34]:
    g = gray(i)
    print('--- f%03d  shape=%s mean=%0.1f' % (i, g.shape, g.mean()))
    for y in [200, 700, 1000, 1500, 1850]:
        row = g[y]
        # sample compressed: every 20 px from x=0..1080
        print('y=%d'%y, ' '.join('%d'%v for v in row[::20]))
