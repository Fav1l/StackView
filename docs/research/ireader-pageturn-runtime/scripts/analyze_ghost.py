from PIL import Image
import numpy as np, os, csv
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'turn1-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1); N=gray(34)
# plateau measurements from the prior band table (hard-coded boundaries measured at y=1000)
bands={7:(751,783),8:(713,742),9:(679,706),10:(630,666),11:(590,626),12:(540,589),13:(508,552),14:(470,512),15:(423,473),16:(384,448),17:(342,428),18:(280,406),19:(238,384),20:(194,364),21:(150,340),22:(104,318),23:(70,313),24:(48,290)}
print('frame, t_ms, plateau_x0, plateau_x1, ghost_min, opacity=(244-min)/(244-54)')
pts=[l.strip().split(',') for l in open(os.path.join(base,'turn1-pts.csv')) if l.strip()]
t0=float(pts[1][1])
for i,(p0,p1) in bands.items():
    g=gray(i); reg=g[:,p0:p1]
    mn=float(reg.min()); op=(244-mn)/(244-54)
    print('%2d %.1f %d %d %.0f %.2f'%(i,(float(pts[i-1][1])-t0)*1000,p0,p1,mn,op))
# normalized shadow profile for f018 and f024 at y=1000
for i,ss,xe in [(12,589,796),(18,406,664),(24,280,548)]:
    row=gray(i)[1000]
    xs=list(range(ss,xe+1,8)); vals=[int(round(row[x])) for x in xs]
    print('PROFILE f%02d'%i, 'ss',ss,'xe',xe,'n',len(xs)); print(','.join(map(str,vals)))
# write data csv for report
with open(os.path.join(base,'band-profiles.csv'),'w',newline='') as f:
    w=csv.writer(f); w.writerow(['frame','t_ms','x','luma_y1000'])
    for i in [12,18,24]:
        row=gray(i)[1000]
        for x in range(0,1080,4): w.writerow([i, round((float(pts[i-1][1])-t0)*1000,1), x, int(row[x])])
# turn2 f035 contour csv
d2=os.path.join(base,'turn2-frames'); O2=np.asarray(Image.open(os.path.join(d2,'f001.png')).convert('L')).astype(np.float32); N2=np.asarray(Image.open(os.path.join(d2,'f046.png')).convert('L')).astype(np.float32)
blank=[y for y in range(110,1850) if O2[y].min()>235 and N2[y].min()>235]
g=np.asarray(Image.open(os.path.join(d2,'f035.png')).convert('L')).astype(np.float32)
rows=[]
for y in blank:
    idx=np.where(g[y]<235)[0]
    if len(idx): rows.append([y,int(idx[0])])
with open(os.path.join(base,'crease-contour-turn2-f035.csv'),'w',newline='') as f:
    w=csv.writer(f); w.writerow(['y','x_crease']); w.writerows(rows)
print('contour rows',len(rows), rows[::60][:20])