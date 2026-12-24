import subprocess, io, time, csv, os
from PIL import Image
import numpy as np
ADB=r'E:\tools\android-sdk\platform-tools\adb.exe'
SER=['-s','127.0.0.1:16384']
OUT=r'E:\MangaStack\docs\research\ireader-pageturn-runtime\r2-threshold.csv'
def shot():
    raw=subprocess.run([ADB]+SER+['exec-out','screencap','-p'],capture_output=True,timeout=30).stdout
    return Image.open(io.BytesIO(raw)).convert('L')
def test(e, dur, sy=1200, sx=1000):
    b=shot()
    subprocess.run([ADB]+SER+['shell','input','swipe',str(sx),str(sy),str(e),str(sy),str(dur)],timeout=30)
    time.sleep(1.0)
    a=shot()
    d=float(np.mean(np.abs(np.asarray(a,dtype=np.float32)-np.asarray(b,dtype=np.float32))))
    res='COMPLETE' if d>2 else 'CANCEL'
    print('end=%d dur=%d -> %s (mean|diff|=%.2f)'%(e,dur,res,d),flush=True)
    with open(OUT,'a',newline='') as f: csv.writer(f).writerow([int(time.time()),e,dur,'complete' if res=='COMPLETE' else 'cancel',round(d,2)])
    return res
if not os.path.exists(OUT):
    with open(OUT,'w',newline='') as f: csv.writer(f).writerow(['epoch','end_x','duration_ms','result','mean_abs_diff'])
cands=[200,300,400,500,600,700,800]
lo=0; hi=len(cands)-1
r=test(cands[4],400)
if r=='COMPLETE': hi=4
else: lo=4
while hi-lo>1:
    mid=(lo+hi)//2
    r=test(cands[mid],400)
    if r=='COMPLETE': hi=mid
    else: lo=mid
print('BOUNDARY between endpoint %d (cancel) and %d (complete); dx=%d..%d'%(cands[lo],cands[hi],1000-cands[lo],1000-cands[hi]))
print('boundary_ratio=%.3f .. %.3f of W'%((1000-cands[lo])/1080,(1000-cands[hi])/1080))
print('verify around:', test(cands[lo],400), test(cands[hi],400))