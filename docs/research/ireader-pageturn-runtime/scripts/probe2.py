from PIL import Image
import numpy as np, os
d = r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-frames'
def gray(i): return np.asarray(Image.open(os.path.join(d, f'f{i:03d}.png')).convert('L')).astype(np.int16)
for i,rng in [(2,(960,1080)),(6,(780,990)),(12,(480,840)),(18,(220,680)),(24,(0,620)),(28,(20,330)),(31,(0,120))]:
    row = gray(i)[1000]
    print('== f%03d y=1000 x=%d..%d'%(i,rng[0],rng[1]))
    print(' '.join('%d:%d'%(x,row[x]) for x in range(rng[0],rng[1],4)))