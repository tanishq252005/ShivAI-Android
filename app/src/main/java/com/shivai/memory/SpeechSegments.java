package com.shivai.memory;

import java.io.*;
import java.util.*;
import org.json.*;

/** Buffers only one utterance at a time; temporary PCM is removed after processing. */
final class SpeechSegments implements AutoCloseable {
    static final int MAX_BYTES=18*16000*2;
    static final class Segment {
        final File pcm; final long seconds; final String fastText; final double[] voice; final int frames;
        Segment(File p,long s,String t,double[] v,int f){pcm=p;seconds=s;fastText=t;voice=v;frames=f;}
    }
    final File dir;
    final boolean retainAudio;
    final ByteArrayOutputStream audio=new ByteArrayOutputStream(128000);
    final List<Segment> items=new ArrayList<>();
    int loudSamples=0;
    SpeechSegments(File d, boolean retain)throws IOException{dir=d;retainAudio=retain;if(retain&&!dir.mkdirs())throw new IOException("Cannot prepare temporary audio");}
    void append(byte[] data,int len){
        int even=len-(len%2);
        if(retainAudio)audio.write(data,0,even);
        if(retainAudio){
            long power=0;int n=even/2;for(int i=0;i<even;i+=2){int a=(short)((data[i]&255)|((data[i+1]&255)<<8));power+=(long)a*a;}
            if(n>0&&Math.sqrt((double)power/n)>140)loudSamples+=n;
        }
    }
    boolean full(){return retainAudio&&audio.size()>=MAX_BYTES;}
    void finish(String json,long seconds)throws Exception{
        JSONObject j=new JSONObject(json);String fast=j.optString("text").trim();
        JSONArray a=j.optJSONArray("spk");int frames=j.optInt("spk_frames",0);double[] voice=null;
        if(a!=null&&frames>=50){voice=new double[a.length()];for(int i=0;i<voice.length;i++)voice[i]=a.getDouble(i);voice=SpeakerMath.normalize(voice);}
        // Nonempty Vosk result or at least ~0.6 s of audible sound (for names/words
        // missed by Vosk). Silence is not sent to Whisper.
        File file=null;
        boolean hasAudio=retainAudio&&audio.size()>=16000&&(!fast.isEmpty()||loudSamples>=9600);
        if(hasAudio){file=new File(dir,"segment-"+items.size()+".pcm");try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){audio.writeTo(out);}}
        if(hasAudio||!fast.isEmpty())items.add(new Segment(file,seconds,fast,voice,frames));
        audio.reset();loudSamples=0;
    }
    @Override public void close(){for(Segment s:items)if(s.pcm!=null)s.pcm.delete();Models.remove(dir);}
}
