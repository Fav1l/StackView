from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'r2zone-top-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,'f%03d.png'%i)).convert('L')).astype(np.float32)
O=gray(1)
print('O stats',O.min(),O.mean(), O[:1000].min(), O[:1000].mean())
for cut in [1080,1020,1000]: print('cut',cut,'blank',sum(1 for y in range(110,1850) if O[y][:cut].min()>235))
blank=[y for y in range(110,1850) if O[y][:1000].min()>235]
for i in [2,4,6,8,10,12,16,20,24,28,30,31]:
    g=gray(i); xs=[int(np.where(g[y][:1000]<235)[0][0]) for y in blank if (g[y][:1000]<235).any()]
    if len(xs)>50:
        b=np.polyfit(np.array(blank[:len(xs)]),np.array(xs,float),1)[0]
        print(i,'med',int(np.median(xs)),'n',len(xs),'slope %.4f'%b)
print('time',__import__('datetime').datetime.now())