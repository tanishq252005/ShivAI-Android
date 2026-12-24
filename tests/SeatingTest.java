package com.shivai.memory;

import java.util.*;

/** Seating on the host's phone: limits, few repeats, reshuffles, schedule. */
public final class SeatingTest {
    private static int f;
    private static void require(boolean ok,String why){if(!ok){f++;System.out.println("  FAIL "+why);}}
    private static List<String> people(int n){List<String> p=new ArrayList<>();for(int i=0;i<n;i++)p.add("u"+i);return p;}
    public static void main(String[] a)throws Exception{
        require(Arrays.equals(Seating.sizes(10,3,4),new int[]{4,3,3}),"even sizes");
        try{Seating.sizes(13,3,4);require(false,"too many people");}catch(Seating.Problem e){require(e.getMessage().contains("12 seats"),"message");}
        List<Map<String,Integer>> plans=Seating.plan(people(30),6,5,4,7,new ArrayList<>());
        require(plans.size()==4,"four rounds");
        for(Map<String,Integer> p:plans){require(p.size()==30,"everyone seated");Map<Integer,Integer> c=new HashMap<>();for(int t:p.values())c.merge(t,1,Integer::sum);for(int n:c.values())require(n<=5,"table limit");}
        List<Map<String,Integer>> mixed=Seating.plan(people(36),6,6,3,3,new ArrayList<>());
        List<Map<String,Integer>> fixed=new ArrayList<>();for(int r=0;r<3;r++){Map<String,Integer> m=new HashMap<>();for(int i=0;i<36;i++)m.put("u"+i,i%6+1);fixed.add(m);}
        require(Seating.repeats(mixed)<Seating.repeats(fixed)&&Seating.repeats(mixed)<=6,"few repeats: "+Seating.repeats(mixed));
        List<Map<String,Integer>> first=Seating.plan(people(12),3,5,3,1,new ArrayList<>());
        List<Map<String,Integer>> again=Seating.plan(people(14),3,5,3,2,first.subList(0,1));
        require(again.get(0).equals(first.get(0))&&again.get(2).size()==14,"reshuffle keeps the past and seats newcomers");
        require(Seating.schedule(0,60,15,true).size()==4&&Seating.schedule(0,60,15,false).size()==1,"schedule");
        require(Seating.code(new java.security.SecureRandom()).matches("[A-HJ-NP-Z2-9]{8}"),"event code");
        System.out.println(f==0?"SeatingTest passed":"SeatingTest: "+f+" failure(s)");if(f>0)System.exit(1);
    }
}
