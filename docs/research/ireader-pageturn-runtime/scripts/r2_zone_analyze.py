from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
for name in ['top','bottom','middle']:
    d=os.path.join(base,'r2zone-'+name+'-frames')
    files=sorted(os.listdir(d)); n=len(files)
    def gray(i): return np.asarray(Image.open(os.path.join(d,'f%03d.png'%i)).convert('L')).astype(np.float32)
    O=gray(1); N=gray(n)
    ds=[float(np.abs(gray(i)-O).mean()) for i in range(1,n+1)]
    mi=int(np.argmax(ds))+1
    print('===',name,'n',n,'firstdiff',next((i+1 for i,x in enumerate(ds) if x>1),None),'maxdiff_frame',mi,'max',round(max(ds),1))
    print('ds', ' '.join('%d:%.1f'%(i+1,ds[i]) for i in range(n)))
    g=gray(mi); blank=[y for y in range(110,1850) if O[y].min()>235 and N[y].min()>235]
    pts=[]
    for y in blank:
        idx=np.where(g[y]<235)[0]
        if len(idx): pts.append((y,int(idx[0])))
    ys=np.array([p[0] for p in pts]); xs=np.array([p[1] for p in pts],float)
    if len(xs)>20:
        b,a=np.polyfit(ys,xs,1); res=xs-(a+b*ys)
        print('blank',len(xs),'lin slope %.4f angle %.1f max|res| %.0f'%(b,np.degrees(np.arctan(b)),np.abs(res).max()))
        print('samples:', ', '.join('y%d:%d'%(ys[j],int(xs[j])) for j in range(0,len(ys),max(1,len(ys)//12))))
    # per-row span presence
    print('x@1000', int(np.where(g[1000]<235)[0][0]) if (g[1000]<235).any() else None)