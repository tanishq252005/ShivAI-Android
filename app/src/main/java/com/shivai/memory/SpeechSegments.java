package com.shivai.memory;

import java.io.*;
import java.util.*;
import org.json.*;

/** Buffers only one utterance at a time; temporary PCM is removed after processing. */
final class SpeechSegments implements AutoCloseable {
    static final int MAX_BYTES=18*16000*2;
    static final class Segment {
        final File pcm; final long seconds; final String fastText; final double[] voice; final int frames; final double mean, lowest; final int words; volatile String liveText,reviewText,liveError; volatile boolean liveDone;
        Segment(File p,long s,String t,double[] v,int f,double m,double l,int w){pcm=p;seconds=s;fastText=t;voice=v;frames=f;mean=m;lowest=l;words=w;}
    }
    final File dir;
    static String currentText(Segment s){String t=s.liveText;return t==null?s.fastText:t;}
    static String decodeLanguage(String language){return Models.AUTO.equals(language)?"auto":Models.HI.equals(language)?"hi":"en";}
    final boolean retainAudio; final String mode;
    final ByteArrayOutputStream audio=new ByteArrayOutputStream(128000);
    final List<Segment> items=new ArrayList<>();
    int loudSamples=0; boolean retentionWarning;
    SpeechSegments(File d, String mode)throws IOException{dir=d;this.mode=mode;retainAudio=!TranscriptPolicy.FAST.equals(mode);if(retainAudio&&!dir.mkdirs())throw new IOException("Cannot prepare temporary audio");}
    void append(byte[] data,int len){
        int even=len-(len%2);
        if(retainAudio)audio.write(data,0,even);
        if(retainAudio){
            long power=0;int n=even/2;for(int i=0;i<even;i+=2){int a=(short)((data[i]&255)|((data[i+1]&255)<<8));power+=(long)a*a;}
            if(n>0&&Math.sqrt((double)power/n)>140)loudSamples+=n;
        }
    }
    boolean full(){return retainAudio&&audio.size()>=(TranscriptPolicy.ACCURATE.equals(mode)?8*16000*2:MAX_BYTES);}
    String finish(String json,long seconds,LocalVoice.Features features)throws Exception{
        JSONObject j=new JSONObject(json);String fast=j.optString("text").trim();
        JSONArray confidence=j.optJSONArray("result"); double sum=0,lowest=1;int words=0;
        if(confidence!=null)for(int i=0;i<confidence.length();i++){JSONObject w=confidence.optJSONObject(i);if(w!=null&&w.has("conf")){double score=w.optDouble("conf",0);sum+=score;lowest=Math.min(lowest,score);words++;}}
        double mean=words==0?0:sum/words;if(words==0)lowest=0;
        int frames=features.frames();double[] voice=features.vector;
        // Keep recognized words even if VAD misses them. With VAD, unrecognized
        // audio is eligible for refinement only when actual speech was detected.
        File file=null;
        boolean likelySpeech=features.vadAvailable?features.speechSamples>=9600:loudSamples>=9600;
        boolean hasAudio=retainAudio&&audio.size()>=16000&&(!fast.isEmpty()||likelySpeech);
        if(hasAudio&&TranscriptPolicy.shouldRefine(mode,fast,mean,lowest,words)){
            if(dir.getUsableSpace()<64L*1024*1024+audio.size())retentionWarning=true;
            else{file=new File(dir,"segment-"+items.size()+".pcm");try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){audio.writeTo(out);}
                catch(IOException e){file.delete();file=null;retentionWarning=true;}}
        }
        if(hasAudio||!fast.isEmpty())items.add(new Segment(file,seconds,fast,voice,frames,mean,lowest,words));
        audio.reset();loudSamples=0;return fast;
    }
    boolean hasRetainedAudio(){for(Segment item:items)if(item.pcm!=null&&item.pcm.isFile())return true;return false;}
    // Limit the optional Balanced pass to three local utterances; prioritize introductions.
    void boundRefinement(){
        if(!TranscriptPolicy.BALANCED.equals(mode))return;
        List<Segment> candidates=new ArrayList<>();for(Segment s:items)if(s.pcm!=null&&s.pcm.isFile())candidates.add(s);
        Collections.sort(candidates,(a,b)->Integer.compare(priority(b),priority(a)));
        for(int i=3;i<candidates.size();i++)candidates.get(i).pcm.delete();
    }
    private static int priority(Segment s){
        String t=s.fastText.toLowerCase(Locale.ROOT);
        if(NameDetector.find(t)!=null||t.contains("my name")||t.contains("i am called")||t.contains("i'm called")||t.contains("mera naam")||t.contains("mera nam")||t.contains("मेरा नाम"))return 3;
        return t.isEmpty()?2:1;
    }
    @Override public void close(){for(Segment s:items)if(s.pcm!=null)s.pcm.delete();Models.remove(dir);}
}

