from PIL import Image
import os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
out=os.path.join(base,'crops'); os.makedirs(out,exist_ok=True)
specs=[('turn1-frames/f012.png','turn1-f012-fold.png',(440,130,860,560)),
('turn1-frames/f018.png','turn1-f018-fold.png',(240,130,700,560)),
('turn1-frames/f024.png','turn1-f024-fold.png',(0,130,560,560)),
('turn2-frames/f035.png','turn2-f035-corner.png',(220,780,840,1500)),
('turn3-frames/f028.png','turn3-f028-topcorner.png',(300,20,860,640)),
('turn1-frames/f012.png','turn1-f012-band-profile.png',(480,930,840,1070)),
('turn1-frames/f024.png','turn1-f024-band-profile.png',(0,930,600,1070))]
for src, dst, box in specs:
    im=Image.open(os.path.join(base,src)).convert('RGB').crop(box)
    im.save(os.path.join(out,dst)); print(dst, im.size)