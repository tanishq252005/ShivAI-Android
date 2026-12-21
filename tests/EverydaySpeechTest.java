package com.shivai.memory;

import java.io.FileInputStream;
import java.util.*;

/** Everyday phrases must not become people; real introductions must survive. */
public final class EverydaySpeechTest {
    private static final String[] ORDINARY={
        "call me once you reach","please call me again","call me asap","call me immediately","call me up","call me whenever you are free","call me directly","call me sometime","please call me on Monday","call me regarding the invoice","call me about the budget",
        "main theek hoon","main thik hun","main ghar pe hoon","main ja raha hoon","main aa rahi hu","main yahan hoon","main taiyaar hoon","main office mein hoon","main busy hoon","main bilkul ready hoon","main bhi hoon","main khush hoon","main sahi hoon",
        "मैं ठीक हूँ","मैं घर पर हूँ","मैं तैयार हूँ","मैं खुश हूँ","मैं यहाँ हूँ","मैं जा रहा हूँ","मैं भी हूँ","मैं ऑफिस में हूँ",
        "this is important","This is great.","i am here","I am Indian","hello this is urgent","hi i am back","hi I'm good","Hello this is about the invoice","I'm okay","hey i am outside"};
    private static final String[][] NAMES={
        {"my name is Rahul","Rahul"},{"call me Raj","Raj"},{"main Rahul hoon","Rahul"},{"मेरा नाम राहुल है","राहुल"},{"मैं राहुल हूँ","राहुल"},{"hi i am Priya Sharma","Priya Sharma"},
        {"main Priya Sharma hoon","Priya Sharma"},{"Myself Aman","Aman"},{"mera naam Arjun hai","Arjun"},{"my name is Khushi","Khushi"},{"main Khushi hoon","Khushi"},{"my name is Tanishq and I will send it","Tanishq"}};
    public static void main(String[] args)throws Exception{
        int wrong=0,missed=0;
        for(String s:ORDINARY)if(NameDetector.find(s)!=null){wrong++;System.out.println("Invented a name in: "+s);}
        for(String[] s:NAMES){NameDetector.Intro i=NameDetector.find(s[0]);if(i==null||!i.name.equals(s[1])){missed++;System.out.println("Missed name in: "+s[0]);}}
        double[] voice=new double[512];voice[0]=1;
        List<ConversationIdentity.Identity> ids=ConversationIdentity.identify(Arrays.asList(
            new ConversationIdentity.Utterance(0,"main theek hoon",voice,400,0),
            new ConversationIdentity.Utterance(5,"The report is ready",voice,400,1)),Collections.emptyList(),true);
        boolean alias=false;for(ConversationIdentity.Identity id:ids)alias|=id.name!=null;
        boolean kept;
        try(FileInputStream in=new FileInputStream(args[0])){
            List<NoteEngine.Note> n=new NoteEngine(in).notesForLine(1,0,"call me again about the budget tomorrow");
            kept=n.size()==1&&n.get(0).text.contains("again");
        }
        System.out.println("EVERYDAY ordinary_wrong="+wrong+"/"+ORDINARY.length+" names_correct="+(NAMES.length-missed)+"/"+NAMES.length+" false_voice_alias="+alias+" note_words_kept="+kept);
        if(wrong+missed>0||alias||!kept)throw new AssertionError("Everyday speech checks failed");
        System.out.println("PASS: everyday speech is not mistaken for names");
    }
}
