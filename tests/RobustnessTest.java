package com.shivai.memory;

import java.io.FileInputStream;
import java.util.*;

/** Odd, damaged and very long text must never crash or freeze the app. */
public final class RobustnessTest {
    private static final String[] PARTS={"my name is","call me","main","hoon","मैं","हूँ","मेरा नाम","राहुल","Rahul","a b c d","r-a-h-u-l","spelled","five","thousand","lakh","crore","hundred","and","₹","$","10,000","1,2,3","१२३","٣","5:30","99999999999999999999999","-","--",".","...","!?","।","\n","\t","\u200d","\ufffd","😀","é","not","don't","Monday","budget","please send","no,","[music]","thanks for watching","\"","'","%","_","{}","<b>"};
    private static void exercise(NoteEngine notes,String a,String b){
        NameDetector.find(a);NameDetector.contradictory(a);NameDetector.spellingFollowup(a);
        CriticalFacts.tokens(a);CriticalFacts.claimCues(a);CriticalFacts.sensitive(a);CriticalFacts.conflictingCurrency(a);
        TranscriptPolicy.valid(a,b);TranscriptPolicy.review(a,b,a,.95,.8,5);MixedText.combine(a,b);MixedText.factsDiffer(a,b);NameMatch.repair(a,Arrays.asList("Asha",b));TranscriptPolicy.refinementPriority(a,.8,.5);
        NameEvidence.supported(a,Collections.emptyList());
        NoteEngine.select(notes.notesForLine(1,0,a));SpeechAccuracy.words(a);
        ShareText.build("d",Collections.emptyMap(),Collections.singletonList(new ShareText.Row(0,"x",false,a,b)));
        double[] v=new double[512];v[0]=1;
        ConversationIdentity.identify(Arrays.asList(new ConversationIdentity.Utterance(0,a,v,400,0,b),new ConversationIdentity.Utterance(2,b,v,400,1,a)),Collections.emptyList(),true);
    }
    public static void main(String[] args)throws Exception{
        NoteEngine notes;try(FileInputStream in=new FileInputStream(args[0])){notes=new NoteEngine(in);}
        Random random=new Random(912);long worst=0;int cases=20000;
        for(int i=0;i<cases;i++){
            String[] made=new String[2];
            for(int k=0;k<2;k++){StringBuilder s=new StringBuilder();int n=random.nextInt(14);for(int j=0;j<n;j++){s.append(PARTS[random.nextInt(PARTS.length)]);if(random.nextInt(8)>0)s.append(' ');}made[k]=s.toString();}
            long t=System.nanoTime();
            try{exercise(notes,made[0],made[1]);}catch(Throwable e){throw new AssertionError("Crashed on: "+made[0]+" | "+made[1],e);}
            worst=Math.max(worst,System.nanoTime()-t);
        }
        // Users can paste long text into a passage. Android threads have small stacks.
        for(String unit:new String[]{"word ","a ","Rahul ","five ","राहुल ","! ","my name is Rahul. ","a-b-c-d ","ha ha ha "}){
            StringBuilder s=new StringBuilder();while(s.length()<20000)s.append(unit);final String text=s.toString();
            final Throwable[] error={null};
            Thread t=new Thread(null,()->{try{exercise(notes,text,"short");}catch(Throwable e){error[0]=e;}},"small-stack",1024*1024);
            long begin=System.nanoTime();t.setDaemon(true);t.start();t.join(20000);
            if(t.isAlive())throw new AssertionError("Froze on long text: "+unit);
            if(error[0]!=null)throw new AssertionError("Crashed on long text: "+unit,error[0]);
            long ms=(System.nanoTime()-begin)/1000000;if(ms>2000)throw new AssertionError("Too slow on long text: "+unit+" "+ms+" ms");
            System.out.println("long text '"+unit.trim()+"' ms="+(System.nanoTime()-begin)/1000000);
        }
        System.out.println("PASS: "+cases+" random passages and long pasted text, slowest passage "+worst/1000000+" ms");
    }
}
