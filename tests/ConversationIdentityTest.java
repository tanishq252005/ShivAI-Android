package com.shivai.memory;

import java.util.*;

public class ConversationIdentityTest {
    static void eq(String a,String b){if(!Objects.equals(a,b))throw new AssertionError("expected "+b+" got "+a);}
    static void check(boolean q,String m){if(!q)throw new AssertionError(m);}
    public static void main(String[] args){
        eq(NameDetector.find("Hello, my name is Tanishq Vishwakarma. I will send the report.").name,"Tanishq Vishwakarma");
        eq(NameDetector.find("My name is Riya and I will handle testing").name,"Riya");
        eq(NameDetector.find("मेरा नाम राहुल है। मैं कल रिपोर्ट भेजूंगा।").name,"राहुल");
        eq(NameDetector.find("mera naam riya hai aur main report bhejungi").name,"Riya");
        check(NameDetector.find("I am working on an application.")==null,"not an intro");
        check(NameDetector.find("His name is Rahul.")==null,"third party not intro");
        eq(NameDetector.find("mera nam hai tanishq aur main").name,"Tanishq");
        eq(NameDetector.find("मेरा नाम है प्रिया।").name,"प्रिया");
        check(NameDetector.find("call me back tomorrow")==null,"callback not introduction");
        List<ConversationIdentity.Utterance> lines=Arrays.asList(
            new ConversationIdentity.Utterance(0,"The report is ready.",new double[]{0,1,0},180),
            new ConversationIdentity.Utterance(1,"Hello, my name is Riya. I am testing.",new double[]{0,1,0},180),
            new ConversationIdentity.Utterance(2,"I will send the report tomorrow.",new double[]{0,.99,.01},150),
            new ConversationIdentity.Utterance(3,"The project is ready.",new double[]{1,0,0},140),
            new ConversationIdentity.Utterance(4,"Another speaker.",new double[]{0,0,1},160)
        );
        List<ConversationIdentity.Reference> known=Collections.singletonList(new ConversationIdentity.Reference("Tanishq",Collections.singletonList(new double[]{1,0,0}),false));
        List<ConversationIdentity.Identity> names=ConversationIdentity.identify(lines,known,true);
        eq(names.get(0).name,"Riya");eq(names.get(0).kind,"intro_match");
        eq(names.get(1).name,"Riya");eq(names.get(1).kind,"intro");
        eq(names.get(2).name,"Riya");eq(names.get(2).kind,"intro_match");
        eq(names.get(3).name,"Tanishq");eq(names.get(3).kind,"high");
        eq(names.get(4).name,null);
        List<ConversationIdentity.Identity> noMatch=ConversationIdentity.identify(lines,known,false);
        eq(noMatch.get(1).name,"Riya");eq(noMatch.get(2).name,null);
        check(known.size()==1,"known voice references not enrolled from intro");
        List<ConversationIdentity.Identity> contested=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"My name is Rahul.",new double[]{0,1,0},200,0,"My name is Ray."),
            new ConversationIdentity.Utterance(2,"Send the report.",new double[]{0,1,0},200,1,null)),Collections.emptyList(),true);
        eq(contested.get(0).name,"Rahul");
        eq(contested.get(0).kind,"transcript_conflict");
        eq(contested.get(0).key,null);
        eq(contested.get(1).name,null);
        List<ConversationIdentity.Identity> weak=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"My name is Ron.",new double[]{0,1,0},200,0,null,true),
            new ConversationIdentity.Utterance(2,"Send the report.",new double[]{0,1,0},200,1,null)),Collections.emptyList(),true);
        eq(weak.get(0).name,"Ron");
        eq(weak.get(0).kind,"low_confidence_intro");
        eq(weak.get(0).key,null);
        eq(weak.get(1).name,null);
        check(NameDetector.contradictory("My name is Rahul. My name is Arjun."),"multiple introductions detected");
        check(!NameDetector.contradictory("My name is Rahul. My name is Rahul."),"repeated identical name");
        check(NameDetector.find("I told myself Rahul would be here.")==null,"reflexive pronoun not an introduction");
        eq(NameDetector.find("Myself Arjun. I will test.").name,"Arjun");
        List<ConversationIdentity.Identity> mixed=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"My name is Rahul.",null,400,0,null,false,true),
            new ConversationIdentity.Utterance(2,"Report ready.",new double[]{1,0,0},200,1,null)),Collections.emptyList(),true);
        eq(mixed.get(0).kind,"mixed_voice");eq(mixed.get(0).key,null);eq(mixed.get(1).name,null);
        eq(NameDetector.find("my name is t a n i s h q and i will send it").name,"Tanishq");
        eq(NameDetector.find("i am tanishq").name,"Tanishq");
        check(NameDetector.find("i am tanishq").weakSyntax,"bare lowercase introduction is tentative only");
        NameDetector.Intro spelledCorrection=NameDetector.find("My name is Ray. Spelled R-A-I.");
        check(spelledCorrection!=null&&"Rai".equals(spelledCorrection.name)&&spelledCorrection.weakSyntax,"explicit spelling correction remains provisional");
        check(NameDetector.find("My name is Ray. My friend spelled A-D-I-T-I.").name.equals("Ray"),"third party spelling does not alter own name");
        check(NameDetector.find("i am manager")==null,"occupation is not a name");
        check(NameDetector.contradictory("Hi, I am Rahul. My name is Arjun."),"earliest greeting and explicit introduction conflict");
        List<ConversationIdentity.Identity> bare=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"i am tanishq",new double[]{1,0,0},200,0,null,false,false),
            new ConversationIdentity.Utterance(2,"Other words",new double[]{1,0,0},200,1,null,false,false)),Collections.emptyList(),true);
        eq(bare.get(0).kind,"low_confidence_intro");eq(bare.get(1).name,null);
        List<ConversationIdentity.Utterance> splitSpelling=Arrays.asList(
            new ConversationIdentity.Utterance(0,"My name is Nisha.",new double[]{0,1,0},260,0,null,true),
            new ConversationIdentity.Utterance(4,"It is spelled N-E-S-H-A.",new double[]{0,.99,.01},270,1,null,true),
            new ConversationIdentity.Utterance(8,"I will send the report.",new double[]{0,1,0},240,2,null));
        List<ConversationIdentity.Identity> split=ConversationIdentity.identify(splitSpelling,known,true);
        eq(split.get(0).name,"Nesha");eq(split.get(0).kind,"low_confidence_intro");eq(split.get(0).key,null);
        eq(split.get(1).name,"Nesha");eq(split.get(2).name,null);
        List<ConversationIdentity.Utterance> different=Arrays.asList(splitSpelling.get(0),
            new ConversationIdentity.Utterance(4,"It is spelled N-E-S-H-A.",new double[]{0,0,1},270,1,null));
        eq(ConversationIdentity.identify(different,known,true).get(0).name,"Nisha");
        eq(ConversationIdentity.identify(splitSpelling,known,false).get(0).name,"Nisha");
        check(NameDetector.spellingFollowup("My friend spelled N-E-S-H-A.")==null,"third-party spelling not linked");
        System.out.println("PASS: English/Hindi self-introduction, provisional same-session identity, registered voice, unknown rejection and consent.");
    }
}

