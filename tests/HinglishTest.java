package com.shivai.memory;

import java.util.*;

/** Hindi, English and mixed speech: combining recognisers, cutting passages, names and notes. */
public final class HinglishTest {
    private static int failures;
    private static void require(boolean ok,String why){if(!ok){failures++;System.out.println("  FAIL "+why);}}
    private static void same(String got,String want){require(want.equals(got),"got: "+got+" | want: "+want);}
    private static byte[] tone(double seconds,int amplitude){
        int n=(int)(seconds*16000);byte[] b=new byte[2*n];Random r=new Random(5);
        for(int i=0;i<n;i++){int v=(int)(amplitude*Math.sin(i*.12))+r.nextInt(21)-10;b[2*i]=(byte)v;b[2*i+1]=(byte)(v>>8);}
        return b;
    }
    private static byte[] join(byte[]... parts){int n=0;for(byte[] p:parts)n+=p.length;byte[] out=new byte[n];n=0;for(byte[] p:parts){System.arraycopy(p,0,out,n,p.length);n+=p.length;}return out;}
    /** @return start of every passage in seconds */
    private static List<Double> cuts(byte[] audio,int block){
        PauseCutter c=new PauseCutter();List<Double> out=new ArrayList<>();long begin=0;
        for(int at=0;at<audio.length;at+=block){
            byte[] b=Arrays.copyOfRange(audio,at,Math.min(audio.length,at+block));int cut=c.add(b,b.length);
            if(cut>=0){require(begin+cut<=at+b.length,"cut lies inside heard audio");c.cut(cut);begin+=cut;out.add(begin/32000.0);}
        }
        return out;
    }
    public static void main(String[] args)throws Exception{
        // The same word in two scripts.
        for(String[] p:new String[][]{{"मीटिंग","meeting"},{"ऑफिस","office"},{"नहीं","nahi"},{"क्या","kya"},{"हूँ","hoon"},{"प्रोजेक्ट","project"},{"कंप्यूटर","computer"},{"बजट","budget"},{"हज़ार","hazaar"},{"टाइम","time"}})require(SoundKey.close(p[0],p[1]),p[0]+" = "+p[1]);
        for(String[] p:new String[][]{{"monday","sunday"},{"पचास","पंद्रह"},{"है","हो"},{"fifteen","fifty"},{"tuesday","thursday"},{"आज","कल"}})require(!SoundKey.close(p[0],p[1]),p[0]+" is not "+p[1]);
        // English words get English spelling; Hindi words come from the Hindi model.
        same(MixedText.combine("panel draw किये हुए structures को दिखाता है","पैनल ड्रॉ किए हुए स्ट्रक्चर्स को दिखाता है"),"panel draw किए हुए structures को दिखाता है");
        same(MixedText.combine("आप क्या फिर से वो topic दोहरा सकते हैं","आप क्या फिर से वो टॉपिक दोहरा सकते हैं"),"आप क्या फिर से वो topic दोहरा सकते हैं");
        same(MixedText.combine("पूरी पहनिए मुझे अच्छी हँसी","पूरी फमिली है मेरी अच्छी हासी"),"पूरी फमिली है मेरी अच्छी हँसी");
        same(MixedText.combine("मैं इignore कर दूँगी","मैं इग्नोर कर दूंगी"),"मैं इग्नोर कर दूँगी");
        same(MixedText.combine("","कल मिलते हैं"),"कल मिलते हैं");same(MixedText.combine("ठीक है",""),"ठीक है");
        same(MixedText.combine("thank you very much",""),"");same(MixedText.combine("xp xp xp xp xp","सब ठीक है"),"सब ठीक है");same(MixedText.combine(null,null),"");
        // Which sentences go to the English model.
        MixedText.Language l=new MixedText.Language();
        require(l.english("we should send the report today","वी शुड सेंड",0)&&l.english("the budget is approved","द बजट",1),"clear English");
        require(l.english("और for me ऐसे अगर फिल्मी मैं family members","एंड फॉर मी",2),"unclear sentence inside an English talk");
        require(!l.english("मुझे report चाहिए","मुझे रिपोर्ट चाहिए",9),"a gap forgets the language");
        l=new MixedText.Language();require(!l.english("मेरी family में बहुत लोग हैं","मेरी फैमिली में बहुत लोग हैं",0)&&!l.english("meeting कल है","मीटिंग कल है",1),"Hinglish is not English");
        require(!new MixedText.Language().english("thank you very much","",0),"a cough is not English");
        l=new MixedText.Language();for(int i=0;i<4;i++)l.english("she looks at the flowers and she says","",i);
        require(l.english("गुड बाय माय लॉफ","गुड बाय माय लव",4),"short remark inside English talk");
        float[] quiet=new float[16000],voice=new float[16000];for(int i=0;i<16000;i++){quiet[i]=(float)(.0013*Math.sin(i*.3));voice[i]=i>4000&&i<9000?(float)(.05*Math.sin(i*.12)):0;}
        require(!MixedText.hasSpeech(quiet,0,16000)&&MixedText.hasSpeech(voice,0,16000),"silence is skipped, speech is kept");
        float[] far=new float[16000],hum=new float[16000];Random noise=new Random(3);
        for(int i=0;i<16000;i++){far[i]=(float)((i>4000&&i<9000?.004*Math.sin(i*.12):0)+.0002*noise.nextGaussian());hum[i]=(float)(.01*Math.sin(i*.05)+.002*noise.nextGaussian());}
        require(MixedText.hasSpeech(far,0,16000),"speech at -50 dBFS is kept");require(!MixedText.hasSpeech(hum,0,16000),"a steady fan or hum is not speech");
        // Readings that disagree about facts are kept for review; script and spelling are not disagreements.
        require(MixedText.factsDiffer("budget पचास हज़ार है","budget पंद्रह हज़ार है"),"different amounts");require(MixedText.factsDiffer("deadline बढ़ाना है","deadline नहीं बढ़ाना है"),"missing नहीं");
        require(!MixedText.factsDiffer("meeting मंडे को है","meeting monday को है")&&!MixedText.factsDiffer("budget 50000 है","budget पचास हज़ार है"),"same facts, other spelling");
        // Cutting.
        byte[] speech=tone(4,6000),pause=tone(.7,0),shortPause=tone(.15,0);
        List<Double> c=cuts(join(speech,pause,speech,pause,speech),3200);
        require(c.size()>=2&&Math.abs(c.get(0)-4.2)<.15&&Math.abs(c.get(1)-8.9)<.2,"cut inside each pause "+c);
        require(cuts(join(tone(1,6000),pause,tone(1.5,6000)),3200).isEmpty(),"short remarks stay together");
        c=cuts(join(tone(13,6000),shortPause,tone(10,6000)),3200);require(!c.isEmpty()&&Math.abs(c.get(0)-13.07)<.2,"nobody pauses: quietest moment "+c);
        c=cuts(tone(60,6000),1700);require(c.size()>=4,"never longer than 15 seconds "+c.size());double last=0;for(double x:c){require(x-last<=15.1,"passage length "+(x-last));last=x;}
        // Names said in mixed speech.
        for(String[] p:new String[][]{{"मेरा नाम rahul है","Rahul"},{"जी मेरा नाम प्रियांशी शर्मा है और मैं इंदौर से हूँ","प्रियांशी शर्मा"},{"मैं रोहित बोल रहा हूँ","रोहित"},{"my name is दीपक","दीपक"}}){NameDetector.Intro i=NameDetector.find(p[0]);require(i!=null&&p[1].equals(i.name)&&!i.weakSyntax,p[0]);}
        for(String t:new String[]{"मैं बहुत busy हूँ","मैं manager हूँ","उसका नाम राहुल है","मेरा नाम list में नहीं है","मैं office में हूँ"})require(NameDetector.find(t)==null,"no name in: "+t);
        require(NameMatch.supported("मेरा नाम राहुल है",null,null)&&!NameMatch.supported("मेरा नाम बकलोत है",null,null),"unknown words stay uncertain");
        // Notes from mixed speech.
        NoteEngine e;try(java.io.InputStream in=new java.io.FileInputStream(args[0])){e=new NoteEngine(in);}
        String[][] wanted={{"मुझे कल तक report भेज देना","Action items"},{"client को invoice friday तक भेजना है","Action items"},{"ek kaam karo quotation bhej do","Action items"},{"तुम design finalize कर देना","Action items"},{"हमने decide किया कि launch मार्च में करेंगे","Decisions"},{"venue final हो गया है","Decisions"},{"budget पचास हज़ार रुपये है","Key facts"},{"payment अभी तक नहीं आया","Key facts"},{"doctor का appointment शनिवार को ग्यारह बजे है","Key facts"},{"क्या हम deadline बढ़ा सकते हैं","Needs review"},{"delivery कब होगी","Needs review"},{"deadline मत बढ़ाना","Needs review"}};
        for(String[] w:wanted){NoteEngine.Note n=e.note(1,0,w[0]);require(n!=null&&NoteEngine.group(n,false).equals(w[1]),w[0]+" -> "+(n==null?"nothing":n.category));}
        for(String t:new String[]{"It takes heat to bring out the odor.","The stale smell of old beer lingers.","Tacos al Pastor are my favorite.","Not like hers.","Time tricks me, expending days, months, or maybe years.","Got to the house, it all looks the same.","ठंड में रवि टोपी पहनकर विद्यालय जाता है","अक्षय की खीर गर्म हो गई","मुझे चाय पसंद है","हाँ ठीक है","अरे यार बहुत गर्मी है आज","मैंने movie देखी बहुत अच्छी थी","अच्छा अच्छा"})require(e.note(1,0,t)==null,"small talk: "+t);
        for(String[] p:new String[][]{{"meeting monday को है","sorry tuesday को है"},{"budget पचास हज़ार है","नहीं साठ हज़ार है"},{"meeting मंडे को है","नहीं ट्यूसडे को"}}){
            List<NoteEngine.Note> n=NoteEngine.select(new ArrayList<>(Arrays.asList(e.note(1,0,p[0]),e.note(2,6,p[1]))));require(n.size()==2&&NoteEngine.group(n.get(0),false).equals("Needs review"),"corrected: "+p[0]);}
        // One spelling for English words; Hindi words untouched.
        for(String[] p:new String[][]{{"vender ने invoice भेजा","vendor ने invoice भेजा"},{"वेंडर से बात करो","vendor से बात करो"},{"डिजाइन final हो गया","design final हो गया"},{"इन वॉयस भेज दो","invoice भेज दो"},{"मीटिंग मंडे को है","meeting monday को है"},{"हमारी कंपनी का बजट","हमारी company का budget"}})same(EnglishWords.normalise(p[0]),p[1]);
        for(String t:new String[]{"कल मिलते हैं","बस हो गया","पास में है","सामान मंडी से आया","मैं सोमवार को आऊँगा","विकास का काम","सर दर्द हो रहा है","मेल मिलाप"})same(EnglishWords.normalise(t),t);
        require(EnglishWords.soundIndex("डिजाइन वेंडर").contains(" design ")&&EnglishWords.soundIndex("vendor").contains(" vendor "),"search tokens match across scripts");
        if(failures>0)throw new AssertionError(failures+" Hinglish cases fail");
        System.out.println("PASS: Hindi, English and mixed speech");
    }
}
