import sys,os,numpy as np,scipy.signal as ss,scipy.io.wavfile as wf,pickle
sys.path.insert(0,'/tmp/bt')
_c=os.getcwd(); os.chdir('/tmp/bt'); from ev import *; from prep import mel
def load():
    if os.path.exists('/tmp/bt/mdbmel.pkl'): return pickle.load(open('/tmp/bt/mdbmel.pkl','rb'))
    D={}
    for n in names:
        sr,x=wf.read(f'/tmp/MDBDrums/MDB Drums/audio/full_mix/MusicDelta_{n}_MIX.wav'); x=x.astype(np.float32)/32768; x=x.mean(1) if x.ndim>1 else x
        m=mel.run(None,{'audio_pcm':ss.resample_poly(x,1,2).astype(np.float32)[None]})[0][0]
        t,p=grid(n); s,L=steps(t); _,c=ref(n); D[n]=dict(m=m,s=s,L=L,p=p,t=t,Y=np.stack([lit(c[k],s,L) for k in 'KSH'],1))
    pickle.dump(D,open('/tmp/bt/mdbmel.pkl','wb')); return D
M=load(); os.chdir(_c); POP=[n for n in M if 'Jazz' not in n]
def step(a,s,L): # a: frames x3 prob -> steps x3
    o=np.zeros((len(s),3)); 
    for i in range(len(s)):
        r=min(.06,.45*L[i]); x=max(0,int(np.ceil((s[i]-r)*50))); y=min(len(a),int((s[i]+r)*50)+1)
        if y>x: o[i]=a[x:y].max(0)
    return o
def score(pred,th=(.3,.35,.4,.45,.5,.55,.6)):
    P={n:step(pred[n],M[n]['s'],M[n]['L']) for n in M}; out=[]
    for S in (list(M),POP):
        for k in range(3):
            Z=[n for n in S if M[n]['Y'][:,k].any()]; y=np.concatenate([M[n]['Y'][:,k] for n in Z]); p=np.concatenate([P[n][:,k] for n in Z])
            out.append(max((round(2*(y&(p>t)).sum()/(y.sum()+(p>t).sum()+1e-9),3),t) for t in th))
    return out
