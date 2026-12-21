"""One offline speech model against the same public Indian recordings as every other.
Hindi (Monsoon hi-IN), Indian English (Monsoon en-IN), Hinglish (MUCS 2021 lectures).
strict: words must match (any accepted spelling). sound: both sides are turned into a
rough Roman sound key, so correct words in the other script or a variant spelling count.
Usage: compare_models.py NAME"""
import json,os,pathlib,re,subprocess,sys,time,unicodedata,urllib.parse,urllib.request
import numpy as np
NAME=sys.argv[1] if len(sys.argv)>1 else "";HF="https://huggingface.co/";W=pathlib.Path("/tmp/m");W.mkdir(exist_ok=True)
def get(url,tries=4):
    for k in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"ShivAi-test"}),timeout=120) as r:return r.read()
        except Exception as e:
            print("retry",url[:120],e)
            if k==tries-1:raise
            time.sleep(8*(k+1))
def tree(repo,sub=""):
    out=[]
    for f in json.loads(get(HF+f"api/models/{repo}/tree/main/{sub}?recursive=true")):
        if f["type"]=="file":out.append((f["path"],f["size"],f.get("lfs",{}).get("oid","")))
    return out
def pull(repo,path):
    out=W/path.replace("/","__")
    subprocess.run(["curl","-fsSL","--retry","4","-o",str(out),HF+f"{repo}/resolve/main/"+urllib.parse.quote(path)],check=True)
    print("FILE",repo,path,out.stat().st_size,subprocess.check_output(["sha256sum",str(out)]).decode().split()[0]);return str(out)
def ggml(repo,match,lang):
    path=match if match.endswith(".bin") else next(p for p,_,_ in tree(repo) if re.search(match,p))
    from pywhispercpp.model import Model
    m=Model(pull(repo,path),n_threads=4,print_progress=False,print_realtime=False,redirect_whispercpp_logs_to=None)
    def run(x,kind):
        n=(len(x)+319)//320
        return " ".join(s.text.strip() for s in m.transcribe(x,language=lang(kind),no_context=True,no_timestamps=True,temperature=0.0,temperature_inc=0.0,max_tokens=224,greedy={"best_of":1},audio_ctx=min(1500,max(1024,(n+224+63)//64*64))))
    return run
def sherpa(make):
    r=make()
    def run(x,kind):
        s=r.create_stream();s.accept_waveform(16000,x);r.decode_stream(s);return s.result.text
    return run
def ctc(repo,model,tokens):
    import sherpa_onnx
    return sherpa(lambda:sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=pull(repo,model),tokens=pull(repo,tokens),num_threads=4))
def shruti():
    import sherpa_onnx
    files={p.split("/")[-1]:p for p,_,_ in tree("udgamlabs/Shruti-ONNX") if p.startswith("hi/sherpa-onnx/")}
    if not files:files={p.split("/")[-1]:p for p,_,_ in tree("udgamlabs/Shruti-ONNX") if "sherpa-onnx/" in p and p.count("/")==1}
    print(files);pick=lambda w,no="~":pull("udgamlabs/Shruti-ONNX",next(v for k,v in files.items() if re.search(w,k) and not re.search(no,k)))
    a=dict(preprocessor=pick("preprocess"),encoder=pick("encode"),uncached_decoder=pick("uncached"),cached_decoder=pick("cached","uncached"),tokens=pick("tokens"),num_threads=2)
    return sherpa(lambda:sherpa_onnx.OfflineRecognizer.from_moonshine(**a))
def release(name):
    subprocess.run(f"set -o pipefail; curl -fsSL --retry 4 https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/{name}.tar.bz2 | tar xj -C /tmp/m",shell=True,check=True,executable="/bin/bash")
    d=W/name
    for f in sorted(d.rglob("*")):
        if f.is_file() and f.stat().st_size>1e5:print("FILE",f.name,f.stat().st_size)
    return d
def parakeet(names=("sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",)):
    import sherpa_onnx;d=None
    for n in names:
        try:d=release(n);print("USING",n);break
        except subprocess.CalledProcessError:print("no",n)
    return sherpa(lambda:sherpa_onnx.OfflineRecognizer.from_transducer(encoder=str(sorted(d.glob("encoder*.onnx"))[0]),decoder=str(sorted(d.glob("decoder*.onnx"))[0]),joiner=str(sorted(d.glob("joiner*.onnx"))[0]),tokens=str(d/"tokens.txt"),num_threads=4,model_type="nemo_transducer"))
SMALL=[f"sherpa-onnx-nemo-parakeet_tdt_{a}110m-en-36000{b}" for b in("-int8","") for a in("transducer_","","ctc_")]+["sherpa-onnx-nemo-parakeet-tdt-110m-en-int8"]
def qwen():
    import sherpa_onnx;d=release("sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25");f=lambda p:str(next(d.rglob(p)))
    return sherpa(lambda:sherpa_onnx.OfflineRecognizer.from_qwen3_asr(conv_frontend=f("conv_frontend*.onnx"),encoder=f("encoder*.onnx"),decoder=f("decoder*.onnx"),tokenizer=str(d/"tokenizer"),num_threads=4))
en=lambda k:"en";hi=lambda k:"en" if k=="en" else "hi"
MODELS={
 "whisper-base":lambda:ggml("ggerganov/whisper.cpp","ggml-base-q5_1.bin",hi),
 "whisper-small":lambda:ggml("ggerganov/whisper.cpp","ggml-small-q5_1.bin",hi),
 "whisper-turbo":lambda:ggml("ggerganov/whisper.cpp","ggml-large-v3-turbo-q5_0.bin",hi),
 "altslate-small":lambda:ggml("altslate/whisper-small-hinglish","ggml-q5_0.bin",en),
 "swift-base":lambda:ggml("alexthe4566/indic-whisper-ggml","ggml-hinglish-base-q5_1.bin",en),
 "apex-turbo":lambda:ggml("alexthe4566/indic-whisper-ggml","ggml-hinglish-turbo-q5_0.bin",en),
 "acran-small":lambda:ggml("acran/whisper-small-hinglish-3way-call-asr",r"q5_1\.bin$",hi),
 "indic-120m":lambda:ctc("daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8","model.int8.onnx","tokens.txt"),
 "indic-600m":lambda:ctc("Docglasses-AI/indic-conformer-600m-sherpa-onnx-int8","indicconformer-hi.int8.onnx","indicconformer-tokens.txt"),
 "koyal-120m":lambda:ctc("devikon/gesturepilot-asr-koyal-hi-ctc","model.int8.onnx","tokens.txt"),
 "shruti":shruti,"parakeet-v2":parakeet,"parakeet-110m":lambda:parakeet(SMALL),"qwen3-0.6b":qwen}
def clean(t):return re.sub(r"[^\w\u0900-\u097f ]+"," ",unicodedata.normalize("NFC",t).replace("\u200d","").replace("\u200c","").replace("़","").lower()).split()
C=dict(zip("कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह","k kh g gh n ch chh j jh n t th d dh n t th d dh n p f b bh m y r l v sh sh s h".split()))
V=dict(zip("ािीुूृेैोौॉॅ","a i i u u ri e e o o o e".split()));I=dict(zip("अआइईउऊऋएऐओऔऑऍ","a a i i u u ri e e o o o e".split()))
def roman(w):
    out=[]
    for i,c in enumerate(w):
        if c in C:
            out.append(C[c]);nxt=w[i+1] if i+1<len(w) else ""
            if nxt and nxt not in V and nxt!="्":out.append("a")
        elif c in V:out.append(V[c])
        elif c in I:out.append(I[c])
        elif c in "ंँ":out.append("n" if i+1<len(w) else "")
        elif c.isascii():out.append(c)
    return "".join(out)
NASAL=set("hain main mein hoon hun nahin kahan yahan wahan jahan haan maan unhen inhen hamen tumhen karen kahen karun jaun dono saalon logon baaton kyon chalen jaen".split())
def key(w):
    s=roman(w) if re.search("[\u0900-\u097f]",w) else re.sub("n$","",w) if w in NASAL else w
    for a,b in(("aw(?![aeiou])","o"),("n(?=[pb])","m"),("dg","j"),("tion","shan"),("ph","f"),("ck","k"),("sch","sk"),("c+h+c?h*","ch"),("ce","se"),("ci","si"),("c(?!h)","k"),("q","k"),("x","ks"),("w","v"),("z","j"),("ee|ea|ie|ey","i"),("oo|ou","u"),("ai|ay|ei","e"),("au|aw","o"),("y$","i"),("e$",""),(r"(.)\1+",r"\1"),("aa+","a")):s=re.sub(a,b,s)
    return s
def dist(a,b,eq):
    d=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        p,d[0]=d[0],i
        for j,y in enumerate(b,1):p,d[j]=d[j],min(d[j]+1,d[j-1]+1,p+(not eq(x,y)))
    return d[-1]
from functools import lru_cache
@lru_cache(None)
def close(a,b):
    a,b=key(a),key(b)
    if a==b:return True
    skeleton=[re.sub("[aeiouy]","",w) for w in(a,b)]
    if skeleton[0]==skeleton[1] and (len(skeleton[0])>=3 or len(skeleton[0])==2 and len(a)==len(b)):return True
    n=max(len(a),len(b));return n>=4 and dist(a,b,lambda x,y:x==y)<=(1 if n<7 else 2) and a[:1]==b[:1]
strict=lambda opts,y:y in opts
sound=lambda opts,y:any(close(o,y) for o in opts)
def rows(dataset,split,starts,config="default"):
    for at in starts:
        for r in json.loads(get("https://datasets-server.huggingface.co/rows?"+urllib.parse.urlencode(dict(dataset=dataset,config=config,split=split,offset=at,length=5))))["rows"]:yield r["row"]
def audio(row):
    a=next(v for v in row.values() if isinstance(v,list) and v and isinstance(v[0],dict) and "src" in v[0])
    return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i","pipe:0","-ac","1","-ar","16000","-f","f32le","-"],input=get(a[0]["src"]),capture_output=True,check=True).stdout,"<f4")
def spread(n,k):return [int(i*(n-5)/(k-1)) for i in range(k)]
SETS=[("en","VoiceArena/MonsoonASR-Open-ASR-leaderboard-en-IN",1444),("hi","VoiceArena/MonsoonASR-Open-ASR-leaderboard-hi-IN",468),("hinglish","dianavdavidson/MUCS-Hinglish",3000)]
def reference(kind,row):
    if kind=="hi":return [sorted({w for o in x for w in (clean(o) or [""])[:1]}) for x in row["lattice"] if x and any(clean(o) for o in x)]
    t=row["text"] if kind=="en" else row["transcript"];return [[w] for w in clean(t)]
def main():
    run=MODELS[NAME]();only=sys.argv[2:] or ["en","hi","hinglish"]
    for kind,dataset,total in SETS:
        if kind not in only:continue
        got={h:[0,0,0] for h in("choose","confirm")};spent=length=0;shown=0
        for i,row in enumerate(rows(dataset,"test",spread(total,24))):
            ref=reference(kind,row)
            if not ref:continue
            x=audio(row)
            if len(x)>28*16000 or len(x)<8000:continue
            t=time.monotonic();text=run(x,kind);spent+=time.monotonic()-t;length+=len(x)/16000
            h=clean(text);g=got["confirm" if (i//5)%2 else "choose"];g[0]+=len(ref);g[1]+=dist(ref,h,strict);g[2]+=dist(ref,h,sound)
            if kind=="hinglish" and i%30==0:print("TEXT",NAME,"|",row["transcript"],"|",text)
        for half,(n,a,b) in got.items():print(f"SCORE {NAME} {kind} {half} strict={100*a/n:.1f}% sound={100*b/n:.1f}% words={n}")
        print(f"SPEED {NAME} {kind} {spent/length:.2f}x of audio length, {length:.0f}s")
if __name__=="__main__":main()
