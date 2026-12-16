"""Download original model packs from Alpha Cephei and verify exact build hashes."""
import hashlib, pathlib, urllib.request, zipfile
ROOT=pathlib.Path(__file__).resolve().parents[1]/"app/src/main/assets/models"
ROOT.mkdir(parents=True,exist_ok=True)
packs={
    "en-in":("vosk-model-small-en-in-0.4.zip","20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7"),
    "hi-in":("vosk-model-small-hi-0.22.zip","7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48"),
    "spk":("vosk-model-spk-0.4.zip","a74d8f51144484813e16af689bb0f916b7a111e2347f467c4933c1166097b5a7")
}
for key,(filename,digest) in packs.items():
    dest=ROOT/(key+".zip")
    if not dest.exists():
        temp=dest.with_suffix(".partial")
        with urllib.request.urlopen("https://alphacephei.com/vosk/models/"+filename,timeout=120) as src, temp.open("wb") as dst:
            while True:
                b=src.read(1024*1024)
                if not b: break
                dst.write(b)
        if hashlib.sha256(temp.read_bytes()).hexdigest()!=digest:
            temp.unlink()
            raise RuntimeError("Model hash mismatch: "+filename)
        temp.replace(dest)
    if hashlib.sha256(dest.read_bytes()).hexdigest()!=digest:
        raise RuntimeError("Unexpected model hash: "+str(dest))
    with zipfile.ZipFile(dest) as z:
        if z.testzip(): raise RuntimeError("Corrupt model: "+str(dest))
    print("Verified",dest.name,dest.stat().st_size)

# Whisper Base multilingual, 5-bit quantized GGML. Pin the Hugging Face file
# revision and SHA-256 (the reported LFS object ID); verify before use.
import subprocess
whisper_name="ggml-base-q5_1.bin"
whisper_url="https://huggingface.co/ggerganov/whisper.cpp/resolve/f281eb45af861ab5e5297d23694b7d46e090c02c/"+whisper_name
whisper_hash="422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"
whisper_size=59707625
target=ROOT/whisper_name
def digest_file(path):
    h=hashlib.sha256()
    with path.open("rb") as src:
        for buf in iter(lambda:src.read(1024*1024),b""):h.update(buf)
    return h.hexdigest()
if not target.exists():
    tmp=target.with_suffix(".partial")
    try:
        with urllib.request.urlopen(whisper_url,timeout=180) as src,tmp.open("wb") as out:
            for buf in iter(lambda:src.read(1024*1024),b""):out.write(buf)
        if tmp.stat().st_size!=whisper_size or digest_file(tmp)!=whisper_hash:raise RuntimeError("Whisper model checksum mismatch")
        tmp.replace(target)
    finally:
        if tmp.exists():tmp.unlink()
if target.stat().st_size!=whisper_size or digest_file(target)!=whisper_hash:raise RuntimeError("Whisper model checksum mismatch")
print("Verified",target.name,target.stat().st_size)
project=pathlib.Path(__file__).resolve().parents[1]
upstream=project/"third_party"/"whisper.cpp"
revision="a8d002cfd879315632a579e73f0148d06959de36"
if not upstream.exists():
    upstream.parent.mkdir(parents=True,exist_ok=True)
    subprocess.run(["git","clone","--depth","1","--branch","v1.7.6","https://github.com/ggml-org/whisper.cpp.git",str(upstream)],check=True)
head=subprocess.check_output(["git","-C",str(upstream),"rev-parse","HEAD"],text=True).strip()
if head!=revision:raise RuntimeError("Unexpected whisper.cpp source revision: "+head)
licenses=project/"app/src/main/assets/licenses"
(licenses/"Whisper-cpp-MIT.txt").write_bytes((upstream/"LICENSE").read_bytes())
print("Verified whisper.cpp source",head)
