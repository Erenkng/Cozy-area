# SADIE (York Üniversitesi, Apache 2.0) KEMAR ölçümünden 400 yönlük küçük tablo: en az fazlı 96 örnek ve varış süresi.
import soundfile as sf, numpy as np, glob, re, struct
D='ra/x/resonance-audio-master/third_party/SADIE_hrtf_database/WAV/Subject_002/DFC/48K_24bit/'
P={}
for f in glob.glob(D+'*.wav'):
    m=re.search(r'azi_([\d.,-]+)_ele_([\d.,-]+)_DFC',f); P[(float(m[1].replace(',','.'))%360,float(m[2].replace(',','.')))]=f
K=np.array(list(P)); 
def vec(az,el): a,e=np.radians(az),np.radians(el); return np.stack([-np.sin(a)*np.cos(e),np.cos(a)*np.cos(e),np.sin(e)],-1)   # x sağa, y öne, z yukarı; az solda artar
V=vec(K[:,0],K[:,1]); X=[sf.read(P[tuple(k)])[0] for k in K]
N=1024; fs=48000; f=np.fft.rfftfreq(N,1/fs)
def mag(x): return np.abs(np.fft.rfft(x,N))
def arrive(x):
    u=np.fft.irfft(np.concatenate([np.fft.rfft(x,512),np.zeros(256*15)]),512*16); a=np.abs(u); i=np.argmax(a>0.2*a.max()); return i/16
M=np.array([[mag(x[:,c]) for c in (0,1)] for x in X]); T=np.array([[arrive(x[:,c]) for c in (0,1)] for x in X])
# dağınık alan ortalaması 1: alan ağırlığı
n=20000; g=(np.arange(n)+.5)/n*2-1; t=np.arange(n)*2.399963229728653; S=np.stack([np.sqrt(1-g*g)*np.cos(t),np.sqrt(1-g*g)*np.sin(t),g],-1)
near=np.concatenate([np.argmax(S[i:i+2000]@V.T,1) for i in range(0,n,2000)]); w=np.bincount(near,minlength=len(K))/n
mean=np.sqrt((w[:,None,None]*M**2).sum(0).mean(0)); print('dagınık ort dB',[round(20*np.log10(mean[np.argmin(abs(f-h))]),1) for h in (60,125,500,2000,8000,14000)])
def smooth(m,o=1/4):
    out=np.empty_like(m); p=m**2; c=np.concatenate([[0],np.cumsum(p)])
    for i,h in enumerate(f):
        a=np.searchsorted(f,h*2**(-o/2)); b=np.searchsorted(f,h*2**(o/2),'right'); out[i]=np.sqrt((c[b]-c[a])/max(1,b-a))
    return out
sm=smooth(mean,1)
c0=T[[i for i,k in enumerate(K) if k[1]==90]].mean(); print('merkez',c0)
Q=400; g=1-2*(np.arange(Q)+.5)/Q; t=np.arange(Q)*2.399963229728653; Y=np.stack([np.sqrt(1-g*g)*np.cos(t),np.sqrt(1-g*g)*np.sin(t),g],-1)
def minphase(m):
    l=np.log(np.maximum(m,1e-4)); full=np.concatenate([l,l[-2:0:-1]]); c=np.fft.ifft(full).real; h=np.zeros(N); h[0]=1; h[1:N//2]=2; h[N//2]=1; return np.fft.ifft(np.exp(np.fft.fft(c*h))).real
def ear(v,c):  # yönün üç komşusu, uzaklıkla ağırlıklı
    d=V@v; i=np.argsort(-d)[:3]; a=np.arccos(np.clip(d[i],-1,1))+0.01; ww=1/a**2; ww/=ww.sum()
    return np.exp((ww[:,None]*np.log(M[i,c]+1e-6)).sum(0)), (ww*T[i,c]).sum()
H=[];tau=[]
for v in Y:
    a,ta=ear(v,0); b,tb=ear(v*[-1,1,1],1)
    m=smooth(np.sqrt(a*b)/sm); m[0]=m[1]; low=f<120; m[low]=m[np.argmin(abs(f-120))]
    x=minphase(m)[:96]; x=x*np.concatenate([np.ones(64),0.5+0.5*np.cos(np.pi*np.arange(32)/32)]); H.append(x); tau.append(((ta+tb)/2-c0)/fs)
H=np.array(H);tau=np.array(tau); print('tepe',abs(H).max(),'tau us',tau.min()*1e6,tau.max()*1e6)
for name,v in dict(sol=[-1,0,0],sag=[1,0,0],on=[0,1,0],arka=[0,-1,0],ust=[0,0,1]).items():
    i=np.argmax(Y@np.array(v,float)); F=20*np.log10(np.abs(np.fft.rfft(H[i],1024))); print(name,round(tau[i]*1e6),[round(F[np.argmin(abs(f-h))],1) for h in (100,500,1000,2000,4000,8000,12000,16000)])
s=abs(H).max()/32000
open('bas.bin','wb').write(b'BAS1'+struct.pack('>hhf',Q,96,s)+b''.join(struct.pack('>f',t)+np.round(h/s).astype('>i2').tobytes() for t,h in zip(tau,H)))
import os; print(os.path.getsize('bas.bin'))
