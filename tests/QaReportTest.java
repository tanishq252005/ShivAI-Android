package com.shivai.memory;

import java.util.*;

/** Failures found by the independent QA report on 0.9.17, kept as tests. */
public final class QaReportTest {
    private static int failures;
    private static void require(boolean ok,String why){if(!ok){failures++;System.out.println("  FAIL "+why);}}
    private static void strong(String text,String name){
        NameDetector.Intro i=NameDetector.find(text);
        require(i!=null&&name.equals(i.name)&&!i.weakSyntax,text+" -> "+(i==null?"nothing":i.name+(i.weakSyntax?" (weak)":"")));
    }
    private static void notStrong(String text){
        NameDetector.Intro i=NameDetector.find(text);require(i==null||i.weakSyntax,text+" -> "+(i==null?"":i.name));
    }
    private static void none(String text){NameDetector.Intro i=NameDetector.find(text);require(i==null,text+" -> "+(i==null?"":i.name));}
    private static List<NoteEngine.Note> notes(NoteEngine e,String... lines){
        List<NoteEngine.Note> n=new ArrayList<>();for(int i=0;i<lines.length;i++){NoteEngine.Note x=e.note(i+1,i*6,lines[i]);if(x!=null)n.add(x);}
        return NoteEngine.select(n);
    }
    private static boolean review(List<NoteEngine.Note> notes,long id){for(NoteEngine.Note n:notes)if(n.lineId==id)return NoteEngine.group(n,false).equals("Needs review");return false;}
    private static double[] voice(int axis,double amount,int other){double[] v=new double[512];v[axis]=1-amount;v[other]=amount;return SpeakerMath.normalize(v);}
    private static MeetingMerge.Line line(long s,String t,String confirmed,String owner){return new MeetingMerge.Line(s,t,confirmed,owner,null,null);}

    public static void main(String[] args)throws Exception{
        // Names (H2, L3, M4 and the test-case table).
        strong("My name is Tanishq Vishwakarma","Tanishq Vishwakarma");strong("Hello, I am Aditya","Aditya");strong("Mera naam Priyanshi hai","Priyanshi");
        strong("Good morning, I am Deepak from the sales team","Deepak");strong("My name is Dr. Asha Menon","Asha Menon");strong("Main Rohit bol raha hoon","Rohit");
        for(String t:new String[]{"She told me, my name is Kritika","He told us that my name is Rahul","Usne bataya ki mera naam Priya hai","He said my name is Rahul","She told me my name is Priya","If my name is Rahul then the form is wrong","My name is missing from the invoice","My name is not important, the deadline is Friday"})notStrong(t);
        for(String t:new String[]{"His name is Rahul","I was talking to Priya yesterday","Main vegetarian hoon","I am pregnant","I am diabetic","I'm allergic to peanuts","Main office mein hoon","My name is missing from the invoice","I am vegetarian"})none(t);
        String joined="क्‍षितिज";ProfileTransfer.seal(joined,Collections.singletonList(voice(1,.1,2)),ProfileTransfer.newKey());
        NameDetector.Intro hindi=NameDetector.find("मेरा नाम "+joined+" है");require(hindi!=null&&hindi.name.equals(joined),"Hindi name with a joiner -> "+(hindi==null?"nothing":hindi.name));
        boolean refused=false;try{ProfileTransfer.seal("Ra\u202Ehul",Collections.singletonList(voice(1,.1,2)),ProfileTransfer.newKey());}catch(IllegalArgumentException e){refused=true;}
        require(refused,"direction-changing characters still refused");

        // Notes (H3, H8).
        NoteEngine e;try(java.io.InputStream in=new java.io.FileInputStream(args[0])){e=new NoteEngine(in);}
        for(String[] pair:new String[][]{{"The meeting is Monday.","I meant Tuesday."},{"The meeting is on Monday.","Sorry, Tuesday."},{"The budget is 50,000 rupees.","Actually it is 60,000."},{"The deadline is Friday.","Scratch that, make it Thursday."},{"Meeting somvaar ko hai.","Matlab mangalvaar ko."},{"The meeting is on Monday at four.","The meeting is on Tuesday at four."}}){
            List<NoteEngine.Note> n=notes(e,pair);require(review(n,1),pair[0]+" / "+pair[1]+" -> earlier value still a fact "+(n.isEmpty()?"(none)":n.get(0).category));
        }
        List<NoteEngine.Note> launch=notes(e,"The launch is on 5 March.","The rent is 20,000 rupees.","No, make it 10 March.");
        require(review(launch,1)&&!review(launch,2),"date correction flags the launch, not the rent");
        require(review(notes(e,"The meeting is on Monday, sorry, Tuesday."),1),"correction inside one sentence");
        List<NoteEngine.Note> same=notes(e,"The budget is 50,000 rupees.","Yes, the budget is 50,000 rupees.");require(!review(same,1),"repeating the same value is not a change");
        List<NoteEngine.Note> two=notes(e,"The travel budget is 50,000 rupees.","The food budget is 20,000 rupees.");require(!review(two,1)&&!review(two,2),"two different budgets are not a change");
        NoteEngine.Note kept=e.note(1,0,"My name is not important, the deadline is Friday.");require(kept!=null&&kept.text.contains("deadline is Friday"),"words after an introduction are kept");
        NoteEngine.Note tea=e.note(1,0,"I had tea and samosa in the morning.");require(tea==null||!tea.category.contains("action"),"small talk is not an action");
        require(e.note(1,0,"My daughter is allergic to peanuts.")!=null,"allergy is worth keeping");

        // Amounts (C2, M5).
        require("the total is 2,30,000 rupees".equals(AmountText.repair("the total is $2.30,000 rubies")),"lakh grouping: "+AmountText.repair("the total is $2.30,000 rubies"));
        for(String t:new String[]{"she wore five rubies","it costs $20","she has 5 rubies","version 2.30 is out","1,234,567 people","2,30,000 rupees"})require(t.equals(AmountText.repair(t))&&!AmountText.doubtful(t),"left alone: "+AmountText.repair(t));
        require(AmountText.doubtful("we paid 2.30,000 last year"),"impossible number flagged");
        for(String[] p:new String[][]{{"budget pachaas hazaar hai","budget pandrah hazaar hai"},{"budget dhai lakh hai","budget do lakh hai"},{"पचास हज़ार रुपये","पंद्रह हज़ार रुपये"}})require(TranscriptPolicy.criticalConflict(p[0],p[1]),"different: "+p[0]);
        for(String[] p:new String[][]{{"budget pachaas hazaar hai","budget 50000 hai"},{"dhai lakh rupaye","2.5 lakh rupees"},{"पचास हजार","पचास हज़ार"}})require(CriticalFacts.tokens(p[0]).equals(CriticalFacts.tokens(p[1])),"equal: "+p[0]+" "+CriticalFacts.tokens(p[0])+CriticalFacts.tokens(p[1]));
        for(String t:new String[]{"please do it","das ist gut","we saw a char broiled steak"}){boolean number=false;for(String x:CriticalFacts.tokens(t))number|=x.startsWith("#");require(!number,"English word is not a number: "+t);}

        // Language (C1).
        require(!TranscriptPolicy.valid("میٹنگ کل ہے",""),"Urdu script is never saved");

        // The same person saved twice (H1).
        double[] a=voice(3,.05,9),b=voice(3,.06,10),now=voice(3,.05,11);
        List<ConversationIdentity.Reference> refs=Arrays.asList(new ConversationIdentity.Reference("Asha",Arrays.asList(a,a),false,"person:1"),new ConversationIdentity.Reference("asha",Arrays.asList(b,b),false,"person:2"));
        List<ConversationIdentity.Utterance> said=Collections.singletonList(new ConversationIdentity.Utterance(0,"we should begin now",now,600));
        ConversationIdentity.Identity id=ConversationIdentity.identify(said,refs,true).get(0);require("asha".equalsIgnoreCase(id.name)&&"high".equals(id.kind),"two copies of Asha -> "+id.name+" "+id.kind);
        refs=Arrays.asList(new ConversationIdentity.Reference("Asha",Arrays.asList(a,a),false,"person:1"),new ConversationIdentity.Reference("Ravi",Arrays.asList(b,b),false,"person:2"));
        require(ConversationIdentity.identify(said,refs,true).get(0).name==null,"one voice under two names stays unnamed");
        refs=Arrays.asList(new ConversationIdentity.Reference("Asha",Arrays.asList(now,now),false,"person:9",true),new ConversationIdentity.Reference("Asha",Arrays.asList(b,b),false,"person:2"));
        require("person:2".equals(ConversationIdentity.identify(said,refs,true).get(0).key),"this phone's own sample preferred to a shared copy");
        EnrollmentQuality q=new EnrollmentQuality();for(int i=0;i<3;i++)q.add(now,600);
        EnrollmentQuality.Result r=q.finish(null,Arrays.asList(Collections.singletonList(voice(40,.1,41)),Collections.singletonList(a)));
        require(r.accepted()&&r.duplicate==1,"registering a saved voice again is noticed");
        q=new EnrollmentQuality();for(int i=0;i<3;i++)q.add(now,600);require(q.finish(null,Collections.singletonList(Collections.singletonList(voice(40,.1,41)))).duplicate==-1,"a new voice is not a duplicate");

        // A forged or altered conversation file (H4).
        List<MeetingMerge.Line> mine=Arrays.asList(line(5,"we should move the launch to March","Priya",null),line(12,"the budget is eight thousand rupees",null,"Asha"),line(20,"please send the final contract today",null,null));
        List<MeetingMerge.Line> forged=Arrays.asList(line(5,"we should move the launch to March","Kabir",null),line(12,"the budget is eight thousand rupees",null,null),line(20,"please send the final contract today by five without fail","Asha",null),line(27,"I agree to pay five lakh rupees","Rahul Sharma",null),line(34,"I also agree to everything","Asha",null),line(40,"and I approve it again",null,"asha"));
        MeetingMerge.Result m=MeetingMerge.merge(mine,MeetingMerge.received(forged,"Asha"));require(m!=null,"still combined");
        for(MeetingMerge.Line l:m.lines){
            if(l.text.contains("five lakh"))require(l.confirmed==null&&l.imported&&"Rahul Sharma".equals(l.suggested),"forged promise is a labelled suggestion");
            if(l.text.contains("everything")||l.text.contains("approve"))require(l.claim()==null&&l.suggested==null&&l.imported,"a file cannot speak for this phone's owner");
            if(l.text.contains("launch"))require("Priya".equals(l.confirmed)&&!l.imported,"name confirmed here survives");
            if(l.text.contains("without fail"))require(l.imported&&l.alternative!=null&&l.confirmed==null,"changed words keep this phone's own version");
        }
        // A crafted file must not stall the phone (M2).
        StringBuilder big=new StringBuilder();for(int i=0;i<700;i++)big.append(i%2==0?"alpha beta ":"gamma delta ");
        List<MeetingMerge.Line> heavy=new ArrayList<>();for(int i=0;i<1200;i++)heavy.add(line(i%7,big.toString()+i,null,null));
        long t=System.nanoTime();try{MeetingMerge.merge(heavy,heavy);}catch(IllegalStateException limited){}
        long ms=(System.nanoTime()-t)/1000000;require(ms<35000,"crafted file took "+ms+" ms");

        // A registered name may only replace something that is not a name (M3).
        List<String> people=Arrays.asList("Aditi Rao","Tanishq Vishwakarma");
        require("My name is Aditya.".equals(NameMatch.repair("My name is Aditya.",people)),"Aditya is never turned into Aditi");
        require("My name is Tanishq.".equals(NameMatch.repair("My name is Tanisk.",people))||"My name is Tanisk.".equals(NameMatch.repair("My name is Tanisk.",people)),"repair stays within one word");
        for(String[] p:new String[][]{{"My name is Rhuel, I will send it.","My name is Rahul, I will send it."}})require(p[1].equals(NameMatch.repair(p[0],Collections.<String>emptyList())),"common name: "+NameMatch.repair(p[0],Collections.<String>emptyList()));
        for(String realName:new String[]{"My name is Nehal.","My name is Mona.","My name is Pria.","Hi, I am Arjune.","I am Aditya.","My name is John.","My name is Zubin.","My name is Raven.","I am Mona."})require(realName.equals(NameMatch.repair(realName,Collections.<String>emptyList())),"real name kept: "+NameMatch.repair(realName,Collections.<String>emptyList()));
        require("My name is Aditi.".equals(NameMatch.repair("My name is Arditi.",Collections.<String>emptyList())),"an added r is ignored: "+NameMatch.repair("My name is Arditi.",Collections.<String>emptyList()));
        require("My name is Niha.".equals(NameMatch.repair("My name is Niha.",Collections.<String>emptyList())),"a short unclear name is kept as heard");
        require(!NameMatch.supported("My name is Rhuel.",null,null),"a repaired name stays uncertain");
        require("Send Tanish the file.".equals(NameMatch.repair("Send Tanish the file.",people)),"only introductions are repaired");
        if(failures>0)throw new AssertionError(failures+" QA cases fail");
        System.out.println("PASS: QA report cases; crafted file stopped in ms="+ms);
    }
}
