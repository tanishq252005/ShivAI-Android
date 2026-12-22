"""How alike two registrations are, on real voices, with the app's CAM++ model.
Same person: two registrations from different recording sessions (LibriSpeech chapters).
Different people: registrations of two different speakers. Used to choose the level at
which the app warns "This voice sounds like X". Public data: LibriSpeech test-clean (CC BY 4.0)."""
import collections,glob,io,os,subprocess,sys,tarfile,urllib.request,numpy as np,sherpa_onnx as so
M=sys.argv[1]
ex=so.SpeakerEmbeddingExtractor(so.SpeakerEmbeddingExtractorConfig(model=M+"/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx",num_threads=4))
vc=so.VadModelConfig();vc.silero_vad.model=M+"/silero_vad.onnx";vc.sample_rate=16000
def speech(x):
    v=so.VoiceActivityDetector(vc,buffer_size_in_seconds=300);out=[]
    for i in range(0,len(x)-512,512):v.accept_waveform(x[i:i+512])
    v.flush()
    while not v.empty():out.append(np.array(v.front.samples));v.pop()
    return np.concatenate(out) if out else np.zeros(0,np.float32)
def emb(x):
    s=ex.create_stream();s.accept_waveform(16000,x);s.input_finished();e=np.array(ex.compute(s));return e/np.linalg.norm(e)
def register(x):
    """As the app: 8-second windows of speech, at least three, averaged."""
    w=[emb(x[i:i+128000]) for i in range(0,len(x)-127999,128000)][:5]
    if len(w)<3:return None
    a=np.mean(w,0);return a/np.linalg.norm(a)
root="/tmp/ls"
if not os.path.isdir(root):
    os.makedirs(root);data=urllib.request.urlopen("https://www.openslr.org/resources/12/test-clean.tar.gz",timeout=600).read()
    tarfile.open(fileobj=io.BytesIO(data)).extractall(root,filter="data")
chapters=collections.defaultdict(dict)
for d in sorted(glob.glob(root+"/LibriSpeech/test-clean/*/*")):
    spk,ch=d.split("/")[-2:];files=sorted(glob.glob(d+"/*.flac"))
    x=np.concatenate([np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-ac","1","-ar","16000","-f","f32le","-"],capture_output=True).stdout,"<f4") for f in files[:12]])
    r=register(speech(x)[:40*16000])
    if r is not None:chapters[spk][ch]=r
same=[float(a@b) for c in chapters.values() for i,a in enumerate(list(c.values())) for b in list(c.values())[i+1:]]
first=[(s,list(c.values())[0]) for s,c in chapters.items() if c]
diff=[float(a@b) for i,(s,a) in enumerate(first) for t,b in first[i+1:]]
same,diff=np.array(same),np.array(diff)
print(f"speakers={len(first)} same-person pairs={len(same)} different-people pairs={len(diff)}")
for q in(1,5,10,25,50):print(f"same person  {q}th percentile {np.percentile(same,q):.3f}")
for q in(50,90,99,99.9):print(f"different    {q}th percentile {np.percentile(diff,q):.3f}")
print(f"different max {diff.max():.3f}")
for t in(.55,.60,.62,.65,.68,.70,.72,.75,.78):
    print(f"warn at {t:.2f}: catches {100*np.mean(same>=t):.1f}% of real duplicates, false warning for {100*np.mean(diff>=t):.2f}% of new-person pairs")
