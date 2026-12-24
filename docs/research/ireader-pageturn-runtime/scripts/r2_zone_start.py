from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
for name in ['top','middle','bottom']:
    dd=os.path.join(base,'r2zone-'+name+'-frames')
    def gray(i): return np.asarray(Image.open(os.path.join(dd,'f%03d.png'%i)).convert('L')).astype(np.float32)
    for i in [2,4,6,8,10,12]:
        g=gray(i); cm=g[120:1800].mean(0); x=int(np.argmin(cm))
        print(name,i,'darkest_col',x,'val',int(cm[x]),'mean',round(float(cm.mean()),1))