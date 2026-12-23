import numpy as np,glob,sys,os
A='/tmp/MDBDrums/MDB Drums/annotations/'
names=sorted(os.path.basename(f)[:-6] for f in glob.glob('/tmp/bt/*.logit'))
def ref(n):
    b=np.loadtxt(A+f'beats/MusicDelta_{n}_MIX.beats'); c=[l.split() for l in open(A+f'class/MusicDelta_{n}_class.txt') if l.strip()]
    g=lambda *k: np.array(sorted(float(t) for t,q in c if q in k))
    return b,{'K':g('KD'),'S':g('SD'),'H':g('HH','CY')}
def F(r,e,w=.07):
    r=list(r);i=j=h=0; e=list(e)
    while i<len(r) and j<len(e):
        d=e[j]-r[i]
        if abs(d)<=w: h+=1;i+=1;j+=1
        elif d<0: j+=1
        else: i+=1
    return h,len(r),len(e)
f1=lambda h,r,e: 2*h/max(1,r+e)
def grid(n,ext='grid'):
    g=np.loadtxt(f'{n}.{ext}'); return g[:,0]/1000,g[:,1].astype(int)
def steps(t): # step times 16ths
    s=np.concatenate([np.linspace(t[i],t[i+1],4,endpoint=False) for i in range(len(t)-1)]); L=np.repeat(np.diff(t)/4,4); return s,L
def lit(hits,s,L): # any hit within half step
    r=np.zeros(len(s),bool)
    for h in hits:
        k=np.searchsorted(s+L/2,h); 
        if k<len(s) and h>=s[k]-L[k]/2: r[k]=1
    return r
def drums(n,bits): 
    fr=(np.arange(len(bits))+.5)*.025; return {k:fr[(bits&b)>0] for k,b in zip('KSH',BITS)}
BITS=(1,2,4)
if __name__=='__main__':
    ext=sys.argv[1] if len(sys.argv)>1 else 'on'
    T={k:np.zeros(3) for k in 'KSHBD'}
    for n in names:
        b,c=ref(n); t,p=grid(n); row=[f'{n:12}',f'ref {60/np.median(np.diff(b[:,0])):5.0f}  got {60/np.median(np.diff(t)):5.0f}']
        x=F(b[:,0],t[(t>b[0,0]-.1)&(t<b[-1,0]+.1)]);T['B']+=x;row.append('beat %.2f'%f1(*x))
        d=t[p==0]; x=F(b[b[:,1]==1,0],d[(d>b[0,0]-.1)&(d<b[-1,0]+.1)]);T['D']+=x;row.append('down %.2f'%f1(*x))
        s,L=steps(t); e=drums(n,np.fromfile(f'{n}.{ext}',np.uint8))
        for k in 'KSH':
            a=lit(c[k],s,L); q=lit(e[k],s,L); x=((a&q).sum(),a.sum(),q.sum()); T[k]+=x; row.append('%s %.2f (P%.2f R%.2f)'%(k,f1(*x),x[0]/max(1,x[2]),x[0]/max(1,x[1])))
        print('  '.join(row))
    print('ALL','  '.join('%s %.3f (P%.2f R%.2f)'%(k,f1(*v),v[0]/v[2],v[0]/v[1]) for k,v in T.items()))
