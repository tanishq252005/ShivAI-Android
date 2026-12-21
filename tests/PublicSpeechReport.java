package com.shivai.memory;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Scores temporary public benchmark audio/text with exactly the application's
 * arbitration policy. No audio, raw transcript, identity, speaker IDs or
 * other dataset fields are printed or retained in the repo. */
public final class PublicSpeechReport {
    static String[] fields(String row){return row.split("\t",-1);}
    static List<String> lines(Path p)throws Exception{
        // Android converts malformed native UTF-8 to U+FFFD. Same behavior here.
        return Arrays.asList(new String(Files.readAllBytes(p),StandardCharsets.UTF_8).split("\\R"));
    }
    static Map<String,String[]> read(Path file)throws Exception{
        Map<String,String[]> rows=new LinkedHashMap<>();
        for(String l:lines(file))if(!l.isEmpty()){String[] p=fields(l);rows.put(p[0],p);}
        return rows;
    }
    public static void main(String[] args)throws Exception{
        boolean optional=args[4].equals("indic");
        Map<String,String[]> draft=read(Paths.get(args[2])),candidate=read(Paths.get(args[3]));
        int n=0,words=0,draftErrors=0,candidateErrors=0,appErrors=0,review=0,rejected=0,invalid=0;
        long duration=0,draftMs=0,candidateMs=0;
        for(Map.Entry<String,String[]> e:draft.entrySet()){
            String key=e.getKey();String[] d=e.getValue(),c=candidate.get(key);
            if(c==null)throw new IllegalArgumentException("Missing candidate row");
            Path pcm=Paths.get(args[1],Paths.get(key).getFileName().toString());
            String ref=new String(Files.readAllBytes(pcm.resolveSibling(pcm.getFileName().toString().replace(".pcm",".txt"))),StandardCharsets.UTF_8);
            int w=SpeechAccuracy.words(ref).size();if(w==0)throw new IllegalArgumentException("Empty reference");
            String t=c[5],original=d[5];
            TranscriptPolicy.Decision decision=optional?TranscriptPolicy.decideHindi(t,original):TranscriptPolicy.decide(t,original,Double.parseDouble(d[2]),Double.parseDouble(d[3]),Integer.parseInt(d[4]),Double.parseDouble(c[4]));
            if(decision==TranscriptPolicy.Decision.USE_WHISPER_REVIEW||decision==TranscriptPolicy.Decision.KEEP_DRAFT_REVIEW)review++;
            if(decision==TranscriptPolicy.Decision.REJECT)rejected++;
            String selected=decision==TranscriptPolicy.Decision.ACCEPT||decision==TranscriptPolicy.Decision.USE_WHISPER_REVIEW?t:original;
            words+=w;draftErrors+=(int)Math.round(w*SpeechAccuracy.wordErrorRate(ref,original));candidateErrors+=(int)Math.round(w*SpeechAccuracy.wordErrorRate(ref,t));appErrors+=(int)Math.round(w*SpeechAccuracy.wordErrorRate(ref,selected));n++;
            duration+=Files.size(pcm)/32;draftMs+=Long.parseLong(d[1]);candidateMs+=Long.parseLong(c[optional?1:2]);
            if(t.indexOf('\uFFFD')>=0)invalid++;
        }
        if(n!=10||candidate.size()!=n)throw new AssertionError("Incomplete evaluation batch");
        System.out.printf(Locale.ROOT,"language=%s split=%s model=%s clips=%d ref_words=%d draft_errors=%d candidate_errors=%d arbitration_errors=%d draft_WER=%.2f%% candidate_WER=%.2f%% arbitration_WER=%.2f%% review_disagreements=%d rejected=%d invalid_utf8=%d draft_RTF=%.3f candidate_RTF=%.3f%n",args[0],Paths.get(args[1]).getFileName(),args[4],n,words,draftErrors,candidateErrors,appErrors,100.0*draftErrors/words,100.0*candidateErrors/words,100.0*appErrors/words,review,rejected,invalid,1.0*draftMs/duration,1.0*candidateMs/duration);
        if(args.length>5&&args[5].equals("gate")&&appErrors>0.15*words)throw new AssertionError("Preliminary real-speech 15% maximum failed; quiet and device gates still required");
    }
}
