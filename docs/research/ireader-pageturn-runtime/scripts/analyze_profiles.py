from PIL import Image
import numpy as np, os
d = r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-frames'
def gray(i): return np.asarray(Image.open(os.path.join(d, f'f{i:03d}.png')).convert('L')).astype(np.float32)
O = gray(1); N = gray(34)
pts = [l.strip().split(',') for l in open(r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-pts.csv') if l.strip()]
t0 = float(pts[1][1])
print('n, t_rel_ms, x_fold, x_shadow_start, x_min, x_end, minval, depth, plateau_w, shadow_w')
for i in range(1,35):
    g = gray(i); row = g[1000]
    idx = np.where(row < 235)[0]
    if len(idx)==0:
        print(i, round((float(pts[i-1][1])-t0)*1000,1), 'no-fold'); continue
    xf = int(idx[0])
    # shadow start: after xf, first run of >=15 consecutive px < 240 (skip edge dip)
    xs = None
    for x in range(xf+5, 1080-15):
        if np.all(row[x:x+15] < 239): xs=x; break
    if xs is None: xs=xf
    seg = row[xs:]
    xm = xs + int(np.argmin(seg)); mn = float(seg.min())
    xe = xm
    while xe < 1079 and row[xe] < 240: xe += 1
    print('%2d, %6.1f, %4d, %4d, %4d, %4d, %5.1f, %5.1f, %4d, %4d' % (i, (float(pts[i-1][1])-t0)*1000, xf, xs, xm, xe, mn, 244-mn, xs-xf, xe-xs))