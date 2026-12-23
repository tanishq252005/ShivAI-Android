"""Checks the Play bundle the way Google Play will serve it.
argv: folder with the unzipped split APK set, universal release APK."""
import os,sys,zipfile
split,universal=sys.argv[1],sys.argv[2]
LIMIT=200*1024*1024
files={}
for d,_,fs in os.walk(split):
    for f in fs:
        if f.endswith('.apk'):files[f]=os.path.getsize(os.path.join(d,f))
base={f:s for f,s in files.items() if f.startswith('base-')}
pack={f:s for f,s in files.items() if f.startswith('modelpack')}
abis=['arm64_v8a','armeabi_v7a','x86_64','x86']
dens=[s for f,s in base.items() if 'dpi' in f]
fail=[]
print("Base module download per phone type (Play limit 200 MB):")
for a in abis:
    size=base.get('base-master.apk',0)+base.get('base-%s.apk'%a,0)+(max(dens) if dens else 0)
    print(f"  {a:12s} {size/2**20:6.1f} MB")
    if size>=LIMIT:fail.append(a)
print(f"Model pack (delivered with the install): {sum(pack.values())/2**20:.1f} MB in {len(pack)} file(s)")
if not pack:fail.append("no model pack in the bundle")
with zipfile.ZipFile(universal) as z:
    names=set(z.namelist())
need=['assets/models/indic-hi.int8.onnx','assets/models/parakeet-encoder.int8.onnx','assets/models/shruti-encode.onnx',
      'assets/models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx','assets/models/silero_vad.onnx',
      'assets/models/en-in.zip','assets/models/hi-in.zip','assets/notes-model.tsv']
missing=[n for n in need if n not in names]
print("Release APK has every model:", "yes" if not missing else "NO, missing "+", ".join(missing))
fail+=missing
import subprocess
aapt=os.path.join(os.environ.get('ANDROID_HOME',''),'build-tools','36.0.0','aapt')
perms=subprocess.run([aapt,'dump','permissions',universal],capture_output=True,text=True).stdout
net=[l for l in perms.splitlines() if 'INTERNET' in l or 'NETWORK' in l]
print("Network permission:", "none (fully offline)" if not net else "PRESENT: "+"; ".join(net))
if net:fail.append("network permission")
# Google Play requires 16 KB page-aligned native libraries for 64-bit phones.
import struct
def aligned(data):
    if data[:4]!=b'\x7fELF' or data[4]!=2:return True
    phoff=struct.unpack_from('<Q',data,32)[0];size,num=struct.unpack_from('<HH',data,54)
    for i in range(num):
        t,_,_,_,_,_,_,al=struct.unpack_from('<IIQQQQQQ',data,phoff+i*size)
        if t==1 and al<16384:return False
    return True
with zipfile.ZipFile(universal) as z:
    bad=[n for n in z.namelist() if n.endswith('.so') and ('arm64-v8a' in n or 'x86_64' in n) and not aligned(z.read(n))]
print("16 KB page alignment:", "all native libraries pass" if not bad else "FAIL: "+", ".join(bad))
fail+=bad
if fail:print("FAILED:",", ".join(fail));sys.exit(1)
print("PLAY_BUNDLE_OK")
