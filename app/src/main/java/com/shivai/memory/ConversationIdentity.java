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
        double similarity(double[] x){double best=-1;for(double[] v:voices)best=Math.max(best,SpeakerMath.cosine(x,v));return best;}
    }
    static List<Identity> identify(List<Utterance> statements,List<Reference> known,boolean allowMatching){
        List<Reference> refs=new ArrayList<>();
        if(allowMatching){
            refs.addAll(known);
            // Associate introduction with a particular voice, not a matching spelling.
            int aliasId=0;
            for(Utterance u:statements){
                NameDetector.Intro intro=NameDetector.find(u.text);
                if(intro==null||u.voice==null||u.frames<100)continue;
                Reference winner=null;double best=-1,second=-1;
                for(Reference r:refs){
                    if(!r.name.equalsIgnoreCase(intro.name))continue;
                    double score=r.similarity(u.voice);
                    if(score>best){second=best;best=score;winner=r;}else second=Math.max(second,score);
                }
                if(winner!=null&&SpeakerMath.tier(best,second,u.frames)==2){
                    if(winner.alias&&winner.voices.size()<5)winner.voices.add(u.voice);
                }else if(best<.70){
                    refs.add(new Reference(intro.name,new ArrayList<>(Collections.singletonList(u.voice)),true,"session:"+aliasId++));
                }
                // Ambiguous evidence is not used to enroll or reinforce an alias.
            }
        }
        List<Identity> out=new ArrayList<>();List<Reference> unknown=new ArrayList<>();
        for(Utterance u:statements){
            NameDetector.Intro intro=NameDetector.find(u.text);
            if(intro!=null){out.add(new Identity(intro.name,"intro"));continue;}
            if(!allowMatching||u.voice==null||u.frames<100){out.add(new Identity(null,null));continue;}
            double best=-1,second=-1;Reference winner=null;
            for(Reference r:refs){
                double score=r.similarity(u.voice);
                if(score>best){second=best;best=score;winner=r;}else if(score>second)second=score;
            }
            int tier=SpeakerMath.tier(best,second,u.frames);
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
