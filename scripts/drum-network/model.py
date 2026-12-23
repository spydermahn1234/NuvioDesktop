import torch,torch.nn as nn
class Net(nn.Module):
    def __init__(s,c=16,d=96,drop=.1):
        super().__init__()
        def b(i,o): return nn.Sequential(nn.Conv2d(i,o,3,padding=1,bias=False),nn.BatchNorm2d(o),nn.ReLU())
        s.inp=nn.BatchNorm1d(128)
        s.f=nn.Sequential(b(1,c),nn.MaxPool2d((1,2)),b(c,c),nn.MaxPool2d((1,2)),b(c,c*2),nn.MaxPool2d((1,2)),b(c*2,c*2),nn.MaxPool2d((1,2)))
        s.p=nn.Sequential(nn.Conv1d(c*2*8,d,1),nn.BatchNorm1d(d),nn.ReLU(),nn.Dropout(drop))
        s.t=nn.ModuleList([nn.Sequential(nn.Conv1d(d,d,3,padding=q,dilation=q,groups=d,bias=False),nn.Conv1d(d,d,1,bias=False),nn.BatchNorm1d(d),nn.ReLU(),nn.Dropout(drop)) for q in (1,2,4,8,16,32,1,2,4,8,16,32)])
        s.o=nn.Conv1d(d,3,1)
    def forward(s,x): # b,t,128
        x=s.inp(x.transpose(1,2)).transpose(1,2)
        h=s.f(x[:,None]); b,c,t,f=h.shape; h=s.p(h.permute(0,1,3,2).reshape(b,c*f,t))
        for l in s.t: h=h+l(h)
        return s.o(h).transpose(1,2)
