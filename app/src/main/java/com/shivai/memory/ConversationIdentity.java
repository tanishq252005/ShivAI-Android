package com.shivai.memory;

import java.util.*;

/** Session-only aliases. Names are labels, never identifiers. */
final class ConversationIdentity {
    static final class Utterance {
        final long seconds; String text; final double[] voice; final int frames; final int segment;
        Utterance(long s,String t,double[] v,int f){this(s,t,v,f,-1);}
        Utterance(long s,String t,double[] v,int f,int position){seconds=s;text=t;voice=v;frames=f;segment=position;}
    }
    static final class Identity {
        final String name, kind, key;
        Identity(String n,String k){this(n,k,null);}
        Identity(String n,String k,String id){name=n;kind=k;key=id;}
    }
    static final class Reference {
        final String name, key; final List<double[]> voices; final boolean alias;
        Reference(String n,List<double[]> v,boolean a){this(n,v,a,UUID.randomUUID().toString());}
        Reference(String n,List<double[]> v,boolean a,String id){name=n;voices=v;alias=a;key=id;}
        double similarity(double[] x){return SpeakerMath.profileSimilarity(x,voices);}
    }
    static List<Identity> identify(List<Utterance> statements,List<Reference> known,boolean allowMatching){
        List<Reference> refs=new ArrayList<>();
        List<double[]> disputed=new ArrayList<>();
        if(allowMatching){
            refs.addAll(known);
            // Link an explicit introduction to acoustic evidence only if it
            // agrees with the best available profile. Conflicting names remain
            // visible in the words, but cannot teach a misleading session alias.
            int aliasId=0;
            for(Utterance u:statements){
                NameDetector.Intro intro=NameDetector.find(u.text);
                if(intro==null||u.voice==null||u.frames<100)continue;
                Reference winner=null;double best=-1,second=-1;
                for(Reference r:refs){
                    double score=r.similarity(u.voice);
                    if(score>best){second=best;best=score;winner=r;}else second=Math.max(second,score);
                }
                if(winner!=null&&best>=.78&&!winner.name.equalsIgnoreCase(intro.name)){
                    // The same apparent voice gave another name, or conflicts
                    // with an enrolled profile. Don't guess which is correct.
                    if(disputed.size()<24)disputed.add(u.voice);
                }else if(winner!=null&&winner.name.equalsIgnoreCase(intro.name)&&SpeakerMath.tier(best,second,u.frames)==2){
                    if(winner.alias&&winner.voices.size()<5)winner.voices.add(u.voice);
                }else if(best<.70&&aliasId<24){
                    refs.add(new Reference(intro.name,new ArrayList<>(Collections.singletonList(u.voice)),true,"session:"+aliasId++));
                }
            }
        }
        List<Identity> out=new ArrayList<>();List<Reference> unknown=new ArrayList<>();
        for(Utterance u:statements){
            NameDetector.Intro intro=NameDetector.find(u.text);
            boolean conflict=false;
            if(allowMatching&&u.voice!=null&&u.frames>=100)
                for(double[] voice:disputed)if(SpeakerMath.cosine(u.voice,voice)>=.78){conflict=true;break;}
            if(!allowMatching||u.voice==null||u.frames<100||conflict){
                out.add(intro!=null?new Identity(intro.name,conflict?"intro_conflict":"intro"):new Identity(null,null));continue;
            }
            double best=-1,second=-1;Reference winner=null;
            for(Reference r:refs){
                double score=r.similarity(u.voice);
                if(score>best){second=best;best=score;winner=r;}else if(score>second)second=score;
            }
            int tier=SpeakerMath.tier(best,second,u.frames);
            if(intro!=null){
                out.add(new Identity(intro.name,"intro",winner!=null&&tier==2&&winner.name.equalsIgnoreCase(intro.name)?winner.key:null));
                continue;
            }
            if(winner==null||tier==0||(winner.alias&&tier<2)){
                // Ephemeral, provisional unknown clusters. They are never registered profiles.
                Reference cluster=null;double first=-1,next=-1;
                for(Reference r:unknown){double score=r.similarity(u.voice);if(score>first){next=first;first=score;cluster=r;}else next=Math.max(next,score);}
                if(cluster!=null&&SpeakerMath.tier(first,next,u.frames)==2){
                    if(cluster.voices.size()<3)cluster.voices.add(u.voice);
                }else if(first<.70&&unknown.size()<24){
                    cluster=new Reference(null,new ArrayList<>(Collections.singletonList(u.voice)),true,"unknown:"+(unknown.size()+1));unknown.add(cluster);
                }else cluster=null;
                out.add(new Identity(null,null,cluster==null?null:cluster.key));
            }else out.add(new Identity(winner.name,winner.alias?"intro_match":tier==2?"high":"medium",winner.key));
        }
        return out;
    }
}
