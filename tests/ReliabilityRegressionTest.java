package com.shivai.memory;

import java.io.*;
import java.util.*;

public final class ReliabilityRegressionTest {
    static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
    static void name(String text,String expected){NameDetector.Intro i=NameDetector.find(text);check(Objects.equals(i==null?null:i.name,expected),text+" -> "+(i==null?null:i.name));}
    public static void main(String[] args)throws Exception{
        name("Hi, I'm Rahul Sharma.","Rahul Sharma");
        name("Hi, I am Rahul Sharma.","Rahul Sharma");
        name("Main Rahul hoon.","Rahul");
        name("I am Rahul Sharma.","Rahul Sharma");
        name("I am working today.",null);
        name("My name is Rahul Sharma nice to meet you","Rahul Sharma");
        name("Call me a taxi",null);
        name("Hi, I'm working on a project",null);
        name("I met Rahul today",null);
        name("मेरा नाम राहुल है","राहुल");
        name("mera naam Riya hai, aur main report bhejungi","Riya");
        List<ConversationIdentity.Reference> known=Arrays.asList(
                new ConversationIdentity.Reference("Rahul",Collections.singletonList(new double[]{1,0,0}),false,"person:1"),
                new ConversationIdentity.Reference("Rahul",Collections.singletonList(new double[]{0,1,0}),false,"person:2"));
        List<ConversationIdentity.Identity> result=ConversationIdentity.identify(Arrays.asList(
                new ConversationIdentity.Utterance(0,"I will send the report",new double[]{1,0,0},300),
                new ConversationIdentity.Utterance(2,"I will arrange the demo",new double[]{0,1,0},300),
                new ConversationIdentity.Utterance(4,"Ambiguous voice",new double[]{.71,.70,0},300)),known,true);
        check("person:1".equals(result.get(0).key),"same-name first identity");
        check("person:2".equals(result.get(1).key),"same-name second identity");
        check(result.get(2).name==null,"near tie must remain unknown");
        varSameNameAlias();
        List<ConversationIdentity.Identity> disputed=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"My name is Riya",new double[]{1,0},300),
            new ConversationIdentity.Utterance(2,"My name is Priya",new double[]{1,0},300),
            new ConversationIdentity.Utterance(4,"Send the report",new double[]{1,0},300)),Collections.emptyList(),true);
        check("intro_conflict".equals(disputed.get(0).kind)&&"intro_conflict".equals(disputed.get(1).kind),"contradicting self-introductions require review");
        check(disputed.get(2).name==null,"conflicting names must not propagate");
        name("Hi I am speaking to you",null);
        name("I am recording the meeting",null);
        List<ConversationIdentity.Identity> anonymous=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"first",new double[]{1,0},300),
            new ConversationIdentity.Utterance(2,"second",new double[]{0,1},300),
            new ConversationIdentity.Utterance(4,"first again",new double[]{1,0},300)),Collections.emptyList(),true);
        check(anonymous.get(0).key.equals(anonymous.get(2).key),"unknown cluster repeated");
        check(!anonymous.get(0).key.equals(anonymous.get(1).key),"different unknown clusters");
        check(TranscriptPolicy.criticalConflict("The budget is fifty thousand rupees.","The budget is five thousand rupees."),"amount conflict");
        check(!TranscriptPolicy.accept("The budget is fifty thousand rupees.","The budget is five thousand rupees."),"do not silently replace amount");
        check(TranscriptPolicy.criticalConflict("We will meet Tuesday.","We will meet Monday."),"date conflict");
        check(TranscriptPolicy.criticalConflict("We will send it.","We will not send it."),"negation conflict");
        check(TranscriptPolicy.criticalConflict("My name is Riya.","My name is Priya."),"name conflict");
        check(TranscriptPolicy.accept("We will meet Monday.","we will meet monday"),"punctuation accepted");
        NoteEngine n=new NoteEngine(new FileInputStream(args[0]));
        List<NoteEngine.Note> notes=n.notesForLine(1,0,"We should meet Monday. No, actually make it Tuesday.");
        check(notes.stream().anyMatch(x->x.text.contains("Tuesday")&&x.category.contains("Correction")),"retain corrected date");
        check(n.notesForLine(2,0,"I will not send the report tomorrow.").stream().noneMatch(x->x.category.equals("Possible action")),"negative instruction not task");
        check(!n.notesForLine(3,0,"Tomorrow.").isEmpty(),"short time retained");
        check(!n.notesForLine(4,0,"Five thousand rupees.").isEmpty(),"short amount retained");
        List<NoteEngine.Note> longMeeting=new ArrayList<>();for(int i=0;i<30;i++)longMeeting.addAll(n.notesForLine(i,i,"We decided to use a different theme."));
        check(NoteEngine.select(longMeeting).size()==longMeeting.size(),"no silent 24-note truncation");
        System.out.println("PASS: 0.9.2 regression cases (text and synthetic vector tests; no real-speaker accuracy claim)");
    }
    static void varSameNameAlias(){
        List<ConversationIdentity.Reference> known=Collections.singletonList(new ConversationIdentity.Reference("Rahul",Collections.singletonList(new double[]{1,0}),false,"person:1"));
        List<ConversationIdentity.Identity> result=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"My name is Rahul",new double[]{0,1},300),
            new ConversationIdentity.Utterance(2,"I will send the report",new double[]{0,1},300)),known,true);
        check("intro_match".equals(result.get(1).kind)&&!"person:1".equals(result.get(1).key),"same-name introduction must not merge with existing profile");
    }
}
