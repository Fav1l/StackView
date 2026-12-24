from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'turn3-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1); N=gray(40)
pts=[l.strip().split(',') for l in open(os.path.join(base,'turn3-pts.csv')) if l.strip()]
print('i t dold dfinal')
for i in range(1,41):
    g=gray(i); print('%2d %.3f %.2f %.2f'%(i,float(pts[i-1][1]),np.abs(g-O).mean(),np.abs(g-N).mean()))
# crop selector evidence
im=Image.open(os.path.join(base,'05-pageturn-options.png')).convert('RGB')
im.crop((0,1280,1080,1710)).save(os.path.join(base,'crops','mode-selector-evidence.png'))
print('selector crop saved', im.size)