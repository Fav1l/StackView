from PIL import Image
import numpy as np, os
d = r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn2-frames'
def gray(i): return np.asarray(Image.open(os.path.join(d, f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1); N=gray(46)
pts=[l.strip().split(',') for l in open(r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn2-pts.csv') if l.strip()]
print('frame diffs: i, t, dold, dfinal')
for i in range(1,47):
    g=gray(i); print('%2d %.3f %.2f %.2f'%(i,float(pts[i-1][1]), np.abs(g-O).mean(), np.abs(g-N).mean()))
blank=[y for y in range(110,1850) if O[y].min()>235 and N[y].min()>235]
print('blank rows',len(blank))
for i in [34,35,36,37,38,39,40,42,45]:
    g=gray(i); xs=[];ys=[]
    for y in blank:
        row=g[y]; idx=np.where(row<235)[0]
        if len(idx)==0: continue
        xs.append(int(idx[0])); ys.append(y)
    xs=np.array(xs,float); ys=np.array(ys,float)
    if len(xs)<20: print(i,'few',len(xs)); continue
    b,a=np.polyfit(ys,xs,1)
    res=xs-(a+b*ys)
    keep=np.abs(res-np.median(res))<10
    b,a=np.polyfit(ys[keep],xs[keep],1); res=xs-(a+b*ys)
    print('f%03d slope dx/dy=%+.4f angle_from_vertical=%+.2fdeg  x(y=0)=%.1f x(y=1920)=%.1f n=%d medres=%.2f'%(i,b,np.degrees(np.arctan(b)),a,a+b*1920,keep.sum(),np.median(np.abs(res[keep]))))