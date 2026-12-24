from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'turn1-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1)
def corr(a,b):
    a=a.ravel(); b=b.ravel();
    return float(np.corrcoef(a,b)[0,1])
for i,x0,x1,xf in [(12,540,800,515),(18,285,600,258),(24,55,450,25)]:
    g=gray(i); ya,yb=140,1300
    reg=g[ya:yb,x0:x1]
    print('frame',i,'region x',x0,x1)
    print('  corr with old same coords           ', round(corr(reg,O[ya:yb,x0:x1]),3))
    print('  corr with old flipped about centre  ', round(corr(reg,np.fliplr(O)[ya:yb,x0:x1]),3))
    # candidate: old crop [0:x1-x0] flipped about local window -> reflect about window centre
    # simply search horizontal shift of fliplr(O): match region to flip(Old)[shift : shift+width]
    FO=np.fliplr(O); best=(0,0)
    for sh in range(-400,401):
        sx0=x0+sh; sx1=x1+sh
        if sx0<0 or sx1>1080: continue
        c=corr(reg,FO[ya:yb,sx0:sx1])
        if c>best[0]: best=(c,sh)
    print('  best correlate of fliplr(O) with shift', best[1], 'corr', round(best[0],3))
    # print candidate mapping: for flipped-about-centre, ghost x maps to 1080-x
# also vertical flip? try rot180 etc for f018
for i,x0,x1 in [(18,285,600)]:
    g=gray(i); ya,yb=140,1300; reg=g[ya:yb,x0:x1]
    for name,arr in [('fliplr',np.fliplr(O)),('flipud',np.flipud(O)),('rot180',np.rot90(O,2))]:
        print(i,name,round(corr(reg,arr[ya:yb,x0:x1]),3))