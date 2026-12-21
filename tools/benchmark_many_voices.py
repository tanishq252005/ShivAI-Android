"""Many-voice synthetic speaker benchmark using the app's exact CAM++/Silero models.
Synthetic voices only: a wider regression test, never proof of real-person accuracy.
Needs flite, festival, espeak-ng, mbrola voices, ffmpeg and sherpa-onnx.
Rows: speaker, role(enroll|query|mixed), session, index, frames, whole, left, right"""
import argparse,subprocess,tempfile,os,sys,wave,numpy as np,sherpa_onnx
from concurrent.futures import ThreadPoolExecutor
P=argparse.ArgumentParser();P.add_argument("--campp",required=True);P.add_argument("--silero",required=True);P.add_argument("--output",required=True);a=P.parse_args()
FL=["awb","rms","slt","kal"]
FE=["don_diphone","ked_diphone","rab_diphone"]
MB=["us1","us2","us3","en1","af1-en","nl2-en","fr1-en","fr4-en","de1-en","de2-en","de3-en","de4-en","de5-en","de6-en","gr2-en","hu1-en","pl1-en","ro1-en","sw1-en","sw2-en"]
VOICES=[("flite",v) for v in FL]+[("fest",v) for v in FE]+[("mb",v) for v in MB]
SUBJ=["The project team","Our supplier","The finance group","A new customer","The office manager","My colleague","The design lead","Every engineer","The event planner","Our training partner"]
VERB=["will review the revised schedule","needs to check the latest report","has agreed to update the design","can prepare a short demonstration","should bring the final list of tasks","wants to discuss the new requirements","is going to finish the presentation","must confirm the delivery details"]
TAIL=["before the meeting on Thursday","after lunch at the main office","when the documents are ready","so that everyone understands the plan","because the client asked about it","during the next visit to the site","with the help of the support staff"]
SENT=[f"{s} {v} {t}." for i,s in enumerate(SUBJ) for j,v in enumerate(VERB) for k,t in enumerate(TAIL)]
rng=np.random.default_rng(912);rng.shuffle(SENT)
def tts(kind,v,text,tempo):
    d=tempfile.mkdtemp();f=d+"/a.wav"
    if kind=="flite":subprocess.run(["flite","-voice",v,"-t",text,"-o",f],check=True,capture_output=True)
    elif kind=="fest":subprocess.run(["text2wave","-eval",f"(voice_{v})","-o",f],input=text.encode(),check=True,capture_output=True)
    else:subprocess.run(["espeak-ng","-v","mb-"+v,"-s","150","-w",f,text],check=True,capture_output=True)
    pcm=subprocess.run(["ffmpeg","-v","error","-i",f,"-af",f"atempo={tempo}","-ar","16000","-ac","1","-f","f32le","-"],check=True,capture_output=True).stdout
    os.remove(f);os.rmdir(d);return np.frombuffer(pcm,"<f4").copy()
def room(w,r,level):
    """Quiet-room variation between sessions: gain, soft echo, gentle tone tilt, noise."""
    w=w/(np.abs(w).max()+1e-9)*r.uniform(.25,.8)
    delay=int(r.uniform(.008,.03)*16000);e=np.zeros_like(w);e[delay:]=w[:-delay]*r.uniform(.05,.25);w=w+e
    t=r.uniform(-.25,.25);w=w+t*np.concatenate(([0],w[:-1]))
    rms=np.sqrt((w**2).mean());return np.clip(w+r.normal(0,rms*10**(-level/20),len(w)),-1,1).astype(np.float32)
ex=sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=a.campp,num_threads=2))
vad=sherpa_onnx.VoiceActivityDetector(sherpa_onnx.VadModelConfig(silero_vad=sherpa_onnx.SileroVadModelConfig(model=a.silero,threshold=.5,min_silence_duration=.25,min_speech_duration=.25,window_size=512,max_speech_duration=12),sample_rate=16000,num_threads=1),buffer_size_in_seconds=60)
def speech(w):
    vad.reset();c=[]
    for s in range(0,len(w),512):
        x=w[s:s+512];vad.accept_waveform(np.pad(x,(0,512-len(x))))
        while not vad.empty():c.append(np.array(vad.front.samples,copy=True));vad.pop()
    vad.flush()
    while not vad.empty():c.append(np.array(vad.front.samples,copy=True));vad.pop()
    return np.concatenate(c) if c else np.zeros(0,np.float32)
def emb(w):
    if len(w)<16000:return "-"
    s=ex.create_stream();s.accept_waveform(16000,w);s.input_finished()
    return ",".join("%.5f"%k for k in ex.compute(s)) if ex.is_ready(s) else "-"
def row(o,*key,w):
    s=speech(w)[:24*16000];n=len(s);l=r="-"
    if n>=64000:l=emb(s[:n//2]);r=emb(s[n//2:])
    o.write("\t".join(map(str,key))+f"\t{n//160}\t{emb(s)}\t{l}\t{r}\n")
def build(item):
    i,(kind,v)=item;r=np.random.default_rng(1000+i);pick=lambda:SENT[int(r.integers(len(SENT)))]
    gap=np.zeros(4800,np.float32);out=[]
    for session in range(3):
        level=[30,24,20][session];parts=[];tempo=round(float(r.uniform(.93,1.07)),3)
        while sum(map(len,parts))<40*16000:parts+=[tts(kind,v,pick(),tempo),gap]
        out.append(("enroll",session,room(np.concatenate(parts)[:40*16000],r,level)))
    for q in range(10):
        words=[tts(kind,v,pick(),round(float(r.uniform(.92,1.08)),3)) for _ in range(1 if q<4 else 2)]
        out.append(("query",q,room(np.concatenate([x for y in words for x in (y,gap)]),r,float(r.uniform(15,30)))))
    return i,v,out
with ThreadPoolExecutor(3) as pool:made=[m for m in pool.map(build,enumerate(VOICES))]
with open(a.output,"w") as o:
    q={}
    for i,v,out in made:
        for role,k,w in out:
            if role=="enroll":
                for j in range(5):row(o,v,role,k,j,w=w[j*128000:(j+1)*128000])
            else:row(o,v,role,k,0,w=w);q.setdefault(i,[]).append(w)
        print(v,"done",file=sys.stderr,flush=True)
    r=np.random.default_rng(5)
    for m in range(40):
        x,y=r.choice(len(made),2,replace=False);n=int(r.uniform(3,6)*16000)
        row(o,made[x][1]+"+"+made[y][1],"mixed",m,0,w=np.concatenate((q[x][5][:n],q[y][6][:n])))
