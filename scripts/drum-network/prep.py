import numpy as np, scipy.signal as ss, scipy.io.wavfile as wf, onnxruntime as ort, glob, os
R='/home/claude/nuviodesktop/composeApp/src/desktopMain/resources/beat-tracking/'
o=ort.SessionOptions(); o.intra_op_num_threads=2
mel=ort.InferenceSession(R+'mel_spectrogram.onnx',o); net=ort.InferenceSession(R+'beat_this_small.onnx',o)
def logits(x44):
    m=x44.mean(1) if x44.ndim>1 else x44
    y=ss.resample_poly(m,1,2).astype(np.float32)
    s=mel.run(None,{'audio_pcm':y[None]})[0][0]
    n=len(s); b=np.full(n,-1000,np.float32); d=b.copy()
    st=list(range(-6,n-6,1488))
    if n>1488: st[-1]=n-1494
    for a in st[::-1]:
        f,t=max(a,0),min(a+1500,n); pl=max(-a,0); pr=max(0,min(a+1500-n,6))
        c=np.pad(s[f:t],((pl,pr),(0,0)))
        B,D=net.run(['beat','downbeat'],{'spectrogram':c[None]}); B=B.ravel();D=D.ravel()
        for i in range(len(B)-12):
            k=a+6+i
            if 0<=k<n: b[k]=B[6+i]; d[k]=D[6+i]
    return b,d
if __name__=='__main__':
    for f in sorted(glob.glob('/tmp/MDBDrums/MDB Drums/audio/full_mix/*.wav')):
        n=os.path.basename(f).replace('MusicDelta_','').replace('_MIX.wav','')
        sr,x=wf.read(f); x=x.astype(np.float32)/(32768 if x.dtype==np.int16 else 2**31 if x.dtype==np.int32 else 1)
        if x.ndim==1: x=np.stack([x,x],1)
        assert sr==44100
        y=ss.resample_poly(x,160,147,axis=0).astype('<f4'); y.tofile(f'{n}.pcm')
        b,d=logits(x); np.stack([b,d]).astype('<f4').tofile(f'{n}.logit'); print(n,round(len(x)/sr,1),len(b),flush=True)
