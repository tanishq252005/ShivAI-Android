"""Fetch the exact user-supplied test-build model and Android library revisions."""
import hashlib
import io
import tarfile
import pathlib
import urllib.request
ROOT=pathlib.Path(__file__).resolve().parents[1]
HF="https://huggingface.co/"
SHRUTI=HF+"udgamlabs/Shruti-ONNX/resolve/main/hi/sherpa-onnx/"
M="app/src/main/assets/models/"
RELEASE="https://github.com/k2-fsa/sherpa-onnx/releases/download/"
FILES=[
    ("app/libs/sherpa-onnx-2.0.4.aar", RELEASE+"v2.0.4/sherpa-onnx-2.0.4.aar", "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc"),
    ("app/src/main/assets/models/silero_vad.onnx", RELEASE+"asr-models/silero_vad.onnx", "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6"),
    ("app/src/main/assets/models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx", RELEASE+"speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx", "98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5"),
    # Hindi: AI4Bharat IndicConformer, int8 ONNX.
    (M+"indic-hi.int8.onnx", HF+"daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8/resolve/a8ffc1367991f55519533c4f83f5bc383a7a35a4/model.int8.onnx", "00da0b531b40ca5e85047d228be4737d3d2b2a7c3b02cb47b43c74a512a7db3e"),
    (M+"indic-hi-tokens.txt", HF+"daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8/resolve/a8ffc1367991f55519533c4f83f5bc383a7a35a4/tokens.txt", "152e58dc9469feb8f74fb006245616ad7cd91b3f7a5ace72ec53f970db10c981"),
    # Hinglish: Shruti by Udgam Labs, sherpa-onnx build. The hash, not the branch, pins the file.
    (M+"shruti-preprocess.onnx", SHRUTI+"preprocess.onnx", "859b1bac985a6c0a9bff5b0ee520779e5ed14adbdcbe9188c664d3e918fb2203"),
    (M+"shruti-encode.onnx", SHRUTI+"encode.onnx", "7ea1ff910d43a70463bc1938cc8dc75438df851787de9bd0ada84c9d6e427754"),
    (M+"shruti-uncached-decode.onnx", SHRUTI+"uncached_decode.onnx", "e28312e760ac79dad7e28046ba4dabfb9b1adb6d8b01bef8059bd9c71b5242be"),
    (M+"shruti-cached-decode.onnx", SHRUTI+"cached_decode.onnx", "5bf4a6cd95a15bea7506f1bc6c159a42c4ef9a8ed3fc1239e66ee19de4e1b0b3"),
    (M+"shruti-tokens.txt", SHRUTI+"tokens.txt", "7dde32df5c450b1cc7440bd614625d9ba57aaedcb9c6d4dc0e3fedbca2f116c8"),
]
# English: NVIDIA Parakeet TDT-CTC 110M, int8 ONNX by sherpa-onnx.
PARAKEET=(RELEASE+"asr-models/sherpa-onnx-nemo-parakeet_tdt_transducer_110m-en-36000-int8.tar.bz2",{
    "encoder.int8.onnx":"0f35509ddeb9b39002fb077d979a9fe74f06eb0bc4dd5c34f512f82e5111d657","decoder.int8.onnx":"f7c331c5504c2e593c76ed22b728e3f554af6c4a383dde862e719ced08b1da19","joiner.int8.onnx":"bf7dff69e9f2cdbe9943d70da358f38b361c115ba0105bae7e908e0d6ec782f6","tokens.txt":"450e56bd2f036fe5b6aa821865838cc5aa9d8b0106134ce9a9ba0664abe6cd10"})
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
            with urllib.request.urlopen(request,timeout=600) as src,tmp.open("wb") as out:
                for data in iter(lambda:src.read(1048576),b""):out.write(data)
            if digest(tmp)!=expected:raise RuntimeError("Checksum mismatch: "+filename)
            tmp.replace(dest)
        finally:
            if tmp.exists():tmp.unlink()
    if digest(dest)!=expected:raise RuntimeError("Unexpected hash: "+filename)
    print("Verified",filename,dest.stat().st_size)
missing=[n for n in PARAKEET[1] if not (ROOT/M/("parakeet-"+n)).exists()]
if missing:
    with urllib.request.urlopen(urllib.request.Request(PARAKEET[0],headers={"User-Agent":"ShivAi-test-build/0.9"}),timeout=600) as src:
        with tarfile.open(fileobj=io.BytesIO(src.read()),mode="r:bz2") as archive:
            for member in archive.getmembers():
                name=pathlib.PurePosixPath(member.name).name
                if member.isfile() and name in missing:(ROOT/M/("parakeet-"+name)).write_bytes(archive.extractfile(member).read())
wrong=[]
for name,expected in PARAKEET[1].items():
    path=ROOT/M/("parakeet-"+name);found=digest(path)
    print("Verified" if found==expected else "Unexpected",name,found,path.stat().st_size)
    if found!=expected:wrong.append(name)
if wrong:raise RuntimeError("Unexpected Parakeet files: "+", ".join(wrong))
# Name boosting (SpeechTeam): the English model needs a piece list to spell hotwords with,
# made from its own tokens (longer pieces preferred), and a base hotwords file (empty: the
# app passes the likely names for each recording).
toks=[l.rsplit(" ",1)[0] for l in (ROOT/M/"parakeet-tokens.txt").read_text(encoding="utf-8").splitlines() if l.strip()]
vocab="".join(f"{t}\t{-1.0/(len(t.replace(chr(0x2581),''))+1):.4f}\n" for t in toks if not (t.startswith("<") and t.endswith(">")))
(ROOT/M/"parakeet-bpe.vocab").write_text(vocab,encoding="utf-8")
(ROOT/M/"parakeet-hotwords.txt").write_text("",encoding="utf-8")
print("Wrote parakeet-bpe.vocab and parakeet-hotwords.txt for name boosting")
