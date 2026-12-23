import numpy as np,glob,os,sys,scipy.signal as ss,soundfile as sf
sys.path.insert(0,'/tmp/bt'); from prep import mel
C={'BD':0,'SD':1,'CLP':1,'CLAP':1,'SS':1,'CHH':2,'OHH':2,'PHH':2,'HHP':2,'RD':2,'RB':2,'CRC':2,'CC':2,'CHC':2,'SPC':2,'CRD':2,'RDC':2}
def go():
    for f in sorted(glob.glob('a/*.wav')):
        o=f[:-4]+'.npz'
        if os.path.exists(o) or os.path.getsize(f)<1e6: continue
        try: x,sr=sf.read(f,dtype='float32')
        except Exception: continue
        y=ss.resample_poly(x,147,320).astype(np.float32); m=mel.run(None,{'audio_pcm':y[None]})[0][0]
        Y=np.zeros((len(m),3),np.uint8)
        for l in open(f[:-4]+'.txt'):
            t,c,v=l.split(); k=C.get(c); 
            if k is None: continue
            i=round(float(t)*50)
            if i<len(m): Y[i,k]=max(Y[i,k],1)
        np.savez(o,m=m.astype(np.float16),y=Y); os.remove(f)
import time
if __name__=='__main__':
    while True:
        go()
        if not os.popen('pgrep -f dl.py').read().strip(): go(); break
        time.sleep(20)
