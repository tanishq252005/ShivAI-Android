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
        System.out.println("PASS: English/Hindi self-introduction, provisional same-session identity, registered voice, unknown rejection and consent.");
    }
}
