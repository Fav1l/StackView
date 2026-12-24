import sys, glob
from PIL import Image, ImageDraw
srcdir, out = sys.argv[1], sys.argv[2]
files = sorted(glob.glob(srcdir + r'\f*.png'))
tw, th = 180, 320
cols = 8; rows=(len(files)+cols-1)//cols
sheet = Image.new('RGB',(cols*tw, rows*th),'white')
for i,f in enumerate(files):
    im=Image.open(f).convert('RGB').resize((tw,th))
    d=ImageDraw.Draw(im); d.rectangle([0,0,56,18], fill='black'); d.text((2,2), f'f{i+1:03d}', fill='white')
    sheet.paste(im,((i%cols)*tw,(i//cols)*th))
sheet.save(out)
print('ok', len(files))