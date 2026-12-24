from PIL import Image
import os
base=r'E:\MangaStack\docs\research\ireader-pageturn-runtime'
im=Image.open(os.path.join(base,'turn1-frames','f018.png')).convert('RGB')
c=im.crop((270,130,620,400)).resize((700,540)); c.save(os.path.join(base,'crops','ghost-zoom-f018.png'))
im1=Image.open(os.path.join(base,'turn1-frames','f001.png')).convert('RGB')
im1.crop((270,130,620,400)).resize((700,540)).save(os.path.join(base,'crops','oldpage-same-region-f001.png'))
print('ok')