from PIL import Image
import numpy as np, os
d = r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-frames'
def gray(i): return np.asarray(Image.open(os.path.join(d, f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1); N=gray(34)
pts=[l.strip().split(',') for l in open(r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-pts.csv') if l.strip()]
t0=float(pts[1][1])
def analyze(i):
    g=gray(i); row=g[1000]
    xs=np.where(row<235)[0]
    if len(xs)==0: return None
    xf=int(xs[0])
    cmx=xf+int(np.argmin(row[xf:min(xf+70,1080)])); cmin=float(row[cmx])
    # find recovery to >=242 within 90 px after crease min: plateau
    rec=np.where(row[cmx:min(cmx+120,1080)]>=242)[0]
    if len(rec)>0:
        ps=cmx+int(rec[0]);
        # shadow start = first x > ps with row<240 (sustained 3)
        ss=None
        for x in range(ps,1077):
            if row[x]<240 and row[x+1]<240 and row[x+2]<240: ss=x; break
        pw=None if ss is None else ss-ps
        if ss is None: ss=ps
    else:
        ps=None; ss=cmx+1; pw=None
    sm=ss+int(np.argmin(row[ss:1080])); smin=float(row[sm])
    xe=sm
    while xe<1079 and row[xe]<243: xe+=1
    return dict(xf=xf,cmin=cmin,ps=ps,ss=ss,pw=pw,sw=(1079-ss if xe>=1079 else xe-ss),smin=smin,sm=sm,xe=xe)
print('i, t_ms, xfold, crease_min, plateau_w, shadow_start, shadow_w, shadow_min, shadow_min_x, shadow_end')
for i in range(2,34):
    a=analyze(i)
    if a is None: print(i,'done'); continue
    print('%2d %6.1f %4d %5.0f %5s %5s %4s %5.0f %4d %4s'%(i,(float(pts[i-1][1])-t0)*1000,a['xf'],a['cmin'],str(a.get('pw')),str(a.get('ss')),str(a.get('sw')),a['smin'],a['sm'],str(a.get('xe'))))
# blank rows in both refs
blank=[y for y in range(110,1850) if O[y].min()>235 and N[y].min()>235]
print('blank rows:',len(blank), blank[:30], blank[-10:])
for i in [6,12,18,24,28,31]:
    g=gray(i); xs=[];ys=[]
    for y in blank:
        row=g[y]; idx=np.where(row<235)[0]
        if len(idx)==0: continue
        # ensure xf is the left-most crease: values before it should be withing 244; just accept
        xs.append(int(idx[0])); ys.append(y)
    xs=np.array(xs,float); ys=np.array(ys,float)
    if len(xs)<5: print('f',i,'few',len(xs)); continue
    # robust: linear fit, report outliers
    b,a=np.polyfit(ys,xs,1)
    res=xs-(a+b*ys)
    for _ in range(3):
        keep=np.abs(res-np.median(res))<8
        if keep.sum()<5: break
        b,a=np.polyfit(ys[keep],xs[keep],1); res=xs-(a+b*ys)
    print('f%02d slope dx/dy=%+.4f (angle %+.2f deg from vertical), x@y0=%.1f, x@y1920=%.1f, n=%d, maxres=%.1f'%(i,b,np.degrees(np.arctan(b)),a,a+b*1920,len(xs),np.abs(res-np.median(res)).max()))
    print('   samples', ', '.join('y%d:%d'%(ys[j],int(xs[j])) for j in [0,len(xs)//4,len(xs)//2,3*len(xs)//4,len(xs)-1]))