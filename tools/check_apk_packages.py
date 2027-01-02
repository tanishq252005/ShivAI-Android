"""Verify native ABI and exact model payloads in full or compact APKs."""
import argparse
import hashlib
import json
import pathlib
import shutil
import struct
import zipfile

ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
REQUIRED = ("en-in.zip", "hi-in.zip", "silero_vad.onnx",
            "3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx", "indic-hi.int8.onnx", "indic-hi-tokens.txt",
            "shruti-preprocess.onnx", "shruti-encode.onnx", "shruti-uncached-decode.onnx", "shruti-cached-decode.onnx", "shruti-tokens.txt",
            "parakeet-encoder.int8.onnx", "parakeet-decoder.int8.onnx", "parakeet-joiner.int8.onnx", "parakeet-tokens.txt",
            # Name listening (hotword boosting) for the English model: a word list and an empty hotword file.
            "parakeet-bpe.vocab", "parakeet-hotwords.txt")

def digest(stream):
    sha = hashlib.sha256()
    for block in iter(lambda: stream.read(1024*1024), b""):
        sha.update(block)
    return sha.hexdigest()

def load_alignment(data):
    """Smallest PT_LOAD alignment of a little-endian ELF64 library."""
    if data[:6]!=b"\x7fELF\x02\x01":raise ValueError("not a 64-bit little-endian ELF library")
    offset=struct.unpack_from("<Q",data,32)[0];size,count=struct.unpack_from("<HH",data,54)
    found=[struct.unpack_from("<Q",data,offset+i*size+48)[0] for i in range(count)
           if struct.unpack_from("<I",data,offset+i*size)[0]==1]
    if not found:raise ValueError("no loadable segments")
    return min(found)

def check_packages(root,compact=False):
    output=root/"app/build/outputs/apk/debug"
    models=root/"app/src/main/assets/models"
    required=tuple(n for n in REQUIRED if not compact or n!="hi-in.zip")
    expected={}
    for name in required:
        with (models/name).open("rb") as src:expected[name]=digest(src)
    report={"variant":"compact" if compact else "full",
            "model_bytes":sum((models/n).stat().st_size for n in required),"apks":{}}
    for abi in ABIS:
        apk=output/f"app-{abi}-debug.apk"
        if not apk.is_file():raise ValueError(f"Missing {abi} split: {apk}")
        with zipfile.ZipFile(apk) as package:
            names=package.namelist()
            actual_models={n.removeprefix("assets/models/") for n in names if n.startswith("assets/models/") and not n.endswith("/")}
            if actual_models!=set(required):raise ValueError(f"{apk.name}: wrong model payload: {actual_models ^ set(required)}")
            native={x.split("/")[1] for x in names if x.startswith("lib/") and x.endswith(".so")}
            if native!={abi}:raise ValueError(f"{apk.name}: unexpected native architectures {native}")
            for lib in ("libsherpa-onnx-jni.so","libvosk.so"):
                if f"lib/{abi}/{lib}" not in names:raise ValueError(f"{apk.name}: missing {lib}")
            # Google Play requires 16 KB memory-page support on 64-bit devices.
            if abi in ("arm64-v8a","x86_64"):
                for lib in (n for n in names if n.startswith("lib/") and n.endswith(".so")):
                    try:align=load_alignment(package.read(lib))
                    except (ValueError,struct.error) as error:raise ValueError(f"{apk.name}: {lib}: {error}")
                    if align<16384:raise ValueError(f"{apk.name}: {lib} supports only {align}-byte pages; 16384 required")
            for name,sha in expected.items():
                with package.open("assets/models/"+name) as file:
                    if digest(file)!=sha:raise ValueError(f"{apk.name}: model hash mismatch {name}")
            report["apks"][abi]={"file":apk.name,"bytes":apk.stat().st_size,
                "native_libraries":len([x for x in names if x.startswith("lib/") and x.endswith(".so")])}
    tests=root/"app/build/outputs/apk/androidTest/debug"
    candidates=[tests/"app-x86_64-debug-androidTest.apk",tests/"app-debug-androidTest.apk"]
    test=next((p for p in candidates if p.is_file()),None)
    if test is None:raise ValueError("Missing x86_64-compatible instrumented test APK")
    # Only the compact TEST APK contains Hindi import evidence; never the phone APK.
    if compact:
        with zipfile.ZipFile(test) as package,(models/"hi-in.zip").open("rb") as hindi:
            with package.open("assets/hi-in.zip") as asset:
                if digest(asset)!=digest(hindi):raise ValueError("Compact QA pack hash mismatch")
    return report,test

def main():
    parser=argparse.ArgumentParser();parser.add_argument("--compact",action="store_true");args=parser.parse_args()
    root=pathlib.Path(__file__).resolve().parents[1]
    try:report,test=check_packages(root,args.compact)
    except (OSError,ValueError,KeyError,zipfile.BadZipFile) as error:raise SystemExit(str(error))
    for abi,entry in report["apks"].items():print(f"{abi}: {entry['bytes']/1_000_000:.1f} MB, {report['variant']} model payload verified")
    out=root/"build/qa-packaging";out.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(test,out/"app-debug-androidTest.apk")
    (out/"apk-size-report.json").write_text(json.dumps(report,indent=2)+"\n")
if __name__=="__main__":main()
