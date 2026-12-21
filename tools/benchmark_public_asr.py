"""Opt-in local ASR benchmark against two fixed VoiceArena MonsoonASR batches.
Requires ffmpeg, numpy, vosk, sherpa-onnx 2.0.4, host whisper-quality and
compiled Java PublicSpeechReport. The public viewer may return demographic
fields; these are ignored. Only audio/reference pairs are processed in a
temporary directory, and only aggregate error counts are printed.
No speech is sent to cloud AI. Do not commit any dataset audio/text.
"""
import argparse, hashlib, json, os, pathlib, subprocess, tempfile, time, urllib.parse, urllib.request
import numpy as np
import vosk
import sherpa_onnx
p=argparse.ArgumentParser()
for name in ("whisper-executable","whisper-model","vosk-en","vosk-hi","indic-model","indic-tokens","java-classes"):
 p.add_argument("--"+name,required=True,type=lambda s:str(pathlib.Path(s).resolve()))
p.add_argument("--gate",action="store_true",help="Enforce existing 15% preliminary real-speech maximum for English Base and Hindi Indic candidates")
a=p.parse_args()
failures=[]
def verify(path,expected):
 h=hashlib.sha256()
 with open(path,'rb') as f:
  for block in iter(lambda:f.read(1024*1024),b''):h.update(block)
 if h.hexdigest()!=expected:raise ValueError("Model SHA-256 mismatch")
verify(a.whisper_model,"422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898")
verify(a.indic_model,"00da0b531b40ca5e85047d228be4737d3d2b2a7c3b02cb47b43c74a512a7db3e")
verify(a.indic_tokens,"152e58dc9469feb8f74fb006245616ad7cd91b3f7a5ace72ec53f970db10c981")
vosk.SetLogLevel(-1)
models={"en":vosk.Model(a.vosk_en),"hi":vosk.Model(a.vosk_hi)}
indic=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=a.indic_model,tokens=a.indic_tokens,num_threads=2)
def pull(lang,offset,work):
 dataset="VoiceArena/MonsoonASR-Open-ASR-leaderboard-"+lang+"-IN"
 url="https://datasets-server.huggingface.co/rows?"+urllib.parse.urlencode(dict(dataset=dataset,config="default",split="test",offset=offset,length=10))
 with urllib.request.urlopen(url,timeout=60) as response:rows=json.load(response)["rows"]
 if len(rows)!=10:raise RuntimeError("Incomplete benchmark")
 for i,item in enumerate(rows,offset):
  row=item["row"]
  # First variant per Hindi lattice token: strict WER, not official multi-reference lattice WER.
  ref=row["text"] if lang=="en" else " ".join(x[0] for x in row["lattice"])
  with urllib.request.urlopen(row["audio"][0]["src"],timeout=60) as response:data=response.read()
  pcm=subprocess.check_output(["ffmpeg","-v","error","-i","pipe:0","-ac","1","-ar","16000","-f","s16le","pipe:1"],input=data)
  path=work/f"{lang}-IN-{i:02d}.pcm";path.write_bytes(pcm);path.with_suffix(".txt").write_text(ref,encoding="utf-8")
def draft(path,lang):
 r=vosk.KaldiRecognizer(models[lang],16000);r.SetWords(True)
 pcm=path.read_bytes();start=time.monotonic();words=[];texts=[]
 def collect(d):
  words.extend(x["conf"] for x in d.get("result",[]));texts.append(d.get("text",""))
 for j in range(0,len(pcm),4096):
  if r.AcceptWaveform(pcm[j:j+4096]):collect(json.loads(r.Result()))
 collect(json.loads(r.FinalResult()))
 return f"{path}\t{int((time.monotonic()-start)*1000)}\t{sum(words)/len(words) if words else 0}\t{min(words) if words else 0}\t{len(words)}\t{' '.join(x for x in texts if x)}\n"
def ctc(path):
 x=np.fromfile(path,dtype="<i2").astype(np.float32)/32768
 st=indic.create_stream();start=time.monotonic();st.accept_waveform(16000,x);indic.decode_stream(st)
 return f"{path}\t{int((time.monotonic()-start)*1000)}\t0\t0\t0\t{st.result.text}\n"
def score(lang,work,draft_path,model_path,model):
 cmd=["java","-cp",a.java_classes,"com.shivai.memory.PublicSpeechReport",lang,str(work),str(draft_path),str(model_path),model]
 if a.gate and (lang=="en" or model=="indic"):cmd.append("gate")
 if subprocess.run(cmd).returncode:failures.append((lang,work.name,model))
with tempfile.TemporaryDirectory(prefix="shivai-public-asr-") as temporary:
 root=pathlib.Path(temporary)
 for offset in (0,10):
  for lang in ("en","hi"):
   work=root/f"{lang}-{offset}";work.mkdir();pull(lang,offset,work)
   clips=sorted(work.glob("*.pcm"))
   d=work/"draft.tsv";d.write_text("".join(draft(c,lang) for c in clips),encoding="utf-8")
   b=work/"base.tsv"
   with b.open("wb") as f:subprocess.run([a.whisper_executable,a.whisper_model,lang,*map(str,clips)],stdout=f,check=True)
   score(lang,work,d,b,"base")
   if lang=="hi":
    h=work/"indic.tsv";h.write_text("".join(ctc(c) for c in clips),encoding="utf-8");score(lang,work,d,h,"indic")

if failures:raise SystemExit(f"Benchmark failed: {failures}")
