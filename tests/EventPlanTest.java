package com.shivai.memory;

import java.util.*;

/** Current table, next table, time left, and who I met. */
public final class EventPlanTest {
    private static int f;
    private static void require(boolean ok,String why){if(!ok){f++;System.out.println("  FAIL "+why);}}
    private static Map<String,Integer> seats(Object... kv){Map<String,Integer> m=new HashMap<>();for(int i=0;i<kv.length;i+=2)m.put((String)kv[i],(Integer)kv[i+1]);return m;}
    public static void main(String[] a){
        long m=60_000;
        List<EventPlan.Round> r=Arrays.asList(
            new EventPlan.Round(0,10*m,25*m,seats("me",1,"asha",1,"ravi",2,"neha",2)),
            new EventPlan.Round(1,25*m,40*m,seats("me",2,"neha",2,"asha",1,"ravi",1)));
        EventPlan.State s=EventPlan.at(r,"me",5*m);
        require(s.round==-1&&s.untilStart==5*m&&s.nextTable==1,"before the start: first table and countdown");
        s=EventPlan.at(r,"me",20*m);
        require(s.round==0&&s.table==1&&s.nextTable==2&&s.moving&&s.roundLeft==5*m&&s.totalLeft==20*m,"during round 1");
        require(s.tablemates.equals(Collections.singletonList("asha")),"tablemates round 1: "+s.tablemates);
        s=EventPlan.at(r,"me",30*m);
        require(s.round==1&&s.table==2&&s.nextTable==0&&s.tablemates.equals(Collections.singletonList("neha")),"after the shuffle: new table");
        s=EventPlan.at(r,"me",41*m);require(s.ended,"after the event");
        require(EventPlan.at(r,"late",20*m).table==0,"someone not seated has no table");
        require(EventPlan.met(r,"me",30*m).size()==2&&EventPlan.met(r,"me",20*m).size()==1,"history counts started rounds only");
        require(EventPlan.clock(65_000).equals("01:05")&&EventPlan.clock(3_725_000).equals("1:02:05"),"clock");
        System.out.println(f==0?"EventPlanTest passed":"EventPlanTest: "+f+" failure(s)");if(f>0)System.exit(1);
    }
}
