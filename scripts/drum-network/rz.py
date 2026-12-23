import zipfile,io,urllib.request as u,time
B='https://zenodo.org/api/records/15690078/files/STAR_Drums_full.zip.part-a%s/content'
import json
SZ={f['key'][-1]:f['size'] for f in json.load(u.urlopen('https://zenodo.org/api/records/15690078'))['files'] if 'part-a' in f['key']}
P=[];o=0
for k in 'abcdef': P.append((o,SZ[k],k)); o+=SZ[k]
TOTAL=o
def rng(a,b): # [a,b)
    out=b''
    for s,n,k in P:
        x,y=max(a,s),min(b,s+n)
        if x<y:
            for t in range(6):
                try:
                    r=u.urlopen(u.Request(B%k,headers={'Range':f'bytes={x-s}-{y-s-1}'}),timeout=60)
                    assert r.status==206,r.status
                    d=r.read(); assert len(d)==y-x; out+=d; break
                except Exception as e: err=e; time.sleep(3*(t+1))
            else: raise err
    return out
class RF(io.RawIOBase):
    def __init__(s): s.p=0;s.c=(0,b'')
    def seekable(s): return True
    def readable(s): return True
    def tell(s): return s.p
    def seek(s,o,w=0): s.p=o if w==0 else s.p+o if w==1 else TOTAL+o; return s.p
    def read(s,n=-1):
        if n<0: n=TOTAL-s.p
        a,c=s.c
        if not (a<=s.p and s.p+n<=a+len(c)):
            a=s.p; c=rng(a,min(TOTAL,a+max(n,65536))); s.c=(a,c)
        d=c[s.p-a:s.p-a+n]; s.p+=len(d); return d
