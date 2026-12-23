import torch,numpy as np,glob,random,time,sys,os,torch.nn.functional as F
from model import Net; import mdb
torch.set_num_threads(2); random.seed(0); torch.manual_seed(0)
T=384; EP=int(sys.argv[1]); BS=16; name=sys.argv[2]
def load(fs): return [(lambda z:(z['m'],z['y']))(np.load(f)) for f in fs]
fs=sorted(glob.glob('a/*.npz')); random.shuffle(fs); val=load(fs[:30]); tr=load(fs[30:]); print(len(tr),flush=True)
net=Net(); 
if len(sys.argv)>3: net.load_state_dict(torch.load(sys.argv[3]))
print(sum(p.numel() for p in net.parameters()))
opt=torch.optim.AdamW(net.parameters(),3e-3,weight_decay=1e-3); per=4; steps=EP*len(tr)*per//BS; sch=torch.optim.lr_scheduler.OneCycleLR(opt,3e-3,total_steps=steps+1,pct_start=.15)
import copy
ema=copy.deepcopy(net); raw=net
ker=torch.tensor([.5,1,.5])[None,None]
def tgt(y): 
    b,t,c=y.shape; return F.conv1d(y.permute(0,2,1).reshape(b*c,1,t),ker,padding=1).clamp(max=1).reshape(b,c,t).transpose(1,2)
fr=np.linspace(-1,1,128)
def crop(d):
    m,y=d; i=random.randint(0,max(0,len(m)-T)); a=m[i:i+T].astype(np.float32); b=y[i:i+T].astype(np.float32)
    if len(a)<T: a=np.pad(a,((0,T-len(a)),(0,0))); b=np.pad(b,((0,T-len(b)),(0,0)))
    a=a+random.uniform(-1,.5)+random.uniform(-.6,.6)*fr+random.uniform(-.4,.4)*np.cos(fr*random.uniform(1,5)+random.uniform(0,6)); a=np.maximum(a,0)
    if random.random()<.3: w=random.randint(2,14); j=random.randint(0,127-w); a[:,j:j+w]=a.mean()
    s=random.random()
    if s<.4: # small pitch/time-free band shift
        q=random.randint(-3,3); a=np.roll(a,q,1)
    return a,b
def evalall():
    net=ema; net.eval()
    with torch.no_grad():
        r={n:torch.sigmoid(net(torch.tensor(mdb.M[n]['m'][None])))[0].numpy() for n in mdb.M}
        h=np.zeros((3,3))
        for m,y in val:
            p=torch.sigmoid(net(torch.tensor(m[None].astype(np.float32))))[0].numpy()
            pk=(p>.45)&(p>=np.pad(p,((1,1),(0,0)))[2:])&(p>np.pad(p,((1,1),(0,0)))[:-2])
            for k in range(3):
                a=np.where(y[:,k])[0]; e=np.where(pk[:,k])[0]; hit=sum(np.abs(e-i).min()<=2 for i in a) if len(e) else 0; h[k]+=(hit,len(a),len(e))
    return mdb.score(r),[round(2*x[0]/(x[1]+x[2]),3) for x in h]
t0=time.time(); st=0; run=0; pw=torch.tensor([2.,3.,1.5])
while st<steps:
    B=[crop(random.choice(tr)) for _ in range(BS)]; x=torch.tensor(np.stack([b[0] for b in B]),dtype=torch.float32); y=tgt(torch.tensor(np.stack([b[1] for b in B])))
    l=F.binary_cross_entropy_with_logits(net(x),y,pos_weight=pw); opt.zero_grad(); l.backward(); torch.nn.utils.clip_grad_norm_(net.parameters(),1); opt.step(); sch.step(); st+=1;
    with torch.no_grad():
        d=min(.995,(1+st)/(10+st))
        for a,b in zip(ema.state_dict().values(),net.state_dict().values()): a.mul_(d).add_(b*(1-d)) if a.dtype.is_floating_point else a.copy_(b)
    run+=l.item()
    if st==20: print('s/step',(time.time()-t0)/20,'steps',steps,flush=True)
    if st%300==0 or st==steps: s,v=evalall(); print(st,round(run/300,4),'val',v,'MDB all',s[:3],'pop',s[3:],int(time.time()-t0),flush=True); run=0; torch.save(ema.state_dict(),name)
