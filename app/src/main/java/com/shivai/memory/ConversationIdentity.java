package com.shivai.memory;

import java.util.*;

/** Session-only aliases. Names are labels, never identifiers. */
final class ConversationIdentity {
    static final class Utterance {
        final long seconds; String text; final double[] voice; final int frames; final int segment; final String alternative; final boolean weakIntro,mixedVoice,provisionalVoice;
        Utterance(long s,String t,double[] v,int f){this(s,t,v,f,-1);}
        Utterance(long s,String t,double[] v,int f,int position){this(s,t,v,f,position,null);}
        Utterance(long s,String t,double[] v,int f,int position,String alt){this(s,t,v,f,position,alt,false);}
        Utterance(long s,String t,double[] v,int f,int position,String alt,boolean weak){this(s,t,v,f,position,alt,weak,false);}
        Utterance(long s,String t,double[] v,int f,int position,String alt,boolean weak,boolean mixed){this(s,t,v,f,position,alt,weak,mixed,false);}
        Utterance(long s,String t,double[] v,int f,int position,String alt,boolean weak,boolean mixed,boolean provisional){seconds=s;text=t;voice=v;frames=f;segment=position;alternative=alt;weakIntro=weak;mixedVoice=mixed;provisionalVoice=provisional;}
        boolean disputedIntro(){return NameDetector.contradictory(text)||TranscriptPolicy.introDisagreement(text,alternative);}
    }
    static final class Identity {
        final String name, kind, key;
        Identity(String n,String k){this(n,k,null);}
        Identity(String n,String k,String id){name=n;kind=k;key=id;}
    }
    static final class Reference {
        final String name, key; final List<double[]> voices; final boolean alias,shared;
        Reference(String n,List<double[]> v,boolean a){this(n,v,a,UUID.randomUUID().toString());}
        Reference(String n,List<double[]> v,boolean a,String id){this(n,v,a,id,false);}
        Reference(String n,List<double[]> v,boolean a,String id,boolean unverified){name=n;voices=v;alias=a;key=id;shared=unverified;}
        double similarity(double[] x){return SpeakerMath.profileSimilarity(x,voices);}
    }
    /** Two saved copies of one person are not rivals: same name and same voice. */
    static boolean samePerson(Reference a,Reference b){
        if(a==b)return true;
        if(a.name==null||b.name==null||!a.name.trim().equalsIgnoreCase(b.name.trim()))return false;
        for(double[] v:a.voices)if(b.similarity(v)>=.70)return true;
        return false;
    }
    /** Best score among other people. */
    private static double rival(List<Reference> refs,Reference winner,double[] voice){
        double second=-1;
        if(winner!=null)for(Reference r:refs)if(!samePerson(winner,r))second=Math.max(second,r.similarity(voice));
        return second;
    }
    static List<Identity> identify(List<Utterance> statements,List<Reference> known,boolean allowMatching){
        // A separately recognized spelling can help a misheard introduction,
        // but only for temporally adjacent, strongly matching clean speech.
        // It never creates a session alias or enrolls a voice automatically.
        Map<Utterance,String> spelled=new IdentityHashMap<>();
        if(allowMatching)for(int i=1;i<statements.size();i++){
            Utterance first=statements.get(i-1),second=statements.get(i);
            NameDetector.Intro intro=NameDetector.find(first.text);
            String spelling=NameDetector.spellingFollowup(second.text);
            if(intro==null||spelling==null||first.mixedVoice||second.mixedVoice||first.provisionalVoice||second.provisionalVoice||
                first.frames<100||second.frames<100||first.segment<0||second.segment!=first.segment+1||
                second.seconds<first.seconds||second.seconds-first.seconds>20||
                SpeakerMath.cosine(first.voice,second.voice)<.85)continue;
            // If ASR gave another spelling or the name belongs to another
            // registered voice, leave the existing candidate untouched.
            if(second.alternative!=null&&!second.alternative.trim().isEmpty()&&
                !spelling.equalsIgnoreCase(NameDetector.spellingFollowup(second.alternative)))continue;
            boolean knownVoice=false;
            for(Reference r:known)if(r.similarity(first.voice)>=.70||r.similarity(second.voice)>=.70){knownVoice=true;break;}
            if(knownVoice||NameDetector.contradictory(first.text))continue;
            spelled.put(first,spelling);spelled.put(second,spelling);
        }
        List<Reference> refs=new ArrayList<>();
        List<double[]> disputed=new ArrayList<>();
        if(allowMatching){
            refs.addAll(known);
            // Link an explicit introduction to acoustic evidence only if it
            // agrees with the best available profile. Conflicting names remain
            // visible in the words, but cannot teach a misleading session alias.
            int aliasId=0;
            for(Utterance u:statements){
                if(u.mixedVoice||u.provisionalVoice||spelled.containsKey(u))continue;
                if(u.disputedIntro()){
                    if(u.voice!=null&&u.frames>=100&&disputed.size()<24)disputed.add(u.voice);
                    continue;
                }
                NameDetector.Intro intro=NameDetector.find(u.text);
                if(intro==null||intro.weakSyntax||u.weakIntro||u.voice==null||u.frames<100)continue;
                boolean unreliable=false;
                for(double[] v:disputed)if(SpeakerMath.cosine(u.voice,v)>=.78){unreliable=true;break;}
                if(unreliable)continue;
                Reference winner=null;double best=-1,second=-1;
                for(Reference r:refs){
                    double score=r.similarity(u.voice);
                    if(score>best){second=best;best=score;winner=r;}else second=Math.max(second,score);
                }
                second=rival(refs,winner,u.voice);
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
            if(spelled.containsKey(u)){out.add(new Identity(spelled.get(u),"low_confidence_intro"));continue;}
            NameDetector.Intro intro=NameDetector.find(u.text);
            if(u.mixedVoice){out.add(new Identity(intro==null?null:intro.name,"mixed_voice"));continue;}
            if(u.disputedIntro()){
                if(intro==null)intro=NameDetector.find(u.alternative);
                out.add(new Identity(intro==null?null:intro.name,"transcript_conflict"));continue;
            }
            if(intro!=null&&(u.weakIntro||intro.weakSyntax)){
                out.add(new Identity(intro.name,"low_confidence_intro"));continue;
            }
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
            // Prefer the sample recorded on this phone over a shared copy of the same person.
            if(winner!=null&&winner.shared)for(Reference r:refs)if(!r.shared&&!r.alias&&samePerson(winner,r)&&r.similarity(u.voice)>=.70){winner=r;best=r.similarity(u.voice);break;}
            second=rival(refs,winner,u.voice);
            int tier=SpeakerMath.tier(best,second,u.frames);
            if(intro!=null){
                out.add(new Identity(intro.name,"intro",winner!=null&&tier==2&&winner.name.equalsIgnoreCase(intro.name)?winner.key:null));
                continue;
            }
            if(u.provisionalVoice){
                if(winner!=null&&!winner.alias&&SpeakerMath.provisionalSuggestion(best,second,u.frames,winner.voices.size()))out.add(new Identity(winner.name,winner.shared?"shared_match":"medium",winner.key));
                else out.add(new Identity(null,"ambiguous_voice"));
                continue;
            }
            if(winner!=null&&tier==0&&best>=.70){out.add(new Identity(null,"ambiguous_voice"));continue;}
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
            }else out.add(new Identity(winner.name,winner.alias?"intro_match":winner.shared?"shared_match":tier==2?"high":"medium",winner.key));
        }
        return out;
    }
}
