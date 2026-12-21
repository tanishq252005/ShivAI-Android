package com.shivai.memory;

import java.nio.file.*;
import java.util.*;

/** Real CAM++ output for many synthetic voices, scored with the app's own rules.
 * OWNER: one phone knows one person. HOST: one phone knows five people. */
public final class ManyVoiceReport {
    static VoiceConsistency.Result view(String[] r){
        double[] v=SpeakerEmbeddingReport.vector(r[5]);if(v==null)return new VoiceConsistency.Result(null,false);
        return Integer.parseInt(r[4])>=400?VoiceConsistency.resolve(SpeakerEmbeddingReport.vector(r[6]),SpeakerEmbeddingReport.vector(r[7]),v):new VoiceConsistency.Result(SpeakerMath.normalize(v),false);
    }
    static String[] decide(String[] r,Map<String,List<double[]>> gallery){
        VoiceConsistency.Result f=view(r);if(f.vector==null)return new String[]{null,"0"};
        double best=-1,second=-1;String winner=null;int frames=Integer.parseInt(r[4]);
        for(Map.Entry<String,List<double[]>> e:gallery.entrySet()){double s=SpeakerMath.profileSimilarity(f.vector,e.getValue());if(s>best){second=best;best=s;winner=e.getKey();}else second=Math.max(second,s);}
        int tier=f.provisional?(winner!=null&&SpeakerMath.provisionalSuggestion(best,second,frames,gallery.get(winner).size())?1:0):SpeakerMath.tier(best,second,frames);
        return new String[]{winner,""+tier};
    }
    static void score(String label,List<Map<String,List<double[]>>> phones,List<String[]> queries,List<String[]> mixed){
        int own=0,strong=0,any=0,wrongStrong=0,wrongAny=0,other=0,falseStrong=0,falseAny=0,mix=0,mixStrong=0;
        for(Map<String,List<double[]>> g:phones){
            for(String[] r:queries){
                String[] d=decide(r,g);int tier=Integer.parseInt(d[1]);
                if(g.containsKey(r[0])){own++;boolean right=r[0].equals(d[0]);if(tier==2&&right)strong++;if(tier>0&&right)any++;if(tier==2&&!right)wrongStrong++;if(tier>0&&!right)wrongAny++;}
                else{other++;if(tier==2)falseStrong++;if(tier>0)falseAny++;}
            }
            for(String[] r:mixed){mix++;if("2".equals(decide(r,g)[1]))mixStrong++;}
        }
        System.out.printf(Locale.ROOT,"%s known strong=%.1f%% any=%.1f%% (n=%d) wrong_person strong=%d any=%d | strangers strong=%.2f%% any=%.2f%% (n=%d) | mixed strong=%d/%d%n",label,100.0*strong/own,100.0*any/own,own,wrongStrong,wrongAny,100.0*falseStrong/other,100.0*falseAny/other,other,mixStrong,mix);
    }
    public static void main(String[] args)throws Exception{
        Map<String,Map<String,List<String[]>>> enroll=new LinkedHashMap<>();List<String[]> queries=new ArrayList<>(),mixed=new ArrayList<>();
        for(String line:Files.readAllLines(Paths.get(args[0]))){
            String[] r=line.split("\t",-1);if(r.length!=8)throw new IllegalArgumentException("Malformed row");
            if(r[1].equals("enroll"))enroll.computeIfAbsent(r[0],k->new LinkedHashMap<>()).computeIfAbsent(r[2],k->new ArrayList<>()).add(r);
            else if(r[1].equals("query"))queries.add(r);else mixed.add(r);
        }
        Map<String,List<double[]>> profiles=new LinkedHashMap<>();int tried=0,accepted=0;
        for(Map.Entry<String,Map<String,List<String[]>>> person:enroll.entrySet())for(List<String[]> rows:person.getValue().values()){
            EnrollmentQuality q=new EnrollmentQuality();
            for(String[] r:rows){VoiceConsistency.Result f=view(r);q.addWindow(f.vector,Integer.parseInt(r[4]),f.inconsistent,f.provisional);if(q.ready()||q.conflicting())break;}
            tried++;EnrollmentQuality.Result s=q.finish(profiles.get(person.getKey()),null);
            if(s.accepted()){accepted++;profiles.computeIfAbsent(person.getKey(),k->new ArrayList<>()).add(s.sample);}
        }
        int[] have=new int[4];for(List<double[]> p:profiles.values())have[p.size()]++;
        System.out.printf("REGISTRATION accepted=%d/%d voices=%d with1=%d with2=%d with3=%d%n",accepted,tried,enroll.size(),have[1],have[2],have[3]);
        for(int n=1;n<=3;n++){
            List<Map<String,List<double[]>>> phones=new ArrayList<>();List<String> ready=new ArrayList<>();
            for(Map.Entry<String,List<double[]>> p:profiles.entrySet())if(p.getValue().size()>=n){ready.add(p.getKey());phones.add(Collections.singletonMap(p.getKey(),p.getValue().subList(0,n)));}
            score("OWNER samples="+n+" phones="+phones.size(),phones,queries,mixed);
            if(ready.size()<5)continue;Random random=new Random(77);phones=new ArrayList<>();
            for(int t=0;t<60;t++){Collections.shuffle(ready,random);Map<String,List<double[]>> g=new LinkedHashMap<>();for(String who:ready.subList(0,5))g.put(who,profiles.get(who).subList(0,n));phones.add(g);}
            score("HOST5 samples="+n+" groups=60",phones,queries,mixed);
        }
    }
}
