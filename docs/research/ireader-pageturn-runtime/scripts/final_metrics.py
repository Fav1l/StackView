from PIL import Image, ImageDraw, ImageFont
import numpy as np, os, csv, math
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
def F(sz=18):
    try: return ImageFont.truetype(r'C:\Windows\Fonts\arial.ttf', sz)
    except: return ImageFont.load_default()
# ---------- turn1 metrics csv ----------
d=os.path.join(base,'turn1-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
pts=[l.strip().split(',') for l in open(os.path.join(base,'turn1-pts.csv')) if l.strip()]
t0=float(pts[1][1])
rows=[]
for i in range(2,33):
    g=gray(i); row=g[1000]
    idx=np.where(row<235)[0]
    if len(idx)==0: rows.append([i, round((float(pts[i-1][1])-t0)*1000,1), 'done']); continue
    xf=int(idx[0])
    cmx=xf+int(np.argmin(row[xf:min(xf+70,1080)])); cmin=float(row[cmx])
    rec=np.where(row[cmx:min(cmx+120,1080)]>=242)[0]
    if len(rec)>0:
        ps=cmx+int(rec[0]); ss=None
        for x in range(ps,1077):
            if row[x]<240 and row[x+1]<240 and row[x+2]<240: ss=x; break
        pw=(ss-ps) if ss is not None else None
        if ss is None: ss=ps
    else: ps=None; ss=cmx+1; pw=None
    sm=ss+int(np.argmin(row[ss:1080])); smin=float(row[sm]); xe=sm
    while xe<1079 and row[xe]<243: xe+=1
    rows.append([i, round((float(pts[i-1][1])-t0)*1000,1), xf, int(cmin), pw, ss, xe-ss, int(smin), sm, xe])
with open(os.path.join(base,'fold-track-turn1.csv'),'w',newline='') as f:
    w=csv.writer(f); w.writerow(['frame','t_ms','x_fold','crease_min','plateau_w','shadow_start','shadow_w','shadow_min','shadow_min_x','shadow_end']); w.writerows(rows)
for r in rows: print(r)
