import subprocess, io, time, csv
from PIL import Image
import numpy as np
ADB=r'E:\tools\android-sdk\platform-tools\adb.exe'; SER=['-s','127.0.0.1:16384']
OUT=r'E:\MangaStack\docs\research\ireader-pageturn-runtime\r2-threshold.csv'
def shot():
    raw=subprocess.run([ADB]+SER+['exec-out','screencap','-p'],capture_output=True,timeout=30).stdout
    return Image.open(io.BytesIO(raw)).convert('L')
def test(e,dur,sy=1200,sx=1000):
    b=shot(); subprocess.run([ADB]+SER+['shell','input','swipe',str(sx),str(sy),str(e),str(sy),str(dur)],timeout=30); time.sleep(1.0); a=shot()
    d=float(np.mean(np.abs(np.asarray(a,dtype=np.float32)-np.asarray(b,dtype=np.float32))))
    res='COMPLETE' if d>2 else 'CANCEL'
    print('end=%d dur=%d -> %s diff=%.2f'%(e,dur,res,d),flush=True)
    with open(OUT,'a',newline='') as f: csv.writer(f).writerow([int(time.time()),e,dur,'complete' if res=='COMPLETE' else 'cancel',round(d,2)])
    return res
for e in [850,900,950]: test(e,400)
for d in [150,250,800]: test(800,d)