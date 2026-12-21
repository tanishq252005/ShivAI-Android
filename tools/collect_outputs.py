"""Print each small model's text for public recordings joined into conversations and cut
the way the app cuts them, so combining rules can be studied without audio.
Data: Voice Arena Monsoon (CC BY 4.0) and MUCS 2021 (CC BY-SA 4.0)."""
import json,sys
kind=sys.argv[1];model_dir=sys.argv[2];sys.argv=[sys.argv[0]]
from compare_models import *
import sherpa_onnx,vosk
vosk.SetLogLevel(-1);draft=vosk.Model(model_dir)
def load(name,make):
    try:return make()
    except Exception as e:print("unavailable",name,e)
E={"S":shruti()}
if kind!="hi":E["P"]=load("P",lambda:parakeet(SMALL));E["Q"]=load("Q",parakeet)
if kind!="en":E["I"]=MODELS["indic-120m"]();E["J"]=load("J",lambda:ctc("ngiftsun/indicconformer-hi-int8-sherpa","model.int8.onnx","tokens.txt"))
E={k:v for k,v in E.items() if v}
def by_vosk(x):
    r=vosk.KaldiRecognizer(draft,16000);pcm=(np.clip(x,-1,1)*32767).astype("<i2").tobytes();b=0;out=[]
    for at in range(0,len(pcm),4096):
        end=r.AcceptWaveform(pcm[at:at+4096]);stop=min(len(pcm),at+4096)
        if not(end or stop-b>=8*32000 or stop>=len(pcm)):continue
        t=json.loads(r.Result() if end else r.FinalResult()).get("text","")
        if t or stop-b>32000:out.append((x[b//2:stop//2],t))
        if not end:r.Reset()
        b=stop
    return out
def by_pause(x,least=4,most=15):
    """Cut in the middle of a pause: any clear pause after `least` s, the quietest moment before `most` s."""
    n=320;f=np.array([np.sqrt(np.mean(x[i:i+n]**2)) for i in range(0,len(x)-n,n)]);loud=np.percentile(f,90)
    quiet=f<max(.0015,.12*loud);out=[];b=0;run=0
    for i,q in enumerate(quiet):
        run=run+1 if q else 0;long=(i-b)*n/16000
        if run>=20 and long>=least:c=i-run//2
        elif long>=most:
            w=np.convolve(f[b+int(least*50):i],np.ones(10)/10,"same");c=b+int(least*50)+int(np.argmin(w))
        else:continue
        out.append((x[b*n:c*n],""));b=c;run=0
    out.append((x[b*n:],""));return [o for o in out if len(o[0])>=4800]
data=[s for s in SETS if s[0]==kind][0];batch=[]
def flush(k):
    x=np.concatenate([np.concatenate((a,np.zeros(6400,np.float32))) for a,_ in batch]);print("DATA",json.dumps(dict(kind=kind,stream=k,ref=[r for _,r in batch],secs=len(x)/16000),ensure_ascii=False))
    for name,cut in(("vosk",by_vosk),("pause",by_pause)):
        for part,t in cut(x):
            row=dict(kind=kind,stream=k,cut=name,secs=round(len(part)/16000,1),V=t)
            for m,run in E.items():row[m]=run(part,kind)
            if "I" in E and name=="pause":z=np.zeros(8000,np.float32);row["Ipad"]=E["I"](np.concatenate((z,part,z)),kind);row["Spad"]=E["S"](np.concatenate((z,part,z)),kind)
            print("DATA",json.dumps(row,ensure_ascii=False))
k=0
for i,row in enumerate(rows(data[1],"test",spread(data[2],20))):
    ref=reference(kind,row);x=audio(row)
    if ref and 8000<=len(x)<=28*16000:batch.append((x,ref))
    if len(batch)==5:flush(k);k+=1;batch=[]
