from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'r2zone-top-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,'f%03d.png'%i)).convert('L')).astype(np.float32)
O=gray(1)
for i in [6,8,10,12,16,20]:
    g=gray(i); xs=[]; ys=[]
    for y in range(120,1800,20):
        row=np.abs(g[y]-O[y]).astype(np.float32); k=25; cs=np.convolve(row,np.ones(k)/k,'same')
        cand=np.where(cs>12)[0]
        if len(cand): xs.append(int(cand[0])); ys.append(y)
    if len(xs)>10:
        xs=np.array(xs,float); ys=np.array(ys,float); b=np.polyfit(ys,xs,1)[0]
        res=xs-np.polyval(np.polyfit(ys,xs,1),ys)
        print(i,'n',len(xs),'med',int(np.median(xs)),'slope %.4f'%b,'maxres %.0f'%np.abs(res).max(),'samples',[(int(y),int(x)) for x,y in list(zip(xs,ys))[::max(1,len(xs)//8)]])