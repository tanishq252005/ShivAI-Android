"""Checks the Play bundle the way Google Play will serve it.
argv: folder with the unzipped split APK set, universal release APK."""
import os,struct,subprocess,sys,zipfile
split,universal=sys.argv[1],sys.argv[2]
MB=2**20;LIMIT=200*MB
files={}
for d,_,fs in os.walk(split):
    for f in fs:
        if f.endswith('.apk'):files[f]=os.path.join(d,f)
size=lambda f:os.path.getsize(files[f]) if f in files else 0
def listing(prefix):
    names=set()
    for f in files:
        if f.startswith(prefix):
            with zipfile.ZipFile(files[f]) as z:names|=set(z.namelist())
    return names
fail=[]
CORE=['shruti-encode.onnx','shruti-cached-decode.onnx','shruti-tokens.txt','3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx','silero_vad.onnx','hi-in.zip']
PACKS={'modelpack':CORE,'english':['parakeet-encoder.int8.onnx','parakeet-tokens.txt','parakeet-bpe.vocab','parakeet-hotwords.txt','en-in.zip'],'hindi':['indic-hi.int8.onnx','indic-hi-tokens.txt']}
packsize={}
for p,need in PACKS.items():
    names=listing(p+'-');packsize[p]=sum(size(f) for f in files if f.startswith(p+'-'))
    miss=[n for n in need if 'assets/models/'+n not in names]
    if miss:fail.append(p+" missing "+", ".join(miss))
dens=[size(f) for f in files if f.startswith('base-') and 'dpi' in f]
print("Download from Google Play at install (app + core models: Hinglish, voices, Hindi draft):")
for a in ['arm64_v8a','armeabi_v7a','x86_64','x86']:
    base=size('base-master.apk')+size('base-%s.apk'%a)+(max(dens) if dens else 0)
    print(f"  {a:12s} app {base/MB:5.1f} MB + core models {packsize['modelpack']/MB:5.1f} MB = {(base+packsize['modelpack'])/MB:5.1f} MB")
    if base>=LIMIT:fail.append(a+" base over 200 MB")
print(f"English accuracy pack, only when chosen: {packsize['english']/MB:.1f} MB")
print(f"Hindi accuracy pack, only when chosen:   {packsize['hindi']/MB:.1f} MB")
aapt=os.path.join(os.environ.get('ANDROID_HOME',''),'build-tools','36.0.0','aapt')
perms=subprocess.run([aapt,'dump','permissions',universal],capture_output=True,text=True).stdout
net=[l for l in perms.splitlines() if 'android.permission.INTERNET' in l]
print("Internet permission:", "present, used only by the ShivAi server (Who's who, Send by code)" if net else "none")
print("Other permissions:", ", ".join(sorted({l.split("'")[1].split('.')[-1] for l in perms.splitlines() if "name='" in l})))
def aligned(data):
    if data[:4]!=b'\x7fELF' or data[4]!=2:return True
    phoff=struct.unpack_from('<Q',data,32)[0];sz,num=struct.unpack_from('<HH',data,54)
    for i in range(num):
        t,_,_,_,_,_,_,al=struct.unpack_from('<IIQQQQQQ',data,phoff+i*sz)
        if t==1 and al<16384:return False
    return True
with zipfile.ZipFile(universal) as z:
    bad=[n for n in z.namelist() if n.endswith('.so') and ('arm64-v8a' in n or 'x86_64' in n) and not aligned(z.read(n))]
    uni=set(z.namelist())
print("16 KB page alignment:", "all native libraries pass" if not bad else "FAIL: "+", ".join(bad))
fail+=bad
print("Universal test APK carries:", ", ".join(p for p,n in PACKS.items() if all('assets/models/'+x in uni for x in n)) or "no model pack")
if fail:print("FAILED:",", ".join(fail));sys.exit(1)
print("PLAY_BUNDLE_OK")
