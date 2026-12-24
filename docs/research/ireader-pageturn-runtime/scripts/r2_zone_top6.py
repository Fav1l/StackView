from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
dd=os.path.join(base,'r2zone-top-frames')
def gray(i): return np.asarray(Image.open(os.path.join(dd,'f%03d.png'%i)).convert('L')).astype(np.float32)
for i in [2,4,6,8,10,12,16,20,24,28,30]:
    g=gray(i); cm=g[120:1800,:1000].mean(0); x=int(np.argmin(cm)); print(i,x,int(cm[x]),round(float(cm[x]),1))