"""Run the app's speech models on public recordings, cut the way the app cuts them.
Public originals are downloaded and matched by SHA-256; no private recording is stored here.
Usage: voice_samples.py whisper.bin vosk-en vosk-hi indic.onnx indic-tokens.txt"""
import hashlib,json,re,subprocess,sys,urllib.request,numpy as np,vosk,sherpa_onnx
from pywhispercpp.model import Model
SITE="www.voiptroubleshooter.com/open_speech/"
CLIPS=[("harvard.wav","en","971b4163670445c415c6b0fb6813c38093409ecac2f6b4d429ae3574d24ad470",["https://raw.githubusercontent.com/realpython/python-speech-recognition/master/audio_files/harvard.wav"])]
for name,sha in(("OSR_in_000_0062_16k.wav","3ac81c3c90466d40511945c2026a48135c2f81b18cc8ac1d0aad2b4941364e40"),("OSR_in_000_0063_8k.wav","8eca7585489607588df83b2a30edcfdc76051434c3a1eeb358c71d6db7bf5758"),("OSR_in_000_0066_8k.wav","6edd9e095177c4e4990a50345593872e1edf8026663a848acaa3576e5cc6626e")):
    CLIPS.append((name,"hi",sha,[s+"://"+SITE+folder+name for s in("https","http") for folder in("hindi/","")]))
def get(url):
    with urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"Mozilla/5.0"}),timeout=60) as r:return r.read()
def fetch(name,sha,urls):
    for u in urls:
        try:
            data=get(u)
            if hashlib.sha256(data).hexdigest()==sha:return data
            print("different file at",u)
        except Exception as e:print("not at",u,type(e).__name__,e)
vosk.SetLogLevel(-1)
whisper=Model(sys.argv[1],n_threads=4,print_progress=False,print_realtime=False,redirect_whispercpp_logs_to=None)
draft={"en":vosk.Model(sys.argv[2]),"hi":vosk.Model(sys.argv[3])}
indic=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=sys.argv[4],tokens=sys.argv[5],num_threads=2)
def refine(pcm,lang):
    x=np.frombuffer(pcm,"<i2").astype(np.float32)/32768
    if lang=="hi":
        s=indic.create_stream();s.accept_waveform(16000,x);indic.decode_stream(s);return s.result.text.strip()
    frames=(len(x)+319)//320
    segs=whisper.transcribe(x,language="en",no_context=True,no_timestamps=True,temperature=0.0,temperature_inc=0.0,max_tokens=128,greedy={"best_of":1},audio_ctx=min(1500,max(1024,(frames+224+63)//64*64)))
    return " ".join(s.text.strip() for s in segs).strip()
for name,lang,sha,urls in CLIPS:
    data=fetch(name,sha,urls)
    if data is None:print("SAMPLE",name,"UNAVAILABLE");continue
    pcm=subprocess.run(["ffmpeg","-v","error","-i","pipe:0","-ac","1","-ar","16000","-f","s16le","-"],input=data,capture_output=True,check=True).stdout
    r=vosk.KaldiRecognizer(draft[lang],16000);begin=0;print("SAMPLE",name,lang,f"{len(pcm)/32000:.1f}s")
    for at in range(0,len(pcm)+4096,4096):
        block=pcm[at:at+4096];end=bool(block) and r.AcceptWaveform(block);stop=min(len(pcm),at+4096)
        if not(end or stop-begin>=8*32000 or stop>=len(pcm)):continue
        text=json.loads(r.Result() if end else r.FinalResult()).get("text","");part=pcm[begin:stop]
        if text and len(part)>=16000:print("LINE",name,begin//32000,json.dumps({"draft":text,"checked":refine(part,lang)},ensure_ascii=False))
        if not end:r.Reset()
        begin=stop
        if stop>=len(pcm):break
