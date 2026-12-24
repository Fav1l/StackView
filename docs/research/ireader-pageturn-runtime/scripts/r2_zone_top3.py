from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'r2zone-top-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,'f%03d.png'%i)).convert('L')).astype(np.float32)
O=gray(1)
for i in [4,6,8,10,12,16,20,24,28,30]:
    g=gray(i); dabs=np.abs(g-O); xs=[]; ys=[]
    for y in range(120,1800,10):
        idx=np.where(dabs[y,:1030]>30)[0]
        if len(idx): xs.append(int(idx[0])); ys.append(y)
    if len(xs)>20:
        b=np.polyfit(np.array(ys,float),np.array(xs,float),1)[0]
        print(i,'n',len(xs),'xmed',int(np.median(xs)),'slope %.4f'%b,'firstlast',xs[0],xs[-1])
        if i==10: print('  sample',[(ys[j],xs[j]) for j in range(0,len(xs),max(1,len(xs)//10))])