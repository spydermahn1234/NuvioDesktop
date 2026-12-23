import sys,torch,numpy as np,onnxruntime as ort; from model import Net
torch.set_num_threads(1)
n=Net(); n.load_state_dict(torch.load(sys.argv[1])); n.eval()
class W(torch.nn.Module):
    def __init__(s): super().__init__(); s.n=n
    def forward(s,spectrogram): return torch.sigmoid(s.n(spectrogram))
x=torch.randn(1,700,128); torch.onnx.export(W(),(x,),sys.argv[2],input_names=['spectrogram'],output_names=['drums'],dynamic_axes={'spectrogram':{0:'batch',1:'time'},'drums':{0:'batch',1:'time'}},opset_version=17,dynamo=False)
n.eval()
s=ort.InferenceSession(sys.argv[2]); import time
for t in (400,1760): y=torch.rand(1,t,128)*6; a=time.time(); o=s.run(None,{'spectrogram':y.numpy()})[0]; print(o.shape,time.time()-a,abs(o-W()(y).detach().numpy()).max())
