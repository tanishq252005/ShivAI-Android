# Host simulation of SpeechTeam's model lifecycle in automatic mode. Peak and average RSS.
import sys,glob,json,threading,time;sys.path.insert(0,'/tmp/names')
import numpy as np
from decode import parakeet,shruti,run,pcm,M
import sherpa_onnx
policy=sys.argv[1]
def rss():
    for l in open('/proc/self/status'):
        if l.startswith('VmRSS'):return int(l.split()[1])/1024
samples=[];stop=False
def watch():
    while not stop:samples.append(rss());time.sleep(0.05)
t=threading.Thread(target=watch);t.start()
start=rss()
rows=json.load(open('/tmp/ne/labels.json'))
en=[r['id'] for r in rows if r['lang']=='en'][:12];hi=[r['id'] for r in rows if r['lang']=='hi'][:12]
seq=[("en",x) for x in en[:6]]+[("hi",x) for x in hi[:6]]+[("en",x) for x in en[6:]]+[("hi",x) for x in hi[6:]]
S=shruti();H=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=M+'indic-hi.int8.onnx',tokens=M+'indic-hi-tokens.txt',num_threads=2);E=None
after_load=rss();swaps=0
for lang,i in seq:
    x=pcm(f'/tmp/ne/clips/{i}.pcm');x=np.concatenate([x]*3)
    run(S,x)
    if lang=="hi":
        if H is None:
            if policy=="tight" and E is not None:E=None;swaps+=1
            H=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=M+'indic-hi.int8.onnx',tokens=M+'indic-hi-tokens.txt',num_threads=2)
        run(H,x)
    else:
        if H is not None:run(H,x)
        if policy=="tight" and H is not None:H=None;swaps+=1
        if E is None:E=parakeet()
        run(E,x)
stop=True;t.join()
print(f"{policy}: start {start:.0f} MB, after loading {after_load:.0f} MB, peak {max(samples):.0f} MB, average {sum(samples)/len(samples):.0f} MB, model swaps {swaps}, passages {len(seq)}")
