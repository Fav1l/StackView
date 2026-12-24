from PIL import Image, ImageDraw
import glob, os
files = sorted(glob.glob(r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-frames\f*.png'))
print(len(files))
thumbs = []
for i,f in enumerate(files):
    im = Image.open(f).convert('RGB').resize((216,384))
    d = ImageDraw.Draw(im); d.rectangle([0,0,70,24], fill='black'); d.text((4,4), f'f{i+1:03d}', fill='white')
    thumbs.append(im)
cols=6; rows=(len(thumbs)+cols-1)//cols
sheet = Image.new('RGB',(cols*216, rows*384),'white')
for i,im in enumerate(thumbs): sheet.paste(im,((i%cols)*216,(i//cols)*384))
sheet.save(r'E:\MangaStack\docs\research\ireader-pageturn-runtime\turn1-contact.png')
print('saved')