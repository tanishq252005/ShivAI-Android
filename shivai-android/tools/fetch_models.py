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
