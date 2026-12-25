# Reference made with hindsight: finds the hits in each recording from the full file, sharing no code with the app.
import numpy as np,glob,json,os
from scipy.ndimage import maximum_filter1d,minimum_filter1d,uniform_filter1d,percentile_filter
from scipy.signal import butter,sosfiltfilt,find_peaks
SR=48000
def env(x,lo,hi):  # zero-phase band envelope at 1 kHz
    s=butter(4,[lo,hi],'band',fs=SR,output='sos'); y=sosfiltfilt(s,x); n=len(y)//48; e=(y[:n*48]**2).reshape(n,48).mean(1); return 10*np.log10(uniform_filter1d(e,28 if lo<200 else 6)+1e-10)
def hits(e,rise,win,below):
    d=e-np.roll(minimum_filter1d(e,win),win//2-win//2); lowest=np.array(minimum_filter1d(e,2*win+1,origin=win)) ; r=e-lowest; loud=maximum_filter1d(e,8000)
    p,_=find_peaks(np.where((r>rise)&(e>loud-below),r,0),height=rise,distance=110)
    out=[]
    for k in p:  # onset = where it passes halfway up
        a=max(0,k-win); seg=e[a:k+1]; m=a+int(np.argmin(seg)); half=(e[m]+e[k])/2; j=m+int(np.argmax(e[m:k+1]>=half)); out.append((j/1000,float(r[k]),float(e[k]-loud[k])))
    return out
R={}
for f in sorted(glob.glob('music/*.f32')):
    x=np.fromfile(f,np.float32); g=os.path.basename(f)[:-4]
    if len(x)<40*SR: x=np.tile(x,int(np.ceil(45*SR/len(x)))); x.tofile(f)
    x=x.astype(float); x/=max(1e-6,np.abs(x).max())
    low=env(x,35,130); mid=env(x,250,5000); top=env(x,6000,14000)
    strong=hits(low,9,90,9); anyl=hits(low,5,90,20); m=hits(mid,5,60,18); t=hits(top,6,50,18)
    # section view: 1 s loudness of bass and all
    full=10*np.log10(uniform_filter1d((x**2)[:len(x)//48*48].reshape(-1,48).mean(1),1000)+1e-9)[::500]; lows=10*np.log10(uniform_filter1d(10**(low/10),1000)+1e-9)[::500]
    R[g]=dict(len=len(x)/SR,strong=[h[0] for h in strong],low=[h[0] for h in anyl],mid=[h[0] for h in m],top=[h[0] for h in t],full=np.round(full,1).tolist(),bass=np.round(lows,1).tolist())
    print(f'{g:18} {len(x)/SR:5.0f}s strong bass hits {len(strong):4} all low {len(anyl):4} mid {len(m):4} top {len(t):4}')
json.dump(R,open('ref.json','w'))
