from rz import *; import pickle,re,zlib,struct,os,random,subprocess,concurrent.futures as cf,collections
lic={}
for b in open('licenses_audio_files_from_mtg_jamendo.txt',encoding='utf8').read().split('\n\n'):
    m=re.match(r'\s*(\d+)\.mp3',b)
    if m: lic[m[1]]=(b.strip().split('\n')[1] if '\n' in b.strip() else '', (re.findall(r'licenses/([a-z\-+]+)/',b) or ['?'])[0])
print(collections.Counter(v[1] for v in lic.values()))
L=pickle.load(open('list.pkl','rb')); F={f[0]:f for f in L}
J='STAR_publication/data/training/mtg-jamendo/'
ok=sorted(f for f in F if f.startswith(J+'audio/mix/') and f.endswith('.flac') and lic.get(re.search(r'/(\d+)_mix',f)[1],('','?'))[1] in('by','by-sa'))
print(len(ok)); random.Random(1).shuffle(ok); ok=ok[:int(os.environ.get('N',320))]
def part(n,k):
    _,us,off,cs,ty=F[n]; h=rng(off,off+30); a,b=struct.unpack('<HH',h[26:30]); s=off+30+a+b; d=rng(s,s+min(cs,k)); return d if ty==0 else zlib.decompressobj(-15).decompress(d)
def one(f):
    i=re.search(r'/([^/]+)\.flac',f)[1]; o=f'a/{i}.wav'
    try:
        if not os.path.exists(o):
            open(f'a/{i}.txt','wb').write(part(J+f'annotation/{i}.txt',10**7)); d=part(f,8_000_000); open(f'a/{i}.flac','wb').write(d)
            subprocess.run(['ffmpeg','-v','quiet','-y','-i',f'a/{i}.flac','-ar','48000','-ac','1',o]); os.remove(f'a/{i}.flac')
        return i
    except Exception as e: return f'ERR {i} {e!r}'
with cf.ThreadPoolExecutor(5) as p:
    for n,r in enumerate(p.map(one,ok)):
        if n%20==0 or r.startswith('ERR'): print(n,r,flush=True)
open('used.txt','w').write('\n'.join(sorted(lic[re.match(r'(\d+)',os.path.basename(f))[1]][0]+' ('+lic[re.match(r'(\d+)',os.path.basename(f))[1]][1]+')' for f in ok)))
