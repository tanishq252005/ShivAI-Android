"""Real public recordings for the emulator check, fetched at build time and never stored in the repository.
Voice Arena Monsoon hi-IN and en-IN (CC BY 4.0) and MUCS 2021 Hindi-English (CC BY-SA 4.0)."""
import pathlib,sys
import numpy as np
from compare_models import SETS,rows,reference,audio,spread
OUT=pathlib.Path(__file__).resolve().parents[1]/"app/src/androidTest/assets/real-speech";OUT.mkdir(parents=True,exist_ok=True)
lines=[]
for kind,dataset,total in SETS:
    n=0
    for row in rows(dataset,"test",[s+37 for s in spread(total-60,16)]):
        ref=reference(kind,row);x=audio(row)
        if len(ref)<6 or not 3*16000<=len(x)<=13*16000:continue
        name=f"{kind}-{n}";(OUT/(name+".pcm")).write_bytes((np.clip(x,-1,1)*32767).astype("<i2").tobytes())
        lines.append("\t".join((kind,name," ".join("/".join(w) for w in ref))));n+=1
        if n==10:break
(OUT/"references.tsv").write_text("\n".join(lines),encoding="utf-8");print(len(lines),"real clips")
