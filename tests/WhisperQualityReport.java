package com.shivai.memory;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Assess synthetic audio with human-written reference text. Does not use
 * expected names as prompts or otherwise change actual model output. */
public final class WhisperQualityReport {
    public static void main(String[] args)throws Exception{
        if(args.length!=2)throw new IllegalArgumentException("References TSV and benchmark TSV required");
        Map<String,String[]> expected=new LinkedHashMap<>(),actual=new LinkedHashMap<>();
        for(String line:Files.readAllLines(Paths.get(args[0]))){
            String[] p=line.split("\t",-1);if(p.length!=3)throw new IOException("Malformed reference");
            expected.put(p[0],p);
        }
        for(String line:Files.readAllLines(Paths.get(args[1]))){
            String[] p=line.split("\t",-1);if(p.length!=6&&p.length!=7)throw new IOException("Malformed model output");
            String file=Paths.get(p[0]).getFileName().toString().replaceFirst("\\.pcm$","");
            if(actual.put(file,p)!=null)throw new IOException("Duplicate inference result");
            if(!"0".equals(p[3]))throw new IOException("Inference failed: "+file);
        }
        int spokenTotal=0,spokenEdits=0;int total=0,edits=0,correctNames=0,names=0,facts=0,falseNames=0,unsupportedNames=0,wrongSupportedNames=0,correctSupportedNames=0,claimFacts=0;long elapsed=0;
        for(Map.Entry<String,String[]> e:expected.entrySet()){
            String key=e.getKey();String[] ref=e.getValue(),row=actual.get(key);
            if(row==null)throw new IOException("Missing test result "+key);
            String text=row[5].trim();int count=SpeechAccuracy.words(ref[2]).size();
            double wer=SpeechAccuracy.wordErrorRate(ref[2],text);
            NameDetector.Intro intro=NameDetector.find(text);
            boolean name=ref[1].isEmpty()?intro==null:intro!=null&&ref[1].equalsIgnoreCase(intro.name);
            if(!ref[1].isEmpty()){names++;if(name)correctNames++;}else if(!name)falseNames++;
            if(intro!=null&&row.length==7){
                List<NameEvidence.Span> spans=new ArrayList<>();
                for(String item:row[6].split(","))if(!item.isEmpty()){
                    String[] pieces=item.split(":");spans.add(new NameEvidence.Span(Integer.parseInt(pieces[0]),Integer.parseInt(pieces[1]),Double.parseDouble(pieces[2])));
                }
                boolean supported=NameEvidence.supported(row[5],spans)&&Double.parseDouble(row[4])>=.78;
                if(!supported)unsupportedNames++;else if(!name)wrongSupportedNames++;else if(!ref[1].isEmpty())correctSupportedNames++;
            }
            boolean fact=CriticalFacts.tokens(ref[2]).equals(CriticalFacts.tokens(text));
            if(fact)facts++;
            boolean claim=fact&&CriticalFacts.claimCues(ref[2]).equals(CriticalFacts.claimCues(text))&&!CriticalFacts.conflictingCurrency(text);
            if(claim)claimFacts++;
            int spokenCount=SpeechAccuracy.words(SpeechAccuracy.numbersAsWords(ref[2])).size();spokenTotal+=spokenCount;spokenEdits+=(int)Math.round(SpeechAccuracy.numberAwareErrorRate(ref[2],text)*spokenCount);
            total+=count;edits+=(int)Math.round(wer*count);elapsed+=Long.parseLong(row[2]);
            System.out.printf(Locale.ROOT,"%s WER=%.1f%% exact_name=%s facts=%s claim_preserved=%s time_ms=%s text=%s%n",key,wer*100,name,fact,claim,row[2],text);
        }
        double wer=(double)edits/total,spokenWer=(double)spokenEdits/spokenTotal;
        System.out.printf(Locale.ROOT,"NUMBER-AWARE WER=%.2f%% (%d/%d) strict=%.2f%% (%d/%d) target=5%%: %s%n",100*spokenWer,spokenEdits,spokenTotal,100*wer,edits,total,spokenWer<=.05?"met":"missed");
        boolean silence=actual.containsKey("silence")&&actual.get("silence")[5].trim().isEmpty();
        System.out.printf(Locale.ROOT,"AGGREGATE WER=%.2f%% names=%d/%d false_names=%d unsupported_names=%d wrong_supported_names=%d critical_facts=%d/%d claim_facts=%d/%d supported_correct_names=%d/%d silence=%s mean_ms=%d%n",100*wer,correctNames,names,falseNames,unsupportedNames,wrongSupportedNames,facts,expected.size(),claimFacts,expected.size(),correctSupportedNames,names,silence,elapsed/expected.size());
        // Stronger acceptance than a compile or keyword check. The difficult
        // sample stays in the corpus even if the candidate does not pass.
        if(spokenWer>.05||correctNames!=names||falseNames!=0||wrongSupportedNames!=0||facts!=expected.size()||claimFacts!=expected.size()||correctSupportedNames<Math.ceil(.80*names)||!silence)
            throw new AssertionError("Controlled synthetic quality gate not met; do not release");
    }
}
