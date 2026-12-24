package com.shivai.memory;

/** Hinglish in Roman letters, the way people type it. */
public final class RomanTest {
    private static int failures;
    private static void same(String hindi,String want){String got=Roman.hinglish(hindi);if(!want.equals(got)){failures++;System.out.println("  FAIL "+hindi+" -> "+got+" | want: "+want);}}
    public static void main(String[] a){
        same("मेरा नाम तनिष्क विश्वकर्मा है","Mera naam tanishk vishwakarma hai");
        same("आज मैं technology और artificial intelligence के बारे में बात करना चाहता हूँ","Aaj main technology aur artificial intelligence ke baare mein baat karna chahta hoon");
        same("आज के time में technology हमारी daily life का एक important part बन चुकी है","Aaj ke time mein technology hamari daily life ka ek important part ban chuki hai");
        same("सुबह alarm बजने से लेकर रात को सोने तक हम किसी न किसी form में technology का use करते हैं","Subah alarm bajne se lekar raat ko sone tak hum kisi na kisi form mein technology ka use karte hain");
        same("कल vendor को payment भेज देना","Kal vendor ko payment bhej dena");
        same("समझना","Samajhna");same("दोस्त","Dost");same("मित्र","Mitra");same("ज़रूरी","Zaroori");
        same("स्वागत","Swaagat");same("हिंदी","Hindi");same("संबंध","Sambandh");same("लड़का","Ladka");same("फ़ोन","Fon");
        same("पांच बजे है।","Paanch baje hai.");
        // English words written in Hindi script are turned back into English first.
        String meeting=Roman.hinglish(EnglishWords.normalise("मीटिंग पांच बजे है"));
        if(!meeting.toLowerCase().startsWith("meeting")){failures++;System.out.println("  FAIL loanword -> "+meeting);}
        same("plain English stays","plain English stays");
        System.out.println(failures==0?"RomanTest passed":"RomanTest: "+failures+" failure(s)");if(failures>0)System.exit(1);
    }
}
