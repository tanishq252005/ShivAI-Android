import sys,os,resource,gc;sys.path.insert(0,'/tmp/names')
import numpy as np
def rss():
    for l in open('/proc/self/status'):
        if l.startswith('VmRSS'):return int(l.split()[1])/1024
def hwm():
    for l in open('/proc/self/status'):
        if l.startswith('VmHWM'):return int(l.split()[1])/1024
from decode import parakeet,shruti,run,pcm,M
import sherpa_onnx
x=pcm('/tmp/ne/clips/c0000.pcm');x=np.concatenate([x]*4)  # ~12 s passage
base=rss();print(f"python+sherpa baseline {base:.0f} MB")
r={}
for name,mk in [("shruti",shruti),("indic",lambda:sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=M+'indic-hi.int8.onnx',tokens=M+'indic-hi-tokens.txt',num_threads=2)),("parakeet",parakeet),("parakeet_beam",lambda:parakeet('modified_beam_search',hot=M+'parakeet-hotwords.txt',score=0.5))]:
    a=rss();rec=mk();b=rss();run(rec,x,open('/tmp/ne/generic.txt').read() if name=="parakeet_beam" else None);c=rss()
    r[name]=rec;print(f"{name:14} load +{b-a:5.0f} MB, after a 12 s decode +{c-a:5.0f} MB  (process {c:.0f} MB, peak {hwm():.0f} MB)")
print("file sizes MB:",{f:round(os.path.getsize(M+f)/1e6) for f in os.listdir(M) if f.endswith('.onnx')})
