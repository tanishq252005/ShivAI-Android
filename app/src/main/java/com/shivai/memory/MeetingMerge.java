package com.shivai.memory;

import java.util.*;

/** Combine recordings of one conversation made on several phones.
 * Each phone knows its owner's voice best and is usually nearest to them, so a
 * passage its owner spoke is taken from that phone. Phone clocks are not
 * trusted: recordings are lined up by the words that both phones heard.
 * Repeatable: the result can be combined with a third or fourth phone. */
final class MeetingMerge {
    static final class Line {
        final long seconds;final String text;
        /** Name confirmed by a user, or null. */ final String confirmed;
        /** Owner of the phone that recognised its own registered voice, or null. */ final String owner;
        /** Other tentative name, or null. */ final String suggested;
        final String alternative;final boolean conflict;/** Words taken from another phone's file, not heard here. */ boolean imported;
        Line(long s,String t,String confirmed,String owner,String suggested,String alternative){this(s,t,confirmed,owner,suggested,alternative,false);}
        Line(long s,String t,String confirmed,String owner,String suggested,String alternative,boolean conflict){
            seconds=s;text=t;this.confirmed=confirmed;this.owner=owner;this.suggested=suggested;this.alternative=alternative;this.conflict=conflict;
        }
        String claim(){return confirmed!=null?confirmed:owner;}
    }
    private static Line copy(Line l,long seconds){Line c=new Line(seconds,l.text,l.confirmed,l.owner,l.suggested,l.alternative,l.conflict);c.imported=l.imported;return c;}
    /** A received file is someone else's claim. Its confirmed names become
     * suggestions, and it may never speak for this phone's owner. */
    static List<Line> received(List<Line> lines,String localOwner){
        List<Line> out=new ArrayList<>();
        for(Line l:lines){
            String owner=l.owner!=null&&localOwner!=null&&l.owner.trim().equalsIgnoreCase(localOwner.trim())?null:l.owner;
            String suggested=l.confirmed!=null?l.confirmed:owner==null&&l.owner!=null?l.owner:l.suggested;
            if(suggested!=null&&localOwner!=null&&suggested.trim().equalsIgnoreCase(localOwner.trim()))suggested=null;
            Line c=new Line(l.seconds,l.text,null,l.confirmed!=null?null:owner,suggested,l.alternative,l.conflict);c.imported=true;out.add(c);
        }
        return out;
    }
    static final class Result {
        final List<Line> lines;final int matched,onlyFirst,onlySecond,conflicts;final long offset;
        Result(List<Line> l,int m,int a,int b,int c,long o){lines=l;matched=m;onlyFirst=a;onlySecond=b;conflicts=c;offset=o;}
    }
    private static final int MAX_LINES=3000,MAX_WORDS=120;private static final long LIMIT_NANOS=15_000_000_000L;
    /** Words in common and in order, as a share of the shorter passage. */
    static double overlap(List<String> a,List<String> b){
        if(a.isEmpty()||b.isEmpty())return 0;
        int[] row=new int[b.size()+1];
        for(String x:a){int diagonal=0;for(int j=1;j<=b.size();j++){int old=row[j];row[j]=x.equals(b.get(j-1))?diagonal+1:Math.max(row[j],row[j-1]);diagonal=old;}}
        return (double)row[b.size()]/Math.min(a.size(),b.size());
    }
    private static boolean same(List<String> a,List<String> b,long gap){
        int shorter=Math.min(a.size(),b.size());
        if(shorter<3)return gap<=3&&a.equals(b);
        return gap<=10&&overlap(a,b)>=.6;
    }
    private static void drop(Map<Long,Integer> counts,long key){int n=counts.get(key)-1;if(n==0)counts.remove(key);else counts.put(key,n);}
    /** Seconds to add to the second recording, or null if they do not match. */
    static Long align(List<List<String>> a,List<Line> first,List<List<String>> b,List<Line> second){
        Map<String,Integer> common=new HashMap<>();
        for(List<String> words:a)for(String w:new HashSet<>(words))common.merge(w,1,Integer::sum);
        List<long[]> pairs=new ArrayList<>();
        long began=System.nanoTime();
        search:for(int i=0;i<a.size();i++){
            if(System.nanoTime()-began>LIMIT_NANOS)break;
            if(a.get(i).size()<4)continue;
            Set<String> own=new HashSet<>(a.get(i));
            for(int j=0;j<b.size();j++){
                if(b.get(j).size()<4)continue;
                int shared=0;for(String w:b.get(j))if(own.contains(w))shared++;
                if(shared<3||overlap(a.get(i),b.get(j))<.7)continue;
                pairs.add(new long[]{first.get(i).seconds-second.get(j).seconds,i,j});
                if(pairs.size()>=5000)break search;
            }
        }
        // One pass over sorted offsets, so a crafted file cannot stall the phone.
        Collections.sort(pairs,(x,y)->Long.compare(x[0],y[0]));
        int support=0,bestLow=0,bestHigh=0,low=0,high=0;Map<Long,Integer> left=new HashMap<>(),right=new HashMap<>();
        for(int p=0;p<pairs.size();p++){
            while(high<pairs.size()&&pairs.get(high)[0]-pairs.get(p)[0]<=4){left.merge(pairs.get(high)[1],1,Integer::sum);right.merge(pairs.get(high)[2],1,Integer::sum);high++;}
            while(pairs.get(p)[0]-pairs.get(low)[0]>4){drop(left,pairs.get(low)[1]);drop(right,pairs.get(low)[2]);low++;}
            int n=Math.min(left.size(),right.size());if(n>support){support=n;bestLow=low;bestHigh=high;}
        }
        List<Long> chosen=new ArrayList<>();for(int p=bestLow;p<bestHigh;p++)chosen.add(pairs.get(p)[0]);
        // Two matching passages are enough only for very short recordings.
        if(support<(Math.min(first.size(),second.size())<=6?2:3))return null;
        Collections.sort(chosen);return chosen.get(chosen.size()/2);
    }
    /** @return null when the recordings do not appear to be the same conversation. */
    static Result merge(List<Line> first,List<Line> second){
        if(first.isEmpty()||second.isEmpty()||first.size()>MAX_LINES||second.size()>MAX_LINES)return null;
        List<List<String>> a=words(first),b=words(second);
        Long offset=align(a,first,b,second);if(offset==null)return null;
        int n=first.size(),total=n+second.size();int[] parent=new int[total];for(int i=0;i<total;i++)parent[i]=i;
        long began=System.nanoTime();
        for(int i=0;i<n;i++)for(int j=0;j<second.size();j++){
            if((j&63)==0&&System.nanoTime()-began>LIMIT_NANOS)throw new IllegalStateException("Too much work for one file");
            long gap=Math.abs(first.get(i).seconds-second.get(j).seconds-offset);
            if(gap<=10&&same(a.get(i),b.get(j),gap))parent[root(parent,i)]=root(parent,n+j);
        }
        Map<Integer,List<Integer>> groups=new LinkedHashMap<>();
        for(int i=0;i<total;i++)groups.computeIfAbsent(root(parent,i),k->new ArrayList<>()).add(i);
        List<Line> out=new ArrayList<>();int matched=0,onlyA=0,onlyB=0,conflicts=0;
        for(List<Integer> group:groups.values()){
            List<Line> left=new ArrayList<>(),right=new ArrayList<>();
            for(int i:group)if(i<n)left.add(first.get(i));else{Line l=second.get(i-n);right.add(copy(l,l.seconds+offset));}
            if(right.isEmpty()){onlyA++;out.addAll(left);continue;}
            if(left.isEmpty()){onlyB++;out.addAll(right);continue;}
            matched++;
            Set<String> ca=claims(left),cb=claims(right);
            boolean conflict=!ca.isEmpty()&&!cb.isEmpty()&&Collections.disjoint(ca,cb);
            if(conflict)conflicts++;
            // Prefer the phone whose owner spoke, then the phone that heard more.
            boolean useLeft=ca.isEmpty()!=cb.isEmpty()?!ca.isEmpty():count(left)>=count(right);
            List<Line> keep=useLeft?left:right,other=useLeft?right:left;
            String mine=join(keep),theirs=join(other);
            boolean disputed=TranscriptPolicy.criticalConflict(theirs,mine)||keep.get(0).imported&&!other.get(0).imported&&!SpeechAccuracy.words(mine).equals(SpeechAccuracy.words(theirs));
            String suggestion=null;for(Line l:other)if(l.suggested!=null)suggestion=l.suggested;
            for(int k=0;k<keep.size();k++){
                Line l=keep.get(k);
                String alternative=l.alternative!=null?l.alternative:disputed&&k==0?theirs:null;
                String names=conflict?slash(ordered(ca,cb)):null;
                Line made=new Line(l.seconds,l.text,conflict?null:l.confirmed,conflict?null:l.owner,
                    conflict?names:l.suggested!=null?l.suggested:l.claim()==null?suggestion:null,alternative,conflict||l.conflict);
                made.imported=l.imported;out.add(made);
            }
        }
        long start=0;for(Line l:out)start=Math.min(start,l.seconds);
        if(start<0){List<Line> shifted=new ArrayList<>();for(Line l:out)shifted.add(copy(l,l.seconds-start));out=shifted;}
        Collections.sort(out,(x,y)->Long.compare(x.seconds,y.seconds));
        return new Result(out,matched,onlyA,onlyB,conflicts,offset);
    }
    private static List<String> ordered(Set<String> a,Set<String> b){List<String> all=new ArrayList<>(a);all.addAll(b);Collections.sort(all);return all;}
    private static String slash(List<String> names){StringBuilder s=new StringBuilder();for(String n:names)s.append(s.length()>0?" / ":"").append(n);return s.toString();}
    private static int root(int[] parent,int i){while(parent[i]!=i){parent[i]=parent[parent[i]];i=parent[i];}return i;}
    private static List<List<String>> words(List<Line> lines){List<List<String>> out=new ArrayList<>();for(Line l:lines){List<String> w=SpeechAccuracy.words(l.text);out.add(w.size()>MAX_WORDS?new ArrayList<>(w.subList(0,MAX_WORDS)):w);}return out;}
    private static Set<String> claims(List<Line> lines){Set<String> out=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(Line l:lines)if(l.claim()!=null)out.add(l.claim());return out;}
    private static int count(List<Line> lines){int n=0;for(Line l:lines)n+=SpeechAccuracy.words(l.text).size();return n;}
    private static String join(List<Line> lines){StringBuilder s=new StringBuilder();for(Line l:lines){if(s.length()>0)s.append(' ');s.append(l.text);}return s.toString();}
}
