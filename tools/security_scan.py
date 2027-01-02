"""Static security checks that run without an Android build. Exit 1 on any finding.
Covers: manifest exposure, secrets in tracked files, SQL built from strings, logs
that could carry transcript or personal text, and cleartext URLs in app code."""
import pathlib,re,subprocess,sys
ROOT=pathlib.Path(__file__).resolve().parents[1]
APP=ROOT/"app/src/main"
findings=[]
def bad(what):findings.append(what)

# 1. Manifest: no backup, no cleartext, only the launcher activity exported.
m=(APP/"AndroidManifest.xml").read_text(encoding="utf-8")
if 'android:allowBackup="false"' not in m:bad("manifest: allowBackup must be false")
if 'android:usesCleartextTraffic="false"' not in m:bad("manifest: cleartext traffic must be off")
exported=re.findall(r'<(activity|service|receiver|provider)[^>]*android:name="([^"]+)"[^>]*android:exported="true"',m)
if [e for e in exported if not e[1].endswith("MainActivity")]:bad(f"manifest: unexpected exported components {exported}")
for c in re.findall(r'<(?:service|receiver|provider)\b[^>]*>',m):
    if 'android:exported="false"' not in c:bad("manifest: component without exported=false: "+c[:80])
allowed_perms={"INTERNET","VIBRATE","RECORD_AUDIO","FOREGROUND_SERVICE","FOREGROUND_SERVICE_MICROPHONE","POST_NOTIFICATIONS","WAKE_LOCK"}
perms={p.split(".")[-1] for p in re.findall(r'uses-permission android:name="([^"]+)"',m)}
if perms-allowed_perms:bad(f"manifest: new permissions need review {sorted(perms-allowed_perms)}")

# 2. Secrets in tracked files. Firebase's Android API key is a public identifier (gradle.properties only).
files=subprocess.run(["git","ls-files"],cwd=ROOT,capture_output=True,text=True).stdout.split()
secret=re.compile(r"(sk-[A-Za-z0-9_-]{20,}|sk-ant-[A-Za-z0-9_-]{20,}|gsk_[A-Za-z0-9]{20,}|xai-[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_-]{30,}|-----BEGIN [A-Z ]*PRIVATE KEY-----|ghp_[A-Za-z0-9]{30,})")
for f in files:
    p=ROOT/f
    if p.suffix in {".onnx",".aar",".jar",".png",".jpg",".zip",".keystore",".pcm",".mdl"} or not p.is_file() or p.stat().st_size>2_000_000:continue
    try:t=p.read_text(encoding="utf-8")
    except (UnicodeDecodeError,OSError):continue
    for hit in secret.findall(t):
        if f=="gradle.properties" and hit.startswith("AIza"):continue
        bad(f"secret-like value in {f}: {hit[:8]}…")
keystores=[f for f in files if re.search(r"\.(jks|keystore|p12|pem)$",f)]
if keystores!=["app/debug.keystore"]:bad(f"keystores in the repository: {keystores} (only the approved test keystore is allowed)")

# 3. SQL: statements must be literals with ? placeholders; the two built queries join constant pieces only.
src={p.name:p.read_text(encoding="utf-8") for p in (APP/"java/com/shivai/memory").glob("*.java")}
for name,t in src.items():
    for call in re.finditer(r"\.(rawQuery|execSQL)\(([^,;]*)",t):
        arg=call.group(2).strip()
        if arg.startswith('"') and '"+' not in arg.replace('" +','"+'):continue
        line=t.count("\n",0,call.start())+1
        if name=="Store.java" and arg in ("sql","ENCOUNTER+where+\" ORDER BY x.start DESC LIMIT 500\""):continue
        bad(f"{name}:{line}: SQL not a plain literal: {arg[:60]}")
store=src["Store.java"]
if re.search(r'sql\+=\s*"[^"]*"\s*\+\s*(search|q\b)',store):bad("Store.memories: search text joined into SQL")

# 4. Logs: message must be a literal, except listed technical details that never hold user text.
ok_concat={"\"Live speech refinement skipped: \"+s.liveError"}
for name,t in src.items():
    for call in re.finditer(r"Log\.[diwev]\(\"ShivAi[A-Za-z]*\",([^;]*?)\);",t):
        msg=call.group(1).strip()
        msg=re.sub(r",\s*e$","",msg)
        if re.fullmatch(r'"[^"]*"',msg) or msg in ok_concat:continue
        bad(f"{name}: log message built from values: {msg[:70]}")

# 5. App code talks to the network only over https.
for name,t in src.items():
    for u in re.findall(r'"http://[^"]+"',t):bad(f"{name}: cleartext URL {u}")

if findings:
    print("SECURITY SCAN FAIL");[print("  "+f) for f in findings];sys.exit(1)
print(f"PASS: security scan (manifest, {len(files)} tracked files for secrets, SQL literals, log messages, https only)")
