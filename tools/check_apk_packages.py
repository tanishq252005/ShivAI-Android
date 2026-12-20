"""Verify ABI-specific APKs retain every offline model; record real file sizes."""
import hashlib
import json
import pathlib
import shutil
import zipfile

root = pathlib.Path(__file__).resolve().parents[1]
output = root / "app/build/outputs/apk/debug"
models = root / "app/src/main/assets/models"
abis = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
required = ("en-in.zip", "hi-in.zip", "ggml-base-q5_1.bin", "silero_vad.onnx",
            "3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx")
def digest(stream):
    sha = hashlib.sha256()
    for block in iter(lambda: stream.read(1024*1024), b""):
        sha.update(block)
    return sha.hexdigest()
expected = {}
for name in required:
    with (models/name).open("rb") as src:
        expected[name] = digest(src)
report = {"model_bytes": sum((models/n).stat().st_size for n in required), "apks": {}}
for abi in abis:
    apk = output / f"app-{abi}-debug.apk"
    if not apk.is_file():
        raise SystemExit(f"Missing {abi} split: {apk}")
    with zipfile.ZipFile(apk) as package:
        names = package.namelist()
        native = {x.split("/")[1] for x in names if x.startswith("lib/") and x.endswith(".so")}
        if native != {abi}:
            raise SystemExit(f"{apk.name}: unexpected native architectures {native}")
        for lib in ("libshivai_whisper.so", "libvosk.so"):
            if f"lib/{abi}/{lib}" not in names:
                raise SystemExit(f"{apk.name}: missing {lib}")
        for name, sha in expected.items():
            with package.open("assets/models/"+name) as file:
                if digest(file) != sha:
                    raise SystemExit(f"{apk.name}: model hash mismatch {name}")
        report["apks"][abi] = {"file": apk.name, "bytes": apk.stat().st_size,
                              "native_libraries": len([x for x in names if x.startswith("lib/") and x.endswith(".so")])}
        print(f"{abi}: {apk.stat().st_size / 1_000_000:.1f} MB, all offline models verified")
# Instrumentation APK filenames differ across AGP versions; select an exact
# x86_64-specific test APK or the universal test APK, never a different ABI.
tests = root / "app/build/outputs/apk/androidTest/debug"
candidates = [tests/"app-x86_64-debug-androidTest.apk",tests/"app-debug-androidTest.apk"]
test = next((p for p in candidates if p.is_file()), None)
if test is None:
    raise SystemExit("Missing x86_64-compatible instrumented test APK: "+str(list(tests.glob("*.apk"))))
out = root / "build/qa-packaging"
out.mkdir(parents=True, exist_ok=True)
shutil.copyfile(test, out/"app-debug-androidTest.apk")
(out/"apk-size-report.json").write_text(json.dumps(report, indent=2)+"\n")
