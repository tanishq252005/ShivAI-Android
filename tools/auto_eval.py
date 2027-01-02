"""Automatic-language evaluation on real public recordings, with the app's shipped models.
Same clips, same scoring as compare_models.py (strict, sound) plus a Roman score (both
sides written in Roman letters), so Devanagari, Roman and mixed-script output are compared
fairly. Runs on GitHub (needs HuggingFace), not on the phone.
  decode:  python3 tools/auto_eval.py decode OUT.tsv [clips per set]
  score:   python3 tools/auto_eval.py score OUT.tsv APP.tsv"""
import sys,re,json,time
sys.path.insert(0,"tools")
from compare_models import rows,audio,reference,spread,clean,dist,strict,sound,roman,SETS
M="app/src/main/assets/models/"
def decoders():
    import sherpa_onnx
    S=sherpa_onnx.OfflineRecognizer.from_moonshine(preprocessor=M+"shruti-preprocess.onnx",encoder=M+"shruti-encode.onnx",uncached_decoder=M+"shruti-uncached-decode.onnx",cached_decoder=M+"shruti-cached-decode.onnx",tokens=M+"shruti-tokens.txt",num_threads=4)
    H=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=M+"indic-hi.int8.onnx",tokens=M+"indic-hi-tokens.txt",num_threads=4)
    E=sherpa_onnx.OfflineRecognizer.from_transducer(encoder=M+"parakeet-encoder.int8.onnx",decoder=M+"parakeet-decoder.int8.onnx",joiner=M+"parakeet-joiner.int8.onnx",tokens=M+"parakeet-tokens.txt",model_type="nemo_transducer",num_threads=4)
    def run(r,x):
        s=r.create_stream();s.accept_waveform(16000,x);r.decode_stream(s);return " ".join(s.result.text.split())
    import numpy as np
    pad=np.zeros(8000,dtype=np.float32)
    return lambda x:(run(S,x),run(H,np.concatenate([pad,x,pad])),run(E,x))
def decode(out,per):
    dec=decoders();n=0
    with open(out,"w",encoding="utf-8") as f:
        for kind,dataset,total in SETS:
            k=0
            for i,row in enumerate(rows(dataset,"test",[s+11 for s in spread(total-30,per//5+1)])):
                ref=reference(kind,row);x=audio(row)
                if not ref or len(x)>28*16000 or len(x)<16000:continue
                m,h,e=dec(x)
                f.write("\t".join([kind,str(k)," ".join("/".join(w) for w in ref),m,h,e])+"\n");k+=1;n+=1
                if k==per:break
    print("decoded",n)
def words(t):return clean(t)
def score(dec,app):
    D=[l.rstrip("\n").split("\t") for l in open(dec,encoding="utf-8")]
    A={tuple(l.split("\t")[:2]):l.rstrip("\n").split("\t") for l in open(app,encoding="utf-8")}
    paths=["shruti","indic","parakeet","app_fresh","app_session","alt_shruti","alt_no_pure"]
    tot={};branches={};examples=[]
    for kind,k,ref,m,h,e in D:
        a=A[(kind,k)];hyp={"shruti":m,"indic":h,"parakeet":e,"app_fresh":a[2],"app_session":a[3],"alt_shruti":a[5],"alt_no_pure":a[6]}
        R=[w.split("/") for w in ref.split()]
        Rr=[[roman(o) for o in opts] for opts in R]
        errs={}
        for p in paths:
            H=words(hyp[p]);Hr=[roman(w) for w in H];es=dist(R,H,strict);errs[p]=es
            t=tot.setdefault((kind,p),[0,0,0,0,0,0]);t[0]+=len(R);t[1]+=es;t[2]+=dist(R,H,sound);t[3]+=dist(Rr,Hr,strict)
            t[4]+=sum(1 for w in H if re.search("[\u0900-\u097f]",w));t[5]+=len(H)
        b=branches.setdefault((kind,a[4]),[0,0,0,0]);b[0]+=1;b[1]+=len(R);b[2]+=errs["app_fresh"];b[3]+=errs["shruti"]
        if errs["app_fresh"]>errs["shruti"]:examples.append((errs["app_fresh"]-errs["shruti"],kind,a[4],ref,m,h,a[2]))
    print("set       path         words  strict   sound   roman   devanagari-share-of-output")
    for (kind,p),t in sorted(tot.items()):
        print(f"{kind:9} {p:12} {t[0]:5}  {100*t[1]/t[0]:5.1f}%  {100*t[2]/t[0]:5.1f}%  {100*t[3]/t[0]:5.1f}%  {100*t[4]/max(1,t[5]):5.1f}%")
    print("\nBRANCH set branch clips words app_strict shruti_strict")
    for (kind,br),b in sorted(branches.items()):print(f"BRANCH {kind} {br} {b[0]} {b[1]} {100*b[2]/max(1,b[1]):.1f}% {100*b[3]/max(1,b[1]):.1f}%")
    for d,kind,br,ref,m,h,app in sorted(examples,reverse=True)[:12]:
        print(f"WORSE +{d} {kind} {br}\n  ref:    {ref.replace('/','|')}\n  shruti: {m}\n  indic:  {h}\n  app:    {app}")
if __name__=="__main__":
    if sys.argv[1]=="decode":decode(sys.argv[2],int(sys.argv[3]) if len(sys.argv)>3 else 30)
    else:score(sys.argv[2],sys.argv[3])
