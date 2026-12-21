package com.shivai.memory;

import java.io.*;
import java.util.*;
import org.json.*;

/** Buffers only one utterance at a time; temporary PCM is removed after processing. */
final class SpeechSegments implements AutoCloseable {
    static final int MAX_BYTES=18*16000*2;
    static final class Segment {
        final File pcm; final long seconds; final String fastText; final double[] voice; final int frames; final double mean, lowest; final int words; boolean mixedVoice,provisionalVoice,fastNameSupported=true; volatile boolean whisperNameSupported; volatile String liveText,reviewText,liveError; volatile boolean liveDone,liveStarted; volatile double whisperMean;
        Segment(File p,long s,String t,double[] v,int f,double m,double l,int w){pcm=p;seconds=s;fastText=t;voice=v;frames=f;mean=m;lowest=l;words=w;}
    }
    final File dir;
    static String currentText(Segment s){String t=s.liveText;return t==null?s.fastText:t;}
    static String decodeLanguage(String language){return Models.AUTO.equals(language)?"auto":Models.HI.equals(language)?"hi":"en";}
    // Publish review wording before the replacement so the live view and
    // durable save always retain the competing evidence.
    static void applyCandidate(Segment s,WhisperEngine.Decoded decoded,boolean hindi){
        String candidate=hindi?decoded.text:AmountText.repair(decoded.text); s.whisperMean=decoded.mean;s.whisperNameSupported=decoded.nameSupported;
        switch(hindi?TranscriptPolicy.decideHindi(candidate,s.fastText):TranscriptPolicy.decide(candidate,s.fastText,s.mean,s.lowest,s.words,decoded.mean)){
            case ACCEPT:s.liveText=candidate;break;
            case KEEP_DRAFT_REVIEW:s.reviewText=candidate;break;
            case USE_WHISPER_REVIEW:s.reviewText=s.fastText;s.liveText=candidate;break;
            default:break;
        }
    }
    // These scores only suppress learning uncertain introductions; they are
    // not displayed as calibrated identity probabilities.
    static boolean weakIntro(Segment s){
        return s.mixedVoice||s.provisionalVoice|| (s.liveText!=null?s.whisperMean<.78||!s.whisperNameSupported:s.words==0||s.mean<.75||s.lowest<.35||!s.fastNameSupported);
    }
    final boolean retainAudio; final String mode;
    final ByteArrayOutputStream audio=new ByteArrayOutputStream(128000);
    final List<Segment> items=new ArrayList<>();
    int loudSamples=0; boolean retentionWarning;
    static final long RETENTION_CAP=360L*1024*1024 /* three hours */;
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
        JSONArray confidence=j.optJSONArray("result"); double sum=0,lowest=1;int words=0, cursor=0;List<NameEvidence.Span> spans=new ArrayList<>();
        if(confidence!=null)for(int i=0;i<confidence.length();i++){JSONObject w=confidence.optJSONObject(i);if(w!=null&&w.has("conf")){double score=w.optDouble("conf",0);sum+=score;lowest=Math.min(lowest,score);words++;
            String recognized=w.optString("word");int found=fast.indexOf(recognized,cursor);
            if(!recognized.isEmpty()&&found>=0){
                int from=fast.substring(0,found).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                int to=from+recognized.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                spans.add(new NameEvidence.Span(from,to,score));cursor=found+recognized.length();
            }}}
        double mean=words==0?0:sum/words;if(words==0)lowest=0;
        int frames=features.frames();double[] voice=features.vector;
        // Keep recognized words even if VAD misses them. With VAD, unrecognized
        // audio is eligible for refinement only when actual speech was detected.
        File file=null;
        boolean likelySpeech=features.vadAvailable?features.speechSamples>=9600:loudSamples>=9600;
        boolean hasAudio=retainAudio&&audio.size()>=16000&&(!fast.isEmpty()||likelySpeech);
        if(hasAudio&&TranscriptPolicy.shouldRefine(mode,fast,mean,lowest,words)){
            if(dir.getUsableSpace()<200L*1024*1024+audio.size()||retainedBytes()+audio.size()>RETENTION_CAP)retentionWarning=true;
            else{file=new File(dir,"segment-"+items.size()+".pcm");try{AudioVault.write(file,audio.toByteArray());}
                catch(IOException e){file.delete();file=null;retentionWarning=true;}}
        }
        if(hasAudio||!fast.isEmpty()){Segment segment=new Segment(file,seconds,fast,voice,frames,mean,lowest,words);segment.mixedVoice=features.inconsistent;segment.provisionalVoice=features.provisional;segment.fastNameSupported=NameEvidence.supported(fast,spans);items.add(segment);}
        audio.reset();loudSamples=0;return fast;
    }
    long retainedBytes(){long total=0;for(Segment item:items)if(item.pcm!=null)total+=item.pcm.length();return total;}
    boolean hasRetainedAudio(){for(Segment item:items)if(item.pcm!=null&&item.pcm.isFile())return true;return false;}
    // Limit the optional Balanced pass to three local utterances; prioritize introductions.
    void boundRefinement(){
        if(!TranscriptPolicy.BALANCED.equals(mode))return;
        List<Segment> candidates=new ArrayList<>();for(Segment s:items)if(s.pcm!=null&&s.pcm.isFile()&&!s.liveStarted&&!s.liveDone)candidates.add(s);
        Collections.sort(candidates,(a,b)->Integer.compare(priority(b),priority(a)));
        for(int i=3;i<candidates.size();i++)candidates.get(i).pcm.delete();
    }
    static int priority(Segment s){
        return TranscriptPolicy.refinementPriority(s.fastText,s.mean,s.lowest);
    }
    @Override public void close(){for(Segment s:items)if(s.pcm!=null)s.pcm.delete();Models.remove(dir);}
}

