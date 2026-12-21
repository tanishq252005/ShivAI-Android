"""Can three small models together handle Hindi, English and Hinglish with no language setting?
Shruti hears both languages and spells English in English: it routes and gives spelling.
IndicConformer hears Hindi and Hinglish best. Parakeet hears English best."""
import re,subprocess,sys
sys.argv=[sys.argv[0]]
from compare_models import *
latin=lambda w:bool(re.fullmatch(r"[a-z0-9_]+",w))
def align(a,b):
    n,m=len(a),len(b);d=[[0]*(m+1) for _ in range(n+1)]
    for i in range(n+1):d[i][0]=i
    for j in range(m+1):d[0][j]=j
    for i in range(1,n+1):
        for j in range(1,m+1):d[i][j]=min(d[i-1][j]+1,d[i][j-1]+1,d[i-1][j-1]+(0 if close(a[i-1],b[j-1]) else 1.1))
    i,j=n,m;out=[]
    while i and j:
        if d[i][j]==d[i-1][j-1]+(0 if close(a[i-1],b[j-1]) else 1.1):out.append((i-1,j-1));i-=1;j-=1
        elif d[i][j]==d[i-1][j]+1:i-=1
        else:j-=1
    return out[::-1]
def spell(hindi,mixed):
    a,b=clean(hindi),clean(mixed);out=list(a)
    for i,j in align(a,b):
        if latin(b[j]) and not latin(a[i]) and close(a[i],b[j]):out[i]=b[j]
    return out
def share(t):w=clean(t);return sum(map(latin,w))/max(1,len(w))
S,I,P=shruti(),MODELS["indic-120m"](),parakeet()
small=None
try:small=parakeet(SMALL)
except Exception as e:print("small parakeet unavailable",e)
for kind,dataset,total in SETS:
    got={}
    for i,row in enumerate(rows(dataset,"test",spread(total,24))):
        ref=reference(kind,row)
        if not ref:continue
        x=audio(row)
        if len(x)>28*16000 or len(x)<8000:continue
        s,h,p=S(x,kind),I(x,kind),P(x,kind);l=share(s);half="confirm" if (i//5)%2 else "choose";mix=spell(h,s)
        out={"shruti":clean(s),"indic":clean(h),"parakeet":clean(p),"spelled":mix}
        if small:out["parakeet-110m"]=clean(small(x,kind))
        for t in(.7,.8,.9,.97):
            out[f"auto{t}"]=clean(p) if l>=t else mix
        for k,w in out.items():
            g=got.setdefault((k,half),[0,0,0]);g[0]+=len(ref);g[1]+=dist(ref,w,strict);g[2]+=dist(ref,w,sound)
        g=got.setdefault(("latin-share",half),[0,0,0]);g[0]+=100;g[1]+=100*(l>=.8);g[2]+=100*l
        if kind=="hinglish" and i%10==0:print("TEXT |",row["transcript"],"| S:",s,"| I:",h,"| MIX:"," ".join(mix))
    for (k,half),(n,a,b) in sorted(got.items()):print(f"SCORE {kind} {k} {half} strict={100*a/n:.1f}% sound={100*b/n:.1f}%")
