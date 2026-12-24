from PIL import Image
import numpy as np, os, csv
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'r2tap-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
pts=[l.strip().split(',') for l in open(os.path.join(base,'r2tap-pts.csv')) if l.strip()]
O=gray(1); N=gray(18)
print('i n_t pts dold dfinal firstdark@1000')
for i in range(1,19):
    g=gray(i); row=g[1000]; idx=np.where(row<235)[0]
    print('%2d %s %.4f %.2f %.2f %s'%(i,pts[i-1][1],float(pts[i-1][1]),np.abs(g-O).mean(),np.abs(g-N).mean(), (str(int(idx[0])) if len(idx) else '')))