"""Host-only end-to-end enrollment fixtures. Synthetic audio, never real identities.
Uses the same Silero/CAM++ settings and utterance-sized windows as LocalVoice.
No reference speaker or name is supplied to the model. Requires ffmpeg/flite.
"""
import argparse, subprocess, numpy as np, sherpa_onnx
P=argparse.ArgumentParser();P.add_argument("--campp",required=True);P.add_argument("--silero",required=True);P.add_argument("--output",required=True);a=P.parse_args()
extractor=sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=a.campp,num_threads=2))
vad=sherpa_onnx.VoiceActivityDetector(sherpa_onnx.VadModelConfig(silero_vad=sherpa_onnx.SileroVadModelConfig(model=a.silero, threshold=.5,min_silence_duration=.25,min_speech_duration=.25,window_size=512,max_speech_duration=12),sample_rate=16000,num_threads=1),buffer_size_in_seconds=30)
phrases=[
"Please tell the project team about the revised schedule and the new testing plan.",
"During the meeting we discussed our progress and agreed to update the design.",
"Tomorrow we will have another opportunity to check the report with the supervisor.",
"We can prepare a short demonstration of the software for our next meeting.",
"The revised version should include the documents from the previous discussion.",
"Next week we will visit the office to finish the presentation and take notes.",
"Remember to bring the invoice and the final list of tasks to our discussion.",
"The team will prepare another sample before we review the final work.",
]
repeat_phrases=[
"Let us check the latest figures before sending our response to the supplier.",
"The event will begin early so everyone should arrive before the presentation.",
"We should write a clear description of the issues that were found yesterday.",
"After lunch the group can discuss the required changes to the application.",
"I think the team has enough information to prepare the next demonstration.",
"Please review the recording and make sure the meeting summary is complete.",
"We will discuss the new requirements with our colleagues at the office.",
"The plan for next month should include time to review our work together.",
]
def raw(voice,text,tempo):
 pcm=subprocess.check_output(["ffmpeg","-v","error","-f","lavfi","-i",f"flite=text='{text}':voice={voice}","-af",f"atempo={tempo}","-ar","16000","-ac","1","-f","s16le","-"])
 return np.frombuffer(pcm,dtype="<i2").astype(np.float32)/32768
def speech(w):
 vad.reset();chunks=[]
 for start in range(0,len(w),512):
  chunk=w[start:start+512]
  vad.accept_waveform(np.pad(chunk,(0,512-len(chunk))))
  while not vad.empty():chunks.append(np.array(vad.front.samples,copy=True));vad.pop()
 vad.flush()
 while not vad.empty():chunks.append(np.array(vad.front.samples,copy=True));vad.pop()
 return np.concatenate(chunks) if chunks else np.zeros(0,np.float32)
def embed(w):
 if len(w)<16000:return "-"
 st=extractor.create_stream();st.accept_waveform(16000,w);st.input_finished()
 if not extractor.is_ready(st):return "-"
 return ",".join(str(float(k)) for k in extractor.compute(st))
def row(out,case,kind,voice,i,w):
 wav=speech(w);n=len(wav);a=b="-"
 if n>=64000:a=embed(wav[:n//2]);b=embed(wav[n//2:])
 out.write(f"{case}\t{kind}\t{voice}\t{i}\t{n//160}\t{embed(wav)}\t{a}\t{b}\n");out.flush()
def fit(w):
 return np.pad(w[:80000],(0,max(0,80000-len(w))))
with open(a.output,"w") as out:
 for voice in ("kal","slt","rms"):
  for pattern in ("clean","repeat","gaps","mixed"):
   windows=[]
   for i in range(8):
    w=fit(raw(voice,repeat_phrases[i] if pattern=="repeat" else phrases[i],[1.,.96,1.04,.93,1.06,1.,.98,1.02][i]*(1.035 if pattern=="repeat" else 1.0)))
    if pattern=="gaps" and i in (0,2):w=np.zeros(80000,np.float32)
    if pattern=="mixed" and i==3:
     # Sudden voice switch within an enrollment window.
     other="rms" if voice=="slt" else "slt"
     w=np.concatenate((w[:40000],fit(raw(other,phrases[i],1.0))[:40000]))
    windows.append(w)
    row(out,voice+"-"+pattern,pattern,voice,i,w)
   recording=np.concatenate(windows)
   for i in range(5):
    row(out,voice+"-"+pattern+"-8s",pattern,voice,i,recording[i*128000:(i+1)*128000])
   for i in range(4):
    row(out,voice+"-"+pattern+"-10s",pattern,voice,i,recording[i*160000:(i+1)*160000])
