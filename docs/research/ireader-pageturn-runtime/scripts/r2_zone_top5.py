from PIL import Image
import numpy as np, os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
d=os.path.join(base,'r2zone-top-frames')
def gray(i): return np.asarray(Image.open(os.path.join(d,'f%03d.png'%i)).convert('L')).astype(np.float32)
g=gray(10)
for y in range(100,1850,100):
    row=g[y]; print(y,'argmin',int(np.argmin(row)),'min',int(row.min()),'luma@x500',int(row[500]),'@600',int(row[600]),'@800',int(row[800]))
print('column darkness avg rows'); print([ (x,int(g[200:1700,x].mean())) for x in range(500,800,25)])