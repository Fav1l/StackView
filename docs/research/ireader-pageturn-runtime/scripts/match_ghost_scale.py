from PIL import Image, ImageFilter
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'turn1-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,f'f{i:03d}.png')).convert('L')).astype(np.float32)
O=gray(1)
oldm=(O<150).astype(np.float32)
def xcorr(a,b):
    H=a.shape[0]+b.shape[0]-1; W=a.shape[1]+b.shape[1]-1
    A=np.fft.rfft2(a,s=(H,W)); B=np.fft.rfft2(b[::-1,::-1],s=(H,W))
    c=np.fft.irfft2(A*B,s=(H,W))
    return c
for i in [18,24]:
    G=gray(i); blur=np.asarray(Image.fromarray(G.astype(np.uint8)).filter(ImageFilter.GaussianBlur(18))).astype(np.float32)
    gm=np.clip(blur-G-10,0,None); gm[:150]=0; gm[1500:]=0; gm[:, :260 if i==18 else 25]=0; gm[:, 650:]=0
    best=None
    for s in [0.4,0.5,0.6,0.7,0.8,0.9,1.0,1.1]:
        F=np.fliplr(oldm).astype(np.float32)
        W2=int(1080*s); H2=int(1920*s)
        F=np.asarray(Image.fromarray((F*255).astype(np.uint8)).resize((W2,H2))).astype(np.float32)/255
        c=xcorr(gm,F)
        # peak normalised by sqrt of energy
        pk=c.argmax(); dy,dx=np.unravel_index(pk,c.shape)
        # mapping: F placed at top-left (dx - (F.shape[1]-1), dy - (F.shape[0]-1))
        x_off=dx-(F.shape[1]-1); y_off=dy-(F.shape[0]-1)
        val=float(c.max())
        print('f%d s=%.1f peak=%.0f off_x=%d off_y=%d'%(i,s,val,x_off,y_off))
        if best is None or val>best[0]: best=(val,s,x_off,y_off)
    print('BEST f%d'%i,best)