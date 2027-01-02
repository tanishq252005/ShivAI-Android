# Synthetic introduction set (TTS voices, not real people). Writes 16 kHz PCM + labels.
import subprocess,os,json,numpy as np,wave,tempfile
OUT='/tmp/ne/clips';os.makedirs(OUT,exist_ok=True)
COMMON=[("Rahul","राहुल"),("Priya","प्रिया"),("Arjun","अर्जुन"),("Rohan","रोहन"),("Neha","नेहा"),("Aditi","अदिति"),("Vikram","विक्रम"),("Sameer","समीर"),("Ananya","अनन्या"),("Karan","करण"),("Pooja","पूजा"),("Amit","अमित"),("Sneha","स्नेहा"),("Vivek","विवेक"),("Kavya","काव्या"),("Nikhil","निखिल"),("Divya","दिव्या"),("Rakesh","राकेश"),("Meera","मीरा"),("Aakash","आकाश")]
RARE=[("Tanishq","तनिष्क"),("Ishita","इशिता"),("Pranav","प्रणव"),("Harsh","हर्ष"),("Kunal","कुणाल"),("Shruti","श्रुति"),("Yash","यश"),("Ritika","रितिका"),("Gaurav","गौरव"),("Bhavna","भावना")]
OUTS=[("Oliver",None),("Sophia",None),("Daniel",None),("Emma",None),("Lucas",None)]
def tts(kind,voice,text):
    f=tempfile.mktemp(suffix=".wav")
    if kind=="flite":subprocess.run(["flite","-voice",voice,"-t",text,"-o",f],check=True,capture_output=True)
    else:subprocess.run(["espeak-ng","-v",voice,"-s","145","-w",f,text],check=True,capture_output=True)
    r=subprocess.run(["ffmpeg","-loglevel","error","-i",f,"-ar","16000","-ac","1","-f","s16le","-"],capture_output=True,check=True).stdout
    os.remove(f);return r
rows=[];k=0
def add(kind,voice,text,lang,expect,group,mention=False):
    global k
    name=f"c{k:04d}";open(f"{OUT}/{name}.pcm","wb").write(tts(kind,voice,text));k+=1
    rows.append(dict(id=name,voice=f"{kind}:{voice}",lang=lang,text=text,expect=expect,group=group,mention=mention))
EN_V=[("flite","kal"),("flite","slt"),("flite","awb"),("espeak","mb-us1"),("espeak","mb-in1")]
for group,names in (("common",COMMON),("rare",RARE),("outsider",OUTS)):
    for n,d in names:
        for kind,v in EN_V:
            add(kind,v,f"My name is {n}. I will send the report on Monday.","en",n,group)
        add("flite","rms",f"Hi everyone, I am {n} and I work in sales.","en",n,group)
        add("flite","kal",f"{n} is our new manager.","en",None,group,True)
        if d:
            for v in ("mb-in1","mb-in2"):add("espeak",v,f"मेरा नाम {d} है। मैं कल रिपोर्ट भेजूँगा।","hi",n,group)
            add("espeak","mb-in1",f"हाय, मैं {d} हूँ, मैं sales team में काम करता हूँ।","mix",n,group)
            add("espeak","mb-in2",f"कल {d} से बात करो, वो budget देखेगा।","mix",None,group,True)
json.dump(rows,open('/tmp/ne/labels.json','w'),ensure_ascii=False,indent=0);print(len(rows),"clips")
