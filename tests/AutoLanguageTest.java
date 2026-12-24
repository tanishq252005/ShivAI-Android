package com.shivai.memory;

/** Automatic language: English conversations, plain Hindi passages, mixed speech. */
public final class AutoLanguageTest {
    private static int failures;
    private static void require(boolean ok,String why){if(!ok){failures++;System.out.println("  FAIL "+why);}}
    public static void main(String[] args){
        // An English conversation: after three clear English passages a short or
        // unclear one is still English, until someone clearly speaks Hindi.
        MixedText.Language l=new MixedText.Language();int p=0;
        for(String s:new String[]{"we should finish the quarterly report today","please send the budget to the vendor","the meeting will start at five"})
            require(l.english(s,"",p++),"English passage: "+s);
        require(l.englishConversation(),"learnt an English conversation");
        require(l.english("okay sir thoda","",p++),"unclear remark in an English conversation stays English");
        require(!l.english("मैं कल ऑफिस नहीं आऊंगा भाई","मैं कल ऑफिस नहीं आऊंगा",p++),"clear Hindi breaks the English conversation");
        require(!l.englishConversation(),"no longer an English conversation");
        // A Hinglish conversation never becomes English.
        MixedText.Language h=new MixedText.Language();p=0;
        for(int i=0;i<4;i++)h.english("कल vendor को payment भेज देना","कल वेंडर को पेमेंट भेज देना",p++);
        require(!h.englishConversation(),"Hinglish is not an English conversation");
        require(!h.english("कल vendor को payment भेज देना","कल वेंडर को पेमेंट भेज देना",p++),"Hinglish passage is not English");
        // Plain Hindi goes to the Hindi model alone; any English word keeps the combination.
        require(MixedText.pureHindi("मैं कल बाजार जाऊंगा","मैं कल बाज़ार जाऊँगा"),"plain Hindi");
        require(!MixedText.pureHindi("कल vendor को भेज दो","कल वेंडर को भेज दो"),"Hinglish is not plain Hindi");
        require(!MixedText.pureHindi("हाँ","हाँ"),"too short to decide");
        require(!MixedText.pureHindi("मैं कल बाजार जाऊंगा",""),"no Hindi model output");
        System.out.println(failures==0?"AutoLanguageTest passed":"AutoLanguageTest: "+failures+" failure(s)");
        if(failures>0)System.exit(1);
    }
}
