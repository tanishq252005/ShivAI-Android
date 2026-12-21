package com.shivai.memory;
import java.nio.file.*;
import java.util.*;

/** Actual CAM++/Silero results from the identical synthetic 40-second
 * recordings. Baseline uses the previous four 5s windows; candidate uses
 * up to five 8s windows and production EnrollmentQuality. */
public final class EnrollmentReplayReport {
    static double[] baselineSample(List<String[]> rows){
        List<double[]> accepted=new ArrayList<>();int frames=0;SpeakerMath.Average avg=new SpeakerMath.Average();
        for(String[] r:rows){
            if(Integer.parseInt(r[3])>=4)break;
            int n=Integer.parseInt(r[4]);double[] v=SpeakerEmbeddingReport.vector(r[5]);
            if(n>=400)v=VoiceConsistency.combine(SpeakerEmbeddingReport.vector(r[6]),SpeakerEmbeddingReport.vector(r[7])).vector;
            if(v!=null&&n>=150){accepted.add(v);frames+=n;avg.add(v,n);}
        }
        if(accepted.size()<3||frames<600)return null;
        for(int i=0;i<accepted.size();i++)for(int j=i+1;j<accepted.size();j++)if(SpeakerMath.cosine(accepted.get(i),accepted.get(j))<.68)return null;
        return avg.get();
    }
    static EnrollmentQuality candidate(List<String[]> rows){
        EnrollmentQuality q=new EnrollmentQuality();
        for(String[] r:rows){
            int n=Integer.parseInt(r[4]);double[] v=SpeakerEmbeddingReport.vector(r[5]);
            VoiceConsistency.Result f=n>=400?VoiceConsistency.resolve(SpeakerEmbeddingReport.vector(r[6]),SpeakerEmbeddingReport.vector(r[7]),v):new VoiceConsistency.Result(v,false);
            q.addWindow(f.vector,n,f.inconsistent,f.provisional);
            if(q.ready()||q.conflicting())break;
        }
        return q;
    }
    static boolean recognition(Map<String,List<double[]>> profiles,Path fixture,String label)throws Exception{
        int known=0,correct=0,wrong=0,unknown=0,falseMatch=0,mixed=0,abstained=0;
        for(String line:Files.readAllLines(fixture)){
            String[] r=line.split("\\t",-1);if(r[2].equals("enroll"))continue;
            int frames=Integer.parseInt(r[3]);double[] v=SpeakerEmbeddingReport.representative(r);
            double best=-1,second=-1;String winner=null;
            if(v!=null)for(Map.Entry<String,List<double[]>> entry:profiles.entrySet()){
                double score=SpeakerMath.profileSimilarity(v,entry.getValue());
                if(score>best){second=best;best=score;winner=entry.getKey();}else second=Math.max(second,score);
            }
            int tier=SpeakerMath.tier(best,second,frames);
            boolean provisional=frames>=400&&VoiceConsistency.resolve(SpeakerEmbeddingReport.vector(r[5]),SpeakerEmbeddingReport.vector(r[6]),SpeakerEmbeddingReport.vector(r[4])).provisional;
            if(provisional)tier=winner!=null&&SpeakerMath.provisionalSuggestion(best,second,frames,profiles.get(winner).size())?1:0;
            if(r[2].equals("mixture")){mixed++;if(v==null)abstained++;}
            else if(Arrays.asList("kal","slt","rms").contains(r[1])){known++;if(tier>0){if(r[1].equals(winner))correct++;else wrong++;}}
            else {unknown++;if(tier>0)falseMatch++;}
        }
        System.out.printf("RECOGNITION %s registered_profiles=%d held_out_known=%d/%d wrong_known=%d unknown_false_matches=%d/%d mixed_abstained=%d/%d%n",label,profiles.size(),correct,known,wrong,falseMatch,unknown,abstained,mixed);
        return known>0&&unknown>0&&mixed>0&&correct>=.8*known&&wrong==0&&falseMatch==0&&abstained==mixed;
    }
    public static void main(String[] args)throws Exception{
        Map<String,List<String[]>> cases=new LinkedHashMap<>();
        for(String line:Files.readAllLines(Paths.get(args[0]))){
            String[] p=line.split("\t",-1); if(p.length!=8)throw new IllegalArgumentException("Malformed fixture");
            cases.computeIfAbsent(p[0],k->new ArrayList<>()).add(p);
        }
        Map<String,List<double[]>> oldProfiles=new LinkedHashMap<>(),newProfiles=new LinkedHashMap<>();
        int clean=0,oldClean=0,newClean=0,gaps=0,oldGaps=0,newGaps=0,mixed=0,oldMixed=0,newMixed=0;
        String candidateWindow=args.length>2?args[2]:"8s";
        for(String name:cases.keySet())if(!name.endsWith("-8s")&&!name.endsWith("-10s")){
            List<String[]> rows=cases.get(name);boolean b=baselineSample(rows)!=null;
            EnrollmentQuality c=candidate(cases.get(name+"-"+candidateWindow));boolean accepted=c.finish(null,null).accepted();
            String type=rows.get(0)[1];
            if(type.equals("clean")||type.equals("repeat")){
                clean++;if(b)oldClean++;if(accepted)newClean++;
                String speaker=rows.get(0)[2];
                if(b)oldProfiles.computeIfAbsent(speaker,k->new ArrayList<>()).add(baselineSample(rows));
                // This reproduces additional-sample validation; a later session
                // must agree with the existing profile and competing profiles.
                List<double[]> existing=newProfiles.get(speaker);
                List<List<double[]>> others=new ArrayList<>();
                for(Map.Entry<String,List<double[]>> item:newProfiles.entrySet())if(!item.getKey().equals(speaker))others.add(item.getValue());
                EnrollmentQuality.Result sample=c.finish(existing,others);
                if(sample.accepted())newProfiles.computeIfAbsent(speaker,k->new ArrayList<>()).add(sample.sample);
            }
            if(type.equals("gaps")){gaps++;if(b)oldGaps++;if(accepted)newGaps++;}
            if(type.equals("mixed")){mixed++;if(b)oldMixed++;if(accepted)newMixed++;}
            System.out.printf("%s previous=%s candidate=%s clear_windows=%d conflict=%s%n",name,b,accepted,c.acceptedWindows(),c.conflicting());
        }
        System.out.printf("CLEAN enrollment old=%d/%d new=%d/%d; GAPS old=%d/%d new=%d/%d; MIXED UNSAFE ACCEPTANCES old=%d/%d new=%d/%d%n",oldClean,clean,newClean,clean,oldGaps,gaps,newGaps,gaps,oldMixed,mixed,newMixed,mixed);
        boolean recognitionPassed=true;
        if(args.length>1){
            recognition(oldProfiles,Paths.get(args[1]),"previous");
            recognitionPassed=recognition(newProfiles,Paths.get(args[1]),"candidate");
        }
        if(!recognitionPassed||newClean!=clean||newGaps<=oldGaps||newMixed!=0||clean==0||gaps==0||mixed==0)throw new AssertionError("Enrollment quality gate not met");
    }
}
