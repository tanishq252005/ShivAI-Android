package com.shivai.memory;

import java.util.*;

/** Where a person sits in an event, now and next. Pure: the rounds come from the
 * server (start, end, seats), the clock from the phone. */
final class EventPlan {
    static final class Round {
        final int n;final long start,end;final Map<String,Integer> seats;
        Round(int n,long start,long end,Map<String,Integer> seats){this.n=n;this.start=start;this.end=end;this.seats=seats;}
    }
    static final class State {
        /** -1 before the first round, rounds.size() after the last. */
        int round=-1,table=0,nextTable=0,rounds;long roundLeft,untilStart,totalLeft;
        List<String> tablemates=new ArrayList<>();boolean ended,moving;
    }
    /** @param me the person's account id */
    static State at(List<Round> rounds,String me,long now){
        State s=new State();s.rounds=rounds.size();
        if(rounds.isEmpty())return s;
        List<Round> r=new ArrayList<>(rounds);Collections.sort(r,(a,b)->Integer.compare(a.n,b.n));
        Round first=r.get(0),last=r.get(r.size()-1);
        s.totalLeft=Math.max(0,last.end-Math.max(now,first.start));
        if(now<first.start){s.untilStart=first.start-now;s.nextTable=seat(first,me);return s;}
        if(now>=last.end){s.round=r.size();s.ended=true;return s;}
        for(int i=0;i<r.size();i++){
            Round x=r.get(i);
            if(now>=x.start&&now<x.end){
                s.round=i;s.table=seat(x,me);s.roundLeft=x.end-now;
                if(i+1<r.size()){s.nextTable=seat(r.get(i+1),me);s.moving=s.nextTable!=0&&s.nextTable!=s.table;}
                for(Map.Entry<String,Integer> e:x.seats.entrySet())if(!e.getKey().equals(me)&&s.table!=0&&e.getValue()==s.table)s.tablemates.add(e.getKey());
                Collections.sort(s.tablemates);
                return s;
            }
        }
        return s;
    }
    private static int seat(Round r,String me){Integer t=r.seats.get(me);return t==null?0:t;}
    /** Everyone I sat with in each round that has started, for my history. */
    static List<String[]> met(List<Round> rounds,String me,long now){
        List<String[]> out=new ArrayList<>();
        for(Round r:rounds){
            if(r.start>now)continue;int t=seat(r,me);if(t==0)continue;
            for(Map.Entry<String,Integer> e:r.seats.entrySet())if(!e.getKey().equals(me)&&e.getValue()==t)out.add(new String[]{e.getKey(),String.valueOf(r.n),String.valueOf(t),String.valueOf(r.start),String.valueOf(r.end)});
        }
        return out;
    }
    static String clock(long ms){long s=Math.max(0,(ms+999)/1000);long h=s/3600,m=s%3600/60,x=s%60;return h>0?String.format(Locale.US,"%d:%02d:%02d",h,m,x):String.format(Locale.US,"%02d:%02d",m,x);}
}
