from PIL import Image
import numpy as np, os
d = r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn2-frames'
def gray(i): return np.asarray(Image.open(os.path.join(d, f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1); N=gray(46)
blank=set(y for y in range(110,1850) if O[y].min()>235 and N[y].min()>235)
for i in [34,35,36,37]:
    g=gray(i); print('== frame',i)
    for y in range(150,1850,50):
        if y not in blank: continue
        row=g[y]; idx=np.where(row<235)[0]
        print('y%4d x%s'%(y, ('%4d'%idx[0]) if len(idx) else '  --'), end=' | ')
    print()