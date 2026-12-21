"""Run the app's speech models on public recordings, cut the way the app cuts them.
Public originals are downloaded and matched by SHA-256; no private recording is stored here.
Usage: voice_samples.py whisper.bin vosk-en vosk-hi indic.onnx indic-tokens.txt"""
import hashlib,json,re,subprocess,sys,urllib.parse,urllib.request,numpy as np,vosk,sherpa_onnx
from pywhispercpp.model import Model
CLIPS=[("harvard.wav","en","971b4163670445c415c6b0fb6813c38093409ecac2f6b4d429ae3574d24ad470","https://raw.githubusercontent.com/realpython/python-speech-recognition/master/audio_files/harvard.wav")]
HARVARD="The stale smell of old beer lingers. It takes heat to bring out the odor. A cold dip restores health and zest. A salt pickle tastes fine with ham. Tacos al pastor are my favorite. A zestful food is the hot cross bun."
def get(url):
    with urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"ShivAi-test"}),timeout=60) as r:return r.read()
def pcm16(data):return subprocess.run(["ffmpeg","-v","error","-i","pipe:0","-ac","1","-ar","16000","-f","s16le","-"],input=data,capture_output=True,check=True).stdout
vosk.SetLogLevel(-1)
whisper=Model(sys.argv[1],n_threads=4,print_progress=False,print_realtime=False,redirect_whispercpp_logs_to=None)
draft={"en":vosk.Model(sys.argv[2]),"hi":vosk.Model(sys.argv[3])}
indic=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=sys.argv[4],tokens=sys.argv[5],num_threads=2)
def refine(pcm,lang,pad):
    x=np.frombuffer(pcm,"<i2").astype(np.float32)/32768;z=np.zeros(int(pad*16000),np.float32);x=np.concatenate((z,x,z))
    if lang=="hi":
        s=indic.create_stream();s.accept_waveform(16000,x);indic.decode_stream(s);return s.result.text.strip()
    frames=(len(x)+319)//320
    segs=whisper.transcribe(x,language="en",no_context=True,no_timestamps=True,temperature=0.0,temperature_inc=0.0,max_tokens=128,greedy={"best_of":1},audio_ctx=min(1500,max(1024,(frames+224+63)//64*64)))
    return " ".join(s.text.strip() for s in segs).strip()
rms=lambda b:float(np.sqrt(np.mean(np.frombuffer(b,"<i2").astype(np.float64)**2))) if b else 0
def cut(pcm,lang,pause):
    """The app's passages: a recogniser endpoint, or the length limit.
    pause: after 8 s wait for a quiet moment, at most until 12 s."""
    r=vosk.KaldiRecognizer(draft[lang],16000);begin=0;out=[]
    for at in range(0,len(pcm),4096):
        end=r.AcceptWaveform(pcm[at:at+4096]);stop=min(len(pcm),at+4096);size=stop-begin
        quiet=not pause or size>=12*32000 or rms(pcm[at:stop])<.35*rms(pcm[begin:stop])
        if not(end or size>=8*32000 and quiet or stop>=len(pcm)):continue
        text=json.loads(r.Result() if end else r.FinalResult()).get("text","");part=pcm[begin:stop]
        if text or rms(part)>140:out.append((begin/32000,text,part))
        if not end:r.Reset()
        begin=stop
    return out
def words(t):return re.sub(r"[^\w\u0900-\u097f]+"," ",t.lower()).split()
def errors(a,b):
    d=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        p,d[0]=d[0],i
        for j,y in enumerate(b,1):p,d[j]=d[j],min(d[j]+1,d[j-1]+1,p+(x!=y))
    return d[-1]
def meeting(lang,offsets):
    pcm=b"";ref=[]
    for offset in offsets:
        rows=json.loads(get("https://datasets-server.huggingface.co/rows?"+urllib.parse.urlencode(dict(dataset=f"VoiceArena/MonsoonASR-Open-ASR-leaderboard-{lang}-IN",config="default",split="test",offset=offset,length=10))))["rows"]
        for item in rows:
            row=item["row"];ref+=words(row["text"] if lang=="en" else " ".join(x[0] for x in row["lattice"]))
            pcm+=pcm16(get(row["audio"][0]["src"]))+bytes(int(.4*32000))
    return pcm,ref
VARIANTS=[(False,0),(False,.3),(True,0),(True,.3),(True,.6)]
def compare(label,lang,pcm,ref,show=False):
    for pause in(False,True):
        parts=cut(pcm,lang,pause);print(f"RESULT {label} pause={pause} draft WER={100*errors(ref,words(' '.join(t for _,t,_ in parts)))/len(ref):.1f}% passages={len(parts)}")
        for p,pad in VARIANTS:
            if p!=pause:continue
            heard=[refine(x,lang,pad) for _,_,x in parts]
            print(f"RESULT {label} pause={pause} pad={pad} checked WER={100*errors(ref,words(' '.join(heard)))/len(ref):.1f}% of {len(ref)} words")
            if show:
                for (at,t,_),h in zip(parts,heard):print("LINE",label,pause,pad,int(at),json.dumps({"draft":t,"checked":h},ensure_ascii=False))
for name,lang,sha,url in CLIPS:
    data=get(url)
    if hashlib.sha256(data).hexdigest()!=sha:raise SystemExit("different file")
    compare(name,lang,pcm16(data),words(HARVARD),True)
# Real Indian speakers. Only error rates are printed. Choose on the first half, confirm on the second.
for label,offsets in(("choose",(0,10,20)),("confirm",(30,40,50))):
    for lang in("en","hi"):
        pcm,ref=meeting(lang,offsets);print(f"MEETING {label} {lang} {len(pcm)/32000:.0f}s");compare(label+"-"+lang,lang,pcm,ref)
