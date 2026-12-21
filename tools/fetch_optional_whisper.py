"""Fetch the immutable experimental Whisper Small model outside APK assets.
Requires network access to the model publisher; no credentials needed."""
from pathlib import Path
import hashlib
import urllib.request

REVISION="fb5ed9369c26eaf08392504d8446da431e0fffb9"
NAME="ggml-small-q5_1.bin"
SHA="ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb"
SIZE=190085487
OUT=Path(__file__).resolve().parents[1]/"build"/"optional-models"/NAME
URL=f"https://huggingface.co/ggerganov/whisper.cpp/resolve/{REVISION}/{NAME}"

def valid(path):
    if not path.is_file() or path.stat().st_size!=SIZE:return False
    digest=hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda:source.read(1024*1024),b""):digest.update(chunk)
    return digest.hexdigest()==SHA

def main():
    if valid(OUT):
        print("Verified existing optional model:",OUT);return
    OUT.parent.mkdir(parents=True,exist_ok=True)
    stage=OUT.with_suffix(".partial")
    try:
        count=0
        with urllib.request.urlopen(URL,timeout=120) as source,stage.open("wb") as target:
            for block in iter(lambda:source.read(1024*1024),b""):
                count+=len(block)
                if count>SIZE:raise ValueError("Unexpected pack size")
                target.write(block)
        if not valid(stage):raise ValueError("Model checksum or size mismatch")
        stage.replace(OUT)
        print("Verified optional model:",OUT)
    finally:stage.unlink(missing_ok=True)
if __name__=="__main__":main()
