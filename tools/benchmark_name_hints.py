"""Does telling Whisper the registered names help, and does it invent names?
Fixed before any result was seen: one hint style, same clips for every condition.
Synthetic voices mispronounce Indian names, so treat this as a comparison, not real accuracy."""
import re,subprocess,sys,random,numpy as np
from pywhispercpp.model import Model
NAMES="Rahul Priya Arjun Rohan Neha Aditi Vikram Sameer Asha Ravi Meera Kabir Tanishq Ananya Suresh Pooja Imran Fatima Harpreet Lakshmi Deepak Sneha Manish Kavita".split()
TAIL=["I will send the report on Monday.","The budget is eight thousand rupees.","We should not change the deadline.","Please submit the invoice by Thursday."]
PLAIN=["We decided not to launch until the testing is complete.","Please send the final report by Monday morning.","The client has approved the second version of the design.","Five people will attend the meeting on Friday.","We need to submit the report tomorrow, not today.","The new office opens next week near the station.","Can someone book the conference hall for the event?","The delivery was late because of heavy rain."]
VOICES=["awb","slt","rms"]
def audio(voice,text):
    subprocess.run(["flite","-voice",voice,"-t",text,"-o","/tmp/h.wav"],check=True)
    raw=subprocess.run(["ffmpeg","-v","error","-i","/tmp/h.wav","-ar","16000","-ac","1","-f","f32le","-"],check=True,capture_output=True).stdout
    return np.concatenate((np.zeros(4800,np.float32),np.frombuffer(raw,"<f4"),np.zeros(4800,np.float32)))
model=Model(sys.argv[1],n_threads=4,print_progress=False,print_realtime=False,redirect_whispercpp_logs_to=None)
def hear(pcm,hint):
    frames=(len(pcm)+319)//320
    segs=model.transcribe(pcm,language="en",no_context=True,no_timestamps=True,temperature=0.0,temperature_inc=0.0,max_tokens=128,greedy={"best_of":1},
        audio_ctx=min(1500,max(1024,(frames+224+63)//64*64)),initial_prompt=("People in this conversation: "+", ".join(hint)+".") if hint else "")
    return " ".join(s.text.strip() for s in segs).strip()
words=lambda t:re.sub(r"[^a-z0-9 ]+"," ",t.lower()).split()
def edits(a,b):
    d=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        p,d[0]=d[0],i
        for j,y in enumerate(b,1):p,d[j]=d[j],min(d[j]+1,d[j-1]+1,p+(x!=y))
    return d[-1]
r=random.Random(912);tot={k:dict(n=0,name=0,wrong=0,e=0,w=0) for k in("no hint","hint includes speaker","hint without speaker")}
plain={k:dict(n=0,invented=0,e=0,w=0) for k in("no hint","hint")};shown=0
for i,name in enumerate(NAMES):
    for v,voice in enumerate(VOICES):
        tail=TAIL[(i+v)%len(TAIL)];pcm=audio(voice,f"My name is {name}. {tail}")
        others=r.sample([x for x in NAMES if x!=name],5);inside=others[:4]+[name];r.shuffle(inside)
        for key,hint in(("no hint",[]),("hint includes speaker",inside),("hint without speaker",others)):
            text=hear(pcm,hint);w=words(text);t=tot[key];t["n"]+=1;ok=name.lower() in w;t["name"]+=ok
            bad=[h for h in hint if h!=name and h.lower() in w];t["wrong"]+=bool(bad)
            t["e"]+=edits(words("my name is "+tail),[x for x in w if x!=name.lower()] if ok else w);t["w"]+=len(words("my name is "+tail))
            if v==0:print(f"  {name} [{key}] {text}")
for i,s in enumerate(PLAIN):
    for voice in VOICES:
        pcm=audio(voice,s);hint=r.sample(NAMES,5)
        for key,h in(("no hint",[]),("hint",hint)):
            w=words(hear(pcm,h));t=plain[key];t["n"]+=1;t["invented"]+=any(x.lower() in w for x in NAMES);t["e"]+=edits(words(s),w);t["w"]+=len(words(s))
for k,t in tot.items():print(f"NAMES {k}: correct={t['name']}/{t['n']} wrong_hinted_name={t['wrong']}/{t['n']} edits={t['e']}/{t['w']}")
for k,t in plain.items():print(f"PLAIN {k}: invented={t['invented']}/{t['n']} WER={100*t['e']/t['w']:.1f}%")
