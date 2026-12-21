"""Fetch the exact user-supplied test-build model and Android library revisions."""
import hashlib
import pathlib
import urllib.request
ROOT=pathlib.Path(__file__).resolve().parents[1]
RELEASE="https://github.com/k2-fsa/sherpa-onnx/releases/download/"
FILES=[
    ("app/libs/sherpa-onnx-2.0.4.aar", RELEASE+"v2.0.4/sherpa-onnx-2.0.4.aar", "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc"),
    ("app/src/main/assets/models/silero_vad.onnx", RELEASE+"asr-models/silero_vad.onnx", "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6"),
    ("app/src/main/assets/models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx", RELEASE+"speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx", "98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5"),
]
def digest(p):
    h=hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda:f.read(1048576),b""):h.update(chunk)
    return h.hexdigest()
for filename,url,expected in FILES:
    dest=ROOT/filename
    dest.parent.mkdir(parents=True,exist_ok=True)
    if not dest.exists():
        tmp=dest.with_suffix(dest.suffix+".partial")
        try:
            request=urllib.request.Request(url,headers={"User-Agent":"ShivAi-test-build/0.8"})
            with urllib.request.urlopen(request,timeout=180) as src,tmp.open("wb") as out:
                for data in iter(lambda:src.read(1048576),b""):out.write(data)
            if digest(tmp)!=expected:raise RuntimeError("Checksum mismatch: "+filename)
            tmp.replace(dest)
        finally:
            if tmp.exists():tmp.unlink()
    if digest(dest)!=expected:raise RuntimeError("Unexpected hash: "+filename)
    print("Verified",filename,dest.stat().st_size)

