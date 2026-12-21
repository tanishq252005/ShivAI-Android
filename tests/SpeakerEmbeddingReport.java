package com.shivai.memory;
import java.util.*;
import java.nio.file.*;

/** Evaluates the deployed similarity/mixed-voice logic against actual model
 * vectors from synthetic host audio. Not real-person calibration. */
public final class SpeakerEmbeddingReport {
    static double[] vector(String s){
        if(s.equals("-"))return null;String[] values=s.split(",");double[] v=new double[values.length];for(int i=0;i<v.length;i++)v[i]=Double.parseDouble(values[i]);return v;
    }
    static double[] representative(String[] row){
        if(Integer.parseInt(row[3])>=400){
            VoiceConsistency.Result r=row[2].equals("enroll")?VoiceConsistency.combine(vector(row[5]),vector(row[6])):VoiceConsistency.resolve(vector(row[5]),vector(row[6]),vector(row[4]));
            return r.vector;
        }
        return SpeakerMath.normalize(vector(row[4]));
    }
    public static void main(String[] args)throws Exception{
        List<String[]> rows=new ArrayList<>();Map<String,List<double[]>> profiles=new LinkedHashMap<>();
        for(String line:Files.readAllLines(Paths.get(args[0]))){
            String[] row=line.split("\t",-1);if(row.length!=7)throw new IllegalArgumentException("Invalid embedding row");
            rows.add(row);
            if(row[2].equals("enroll")){
                double[] v=representative(row);
                if(v!=null)profiles.computeIfAbsent(row[1],k->new ArrayList<>()).add(v);
            }
        }
        for(Map.Entry<String,List<double[]>> e:profiles.entrySet())System.out.println("Profile "+e.getKey()+" accepted enrollment clips="+e.getValue().size());
        int known=0,matched=0,wrong=0,unknown=0,falseMatch=0,mixed=0,mixedRejected=0;
        for(String[] row:rows){
            if(row[2].equals("enroll"))continue;
            boolean isMixed=row[2].equals("mixture"),isKnown=profiles.containsKey(row[1])&&!isMixed;
            double[] v=representative(row);
            double best=-1,second=-1;String winner=null;
            if(v!=null)for(Map.Entry<String,List<double[]>> e:profiles.entrySet()){
                double score=SpeakerMath.profileSimilarity(v,e.getValue());
                if(score>best){second=best;best=score;winner=e.getKey();}else second=Math.max(second,score);
            }
            int tier=SpeakerMath.tier(best,second,Integer.parseInt(row[3]));
            boolean provisional=Integer.parseInt(row[3])>=400&&VoiceConsistency.resolve(vector(row[5]),vector(row[6]),vector(row[4])).provisional;
            if(provisional)tier=winner!=null&&SpeakerMath.provisionalSuggestion(best,second,Integer.parseInt(row[3]),profiles.get(winner).size())?1:0;
            if(isMixed){mixed++;if(v==null)mixedRejected++;}
            else if(isKnown){known++;if(tier>0){if(row[1].equals(winner))matched++;else wrong++;}}
            else {unknown++;if(tier>0)falseMatch++;}
            System.out.printf(Locale.ROOT,"%s expected=%s winner=%s tier=%d best=%.3f second=%.3f half_similarity=%.3f%n",row[0],row[1],winner,tier,best,second,SpeakerMath.cosine(vector(row[5]),vector(row[6])));
        }
        System.out.printf("SYNTHETIC CAM++ profiles=%d known_matches=%d/%d wrong_known=%d unknown_false_matches=%d/%d mixed_abstained=%d/%d%n",profiles.size(),matched,known,wrong,falseMatch,unknown,mixedRejected,mixed);
        if(known==0||unknown==0||mixed==0||wrong!=0||falseMatch!=0||matched<.80*known||mixedRejected!=mixed)
            throw new AssertionError("Synthetic speaker checks failed; real-speaker calibration still required");
    }
}
