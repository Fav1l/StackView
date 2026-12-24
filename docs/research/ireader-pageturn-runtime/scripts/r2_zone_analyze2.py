from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
for name in ['top','bottom','middle']:
    dd=os.path.join(base,'r2zone-'+name+'-frames'); files=sorted(os.listdir(dd)); n=len(files)
    def gray(i): return np.asarray(Image.open(os.path.join(dd,'f%03d.png'%i)).convert('L')).astype(np.float32)
    O=gray(1); blank=[y for y in range(110,1850) if O[y].min()>235]
    print('===',name,'n',n,'oldblank',len(blank))
    for i in range(2,n+1):
        g=gray(i); xs=[]
        for y in blank:
            idx=np.where(g[y]<235)[0]
            if len(idx): xs.append(int(idx[0]))
        if len(xs)<100: continue
        xs=np.array(xs,float); ys=np.array(blank[:len(xs)],float) if len(xs)==len(blank) else None
        b=np.polyfit(np.array(blank[:len(xs)],float),xs,1)[0] if len(xs)==len(blank) else 0
        print('f%02d med=%d n=%d slope=%.4f'%(i,np.median(xs),len(xs),b))