from PIL import Image
import numpy as np, os, csv
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'r2tap-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1); N=gray(18)
blank=[y for y in range(110,1850) if O[y].min()>235 and N[y].min()>235]
print('tap blank',len(blank))
pts={int(a):float(b) for a,b in (l.strip().split(',') for l in open(os.path.join(base,'r2tap-pts.csv')) if l.strip())}
t0=pts[1]
out=[]
for i in range(1,19):
    g=gray(i); xs=[]
    for y in blank:
        idx=np.where(g[y]<235)[0]
        if len(idx): xs.append(int(idx[0]))
    mx=float(np.median(xs)) if xs else None
    out.append((i,round((pts[i-1]-t0)*1000,1), mx))
    print(i, round((pts[i-1]-t0)*1000,1), mx)
with open(os.path.join(base,'r2-tap-track.csv'),'w',newline='') as f:
    w=csv.writer(f); w.writerow(['frame','t_ms_rel','x_fold_median']); w.writerows(out)
# easing fits on clean monotonic descending segment after reset (i=8..11 => t rel 84.0..149.5)
seg=[(r[1],r[2]) for r in out if r[2] is not None and r[0] in (8,9,10,11)]
print('seg',seg)
tt=np.array([s[0] for s in seg]); xx=np.array([s[1] for s in seg],float)
u=(tt-tt[0])/(tt[-1]-tt[0]); p=(xx[0]-xx)/(xx[0]-xx[-1])
print('u',u.round(3),'p',p.round(3))
for name, pred in [('linear',u),('smoothstep',3*u*u-2*u**3),('quad_in',u*u),('quad_out',1-(1-u)**2),('cubic_inout',np.where(u<.5,4*u**3,1-(-2*u+2)**3/2))]:
    print(name,'R2',round(1-((p-pred)**2).sum()/((p-p.mean())**2).sum(),3))
# turn1 post-release fit from fold-track csv
rows=list(csv.DictReader(open(os.path.join(base,'fold-track-turn1.csv'))))
seg2=[r for r in rows if int(r['frame']) in (25,26,27,28,29)]
t2=np.array([float(r['t_ms']) for r in seg2]); x2=np.array([float(r['x_fold']) for r in seg2])
u2=(t2-t2[0])/(t2[-1]-t2[0]); p2=(x2[0]-x2)/(x2[0]-x2[-1])
print('turn1 postrelease u',u2.round(3),'p',p2.round(3))
for name,pred in [('linear',u2),('smoothstep',3*u2*u2-2*u2**3),('quad_in',u2*u2),('quad_out',1-(1-u2)**2)]:
    print(name,'R2',round(1-((p2-pred)**2).sum()/((p2-p2.mean())**2).sum(),3))