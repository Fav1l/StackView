import numpy as np
def xcorr(a,b):
    H=a.shape[0]+b.shape[0]-1; W=a.shape[1]+b.shape[1]-1
    A=np.fft.rfft2(a,s=(H,W)); B=np.fft.rfft2(b[::-1,::-1],s=(H,W))
    return np.fft.irfft2(A*B,s=(H,W))
a=np.zeros((50,50)); a[20,30]=1
b=np.zeros((50,50)); b[20,10]=1
c=xcorr(a,b); dy,dx=np.unravel_index(c.argmax(), c.shape)
print('argmax',dy,dx,' => dx == a_x - b_x?',30-10,' or b_x-a_x?',10-30)