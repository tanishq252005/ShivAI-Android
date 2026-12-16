package com.shivai.memory;

import java.util.*;

/** Session-scoped alias matching. No voice profile is enrolled from an introduction. */
final class ConversationIdentity {
    static final class Utterance {
        final long seconds; String text; final double[] voice; final int frames;
        Utterance(long s,String t,double[] v,int f){seconds=s;text=t;voice=v;frames=f;}
    }
    static final class Identity {
        final String name, kind;
        Identity(String n,String k){name=n;kind=k;}
    }
    static final class Reference {
        final String name; final List<double[]> voices; final boolean alias;
        Reference(String n,List<double[]> v,boolean a){name=n;voices=v;alias=a;}
        double similarity(double[] x){double best=-1;for(double[] v:voices)best=Math.max(best,SpeakerMath.cosine(x,v));return best;}
    }
    static List<Identity> identify(List<Utterance> statements,List<Reference> known,boolean allowMatching){
        // Collect all explicit introductions first, so speech earlier or later in the
        // same conversation may use a tentative name when the acoustic evidence agrees.
        Map<String,Reference> refs=new LinkedHashMap<>();
        if(allowMatching){
            for(Reference r:known)refs.put(r.name.toLowerCase(Locale.ROOT),r);
            for(Utterance u:statements){
                NameDetector.Intro intro=NameDetector.find(u.text);
                if(intro==null||u.voice==null||u.frames<100)continue;
                String key=intro.name.toLowerCase(Locale.ROOT);Reference existing=refs.get(key);
                if(existing==null)refs.put(key,new Reference(intro.name,new ArrayList<>(Collections.singletonList(u.voice)),true));
                else if(existing.alias&&existing.voices.size()<5)existing.voices.add(u.voice);
            }
        }
        List<Identity> out=new ArrayList<>();
        for(Utterance u:statements){
            NameDetector.Intro intro=NameDetector.find(u.text);
            // A stated name is visible as a self-introduction even if a similar voice
            // also produces a candidate. It remains unconfirmed.
            if(intro!=null){out.add(new Identity(intro.name,"intro"));continue;}
            if(!allowMatching||u.voice==null||u.frames<100){out.add(new Identity(null,null));continue;}
            double best=-1,second=-1;Reference winner=null;
            for(Reference r:refs.values()){
                double score=r.similarity(u.voice);
                if(score>best){second=best;best=score;winner=r;}else if(score>second)second=score;
            }
            int tier=SpeakerMath.tier(best,second,u.frames);
            if(winner==null||tier==0||(winner.alias&&tier<2))out.add(new Identity(null,null));
            else out.add(new Identity(winner.name,winner.alias?"intro_match":tier==2?"high":"medium"));
        }
        return out;
    }
}
