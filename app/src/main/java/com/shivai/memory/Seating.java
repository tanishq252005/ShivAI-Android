package com.shivai.memory;

import java.util.*;

/** Table seating for networking events, worked out on the host's phone: every
 * round, people are seated so that they meet as many new people as possible.
 * The same rules as server/functions/seating.js. */
final class Seating {
    private Seating(){}
    static final class Problem extends Exception{Problem(String m){super(m);}}

    /** Table sizes as even as possible, never above perTable. */
    static int[] sizes(int people,int tables,int perTable)throws Problem{
        if(people>tables*perTable)throw new Problem(people+" people but only "+tables*perTable+" seats. Add tables or seats.");
        int used=Math.min(tables,Math.max(1,(people+perTable-1)/perTable));
        int[] s=new int[used];for(int t=0;t<used;t++)s[t]=people/used+(t<people%used?1:0);
        return s;
    }
    private static String key(String a,String b){return a.compareTo(b)<0?a+"|"+b:b+"|"+a;}
    private static void remember(Map<String,Integer> plan,Map<String,Integer> met){
        Map<Integer,List<String>> byTable=new HashMap<>();
        for(Map.Entry<String,Integer> e:plan.entrySet())byTable.computeIfAbsent(e.getValue(),k->new ArrayList<>()).add(e.getKey());
        for(List<String> g:byTable.values())for(int i=0;i<g.size();i++)for(int j=i+1;j<g.size();j++)met.merge(key(g.get(i),g.get(j)),1,Integer::sum);
    }
    static Map<String,Integer> round(List<String> people,int tables,int perTable,Map<String,Integer> met,Map<String,Integer> previous,Random rng)throws Problem{
        int[] cap=sizes(people.size(),tables,perTable);
        Map<String,Integer> best=null;double bestScore=Double.MAX_VALUE;
        for(int attempt=0;attempt<40;attempt++){
            List<String> order=new ArrayList<>(people);Collections.shuffle(order,rng);
            List<List<String>> seats=new ArrayList<>();for(int c:cap)seats.add(new ArrayList<>());
            Map<String,Integer> plan=new HashMap<>();double score=0;
            for(String p:order){
                int pick=-1;double cost=Double.MAX_VALUE;
                for(int t=0;t<seats.size();t++){
                    if(seats.get(t).size()>=cap[t])continue;
                    double c=0;for(String q:seats.get(t))c+=10*met.getOrDefault(key(p,q),0);
                    if(previous!=null&&Integer.valueOf(t+1).equals(previous.get(p)))c+=1;
                    c+=rng.nextDouble()*0.01;
                    if(c<cost){cost=c;pick=t;}
                }
                seats.get(pick).add(p);plan.put(p,pick+1);score+=cost;
            }
            if(score<bestScore){bestScore=score;best=plan;}
            if(bestScore<1)break;
        }
        return best;
    }
    /** All rounds. Earlier rounds in history stay exactly as they were. */
    static List<Map<String,Integer>> plan(List<String> people,int tables,int perTable,int rounds,long seed,List<Map<String,Integer>> history)throws Problem{
        if(people.size()<2)throw new Problem("At least two people must join first.");
        if(tables<1||tables>500||perTable<2||perTable>50||rounds<1||rounds>100)throw new Problem("Check the event settings.");
        Random rng=new Random(seed);Map<String,Integer> met=new HashMap<>();List<Map<String,Integer>> out=new ArrayList<>(history);
        for(Map<String,Integer> h:history)remember(h,met);
        while(out.size()<rounds){Map<String,Integer> p=round(people,tables,perTable,met,out.isEmpty()?null:out.get(out.size()-1),rng);remember(p,met);out.add(p);}
        return out;
    }
    /** Pairs that sat together more than once (0 is perfect). */
    static int repeats(List<Map<String,Integer>> plans){
        Map<String,Integer> met=new HashMap<>();int extra=0;
        for(Map<String,Integer> p:plans){
            Map<String,Integer> before=new HashMap<>(met);remember(p,met);
            for(Map.Entry<String,Integer> e:met.entrySet())if(e.getValue()>1&&!e.getValue().equals(before.get(e.getKey())))extra++;
        }
        return extra;
    }
    /** Round times: {start,end} in ms. Without shuffling, one round for the whole meeting. */
    static List<long[]> schedule(long startMs,int totalMinutes,int roundMinutes,boolean shuffle)throws Problem{
        if(totalMinutes<5||totalMinutes>24*60)throw new Problem("Total time must be 5 minutes to 24 hours.");
        int length=shuffle?roundMinutes:totalMinutes;
        if(length<2||length>totalMinutes)throw new Problem("Conversation time must be at least 2 minutes and within the total time.");
        int n=Math.max(1,totalMinutes/length);List<long[]> out=new ArrayList<>();
        for(int i=0;i<n;i++)out.add(new long[]{startMs+i*length*60_000L,startMs+(i+1)*length*60_000L});
        return out;
    }
    private static final String ALPHABET="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    /** 8 easy-to-type characters, from a secure random source. */
    static String code(java.security.SecureRandom r){StringBuilder b=new StringBuilder();for(int i=0;i<8;i++)b.append(ALPHABET.charAt(r.nextInt(32)));return b.toString();}
}
