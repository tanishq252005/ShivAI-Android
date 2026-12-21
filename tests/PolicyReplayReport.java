package com.shivai.memory;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Replays paired host recognition results through the actual Java arbitration.
 * Reference text is used only after choosing the primary and review wording.
 * It is not an Android mic/segmentation or live latency test. */
public final class PolicyReplayReport {
    static Map<String,String[]> rows(String file,boolean pcmPaths,int columns)throws IOException{
        Map<String,String[]> result=new LinkedHashMap<>();
        for(String line:Files.readAllLines(Paths.get(file))){
            String[] p=line.split("\t",-1);
            if(p.length<columns)throw new IOException("Malformed input");
            String id=pcmPaths?Paths.get(p[0]).getFileName().toString().replaceFirst("\\.pcm$",""):p[0];
            if(result.put(id,p)!=null)throw new IOException("Duplicate clip: "+id);
        }
        return result;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("references, Vosk TSV, Whisper TSV");
        Map<String,String[]> refs=rows(args[0],false,3),v=rows(args[1],false,6),w=rows(args[2],true,6);
        int words=0,edits=0,names=0,exact=0,facts=0,reviewed=0,sensitiveReview=0,wrongUnreviewed=0,whisperPrimary=0;
        for(Map.Entry<String,String[]> entry:refs.entrySet()){
            String key=entry.getKey();String[] ref=entry.getValue(),draft=v.get(key),candidate=w.get(key);
            if(draft==null||candidate==null||!"0".equals(candidate[3]))throw new IOException("Missing/failed inference "+key);
            String before=draft[5],after=candidate[5].trim();
            TranscriptPolicy.Decision d=TranscriptPolicy.decide(after,before,Double.parseDouble(draft[1]),Double.parseDouble(draft[2]),Integer.parseInt(draft[3]),Double.parseDouble(candidate[4]));
            boolean refined=d==TranscriptPolicy.Decision.ACCEPT||d==TranscriptPolicy.Decision.USE_WHISPER_REVIEW;
            boolean review=d==TranscriptPolicy.Decision.KEEP_DRAFT_REVIEW||d==TranscriptPolicy.Decision.USE_WHISPER_REVIEW;
            String primary=refined?after:before;
            if(refined)whisperPrimary++;
            if(review)reviewed++;
            double wer=SpeechAccuracy.wordErrorRate(ref[2],primary);int n=SpeechAccuracy.words(ref[2]).size();words+=n;edits+=(int)Math.round(wer*n);
            NameDetector.Intro name=NameDetector.find(primary);
            boolean nameCorrect=ref[1].isEmpty()?name==null:name!=null&&ref[1].equalsIgnoreCase(name.name);
            boolean factCorrect=CriticalFacts.tokens(ref[2]).equals(CriticalFacts.tokens(primary));
            if(!ref[1].isEmpty()){names++;if(nameCorrect)exact++;}
            if(factCorrect)facts++;
            if(!nameCorrect||!factCorrect){if(review)sensitiveReview++;else wrongUnreviewed++;}
            System.out.printf(Locale.ROOT,"%s %s WER=%.1f%% name=%s facts=%s primary=%s%n",key,d,100*wer,nameCorrect,factCorrect,primary);
        }
        System.out.printf(Locale.ROOT,"PIPELINE WER=%.2f%% exact_names=%d/%d critical_facts=%d/%d whisper_primary=%d/%d reviewed=%d sensitive_errors_flagged=%d sensitive_errors_unflagged=%d%n",100.0*edits/words,exact,names,facts,refs.size(),whisperPrimary,refs.size(),reviewed,sensitiveReview,wrongUnreviewed);
    }
}
