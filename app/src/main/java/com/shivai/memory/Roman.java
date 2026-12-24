package com.shivai.memory;

import java.util.*;

/** Writes Hindi words in Roman letters the way people type Hinglish:
 * "मेरा नाम तनिष्क है" becomes "mera naam tanishq hai". Offline, rule based,
 * with a list of common words spelled the usual way. English words and numbers
 * pass through unchanged. Used only for display and sharing; the stored
 * transcript keeps its original script, so notes and search are not affected. */
final class Roman {
    private Roman(){}
    private static final Map<String,String> COMMON=new HashMap<>();
    private static void common(String... pairs){for(int i=0;i<pairs.length;i+=2)COMMON.put(pairs[i],pairs[i+1]);}
    static {
        common("है","hai","हैं","hain","हूँ","hoon","हूं","hoon","हो","ho","था","tha","थी","thi","थे","the",
            "मैं","main","में","mein","मैंने","maine","मुझे","mujhe","मेरा","mera","मेरी","meri","मेरे","mere",
            "हम","hum","हमें","humein","हमारा","hamara","हमारी","hamari","हमारे","hamare","तुम","tum","आप","aap","आपका","aapka","आपकी","aapki","आपके","aapke",
            "यह","yeh","ये","ye","वह","woh","वो","wo","यहाँ","yahan","यहां","yahan","वहाँ","wahan","वहां","wahan",
            "क्या","kya","क्यों","kyun","कैसे","kaise","कहाँ","kahan","कहां","kahan","कब","kab","कौन","kaun","कितना","kitna","कितने","kitne",
            "और","aur","या","ya","के","ke","की","ki","का","ka","को","ko","से","se","पर","par","तो","to","भी","bhi","ही","hi","न","na","ना","na","नहीं","nahi","नही","nahi",
            "कि","ki","लिए","liye","साथ","saath","बाद","baad","पहले","pehle","लेकिन","lekin","क्योंकि","kyunki","अगर","agar","जब","jab","तब","tab","अब","ab","अभी","abhi",
            "बहुत","bahut","कुछ","kuch","सब","sab","सभी","sabhi","एक","ek","दो","do","तीन","teen","चार","chaar","पांच","paanch","पाँच","paanch",
            "आज","aaj","कल","kal","परसों","parson","सुबह","subah","शाम","shaam","रात","raat","दिन","din","समय","samay","टाइम","time",
            "अच्छा","achha","अच्छी","achhi","अच्छे","achhe","ठीक","theek","हाँ","haan","हां","haan","जी","ji","बात","baat","बातें","baatein",
            "करना","karna","करते","karte","करता","karta","करती","karti","करें","karein","करो","karo","किया","kiya","की","ki","कर","kar","करके","karke",
            "रहा","raha","रही","rahi","रहे","rahe","गया","gaya","गई","gayi","गए","gaye","दिया","diya","लिया","liya","चाहिए","chahiye",
            "चाहता","chahta","चाहती","chahti","चाहते","chahte","सकता","sakta","सकती","sakti","सकते","sakte","होता","hota","होती","hoti","होते","hote","होगा","hoga","होगी","hogi",
            "बारे","baare","ज़्यादा","zyada","ज्यादा","zyada","सिर्फ","sirf","सिर्फ़","sirf","भाई","bhai","यार","yaar","सर","sir","जैसे","jaise","ऐसे","aise","वैसे","waise",
            "लोग","log","लोगों","logon","काम","kaam","पैसे","paise","पैसा","paisa","घर","ghar","नाम","naam","चल","chal","चलो","chalo","देखो","dekho","सुनो","suno","बोलो","bolo",
            "हिस्सा","hissa","ज़िंदगी","zindagi","जिंदगी","zindagi","लेकर","lekar","किसी","kisi","कोई","koi","फॉर्म","form","डेली","daily","लाइफ","life");
    }
    private static String consonant(char c){
        switch(c){
            case 'क':return "k";case 'ख':return "kh";case 'ग':return "g";case 'घ':return "gh";case 'ङ':return "n";
            case 'च':return "ch";case 'छ':return "chh";case 'ज':return "j";case 'झ':return "jh";case 'ञ':return "n";
            case 'ट':return "t";case 'ठ':return "th";case 'ड':return "d";case 'ढ':return "dh";case 'ण':return "n";
            case 'त':return "t";case 'थ':return "th";case 'द':return "d";case 'ध':return "dh";case 'न':return "n";
            case 'प':return "p";case 'फ':return "ph";case 'ब':return "b";case 'भ':return "bh";case 'म':return "m";
            case 'य':return "y";case 'र':return "r";case 'ल':return "l";case 'व':return "v";
            case 'श':return "sh";case 'ष':return "sh";case 'स':return "s";case 'ह':return "h";
            case '\u0958':return "q";case '\u0959':return "kh";case '\u095A':return "g";case '\u095B':return "z";case '\u095C':return "d";case '\u095D':return "dh";case '\u095E':return "f";case '\u095F':return "y";
            default:return null;
        }
    }
    private static String nukta(String base){
        switch(base){case "k":return "q";case "j":return "z";case "ph":return "f";case "g":return "g";case "kh":return "kh";default:return base;}
    }
    private static String vowel(char c){
        switch(c){
            case 'अ':return "a";case 'आ':return "aa";case 'इ':return "i";case 'ई':return "ee";case 'उ':return "u";case 'ऊ':return "oo";
            case 'ए':return "e";case 'ऐ':return "ai";case 'ओ':return "o";case 'औ':return "au";case 'ऋ':return "ri";case 'ऑ':return "o";case 'ऍ':return "e";
            default:return null;
        }
    }
    private static String matra(char c){
        switch(c){
            case 'ा':return "aa";case 'ि':return "i";case 'ी':return "ee";case 'ु':return "u";case 'ू':return "oo";case 'े':return "e";
            case 'ै':return "ai";case 'ो':return "o";case 'ौ':return "au";case 'ृ':return "ri";case 'ॉ':return "o";case 'ॅ':return "e";
            default:return null;
        }
    }
    private static boolean devanagari(char c){return c>='\u0900'&&c<='\u097F';}
    static boolean hasDevanagari(String s){if(s==null)return false;for(int i=0;i<s.length();i++)if(devanagari(s.charAt(i)))return true;return false;}

    /** One syllable: its consonants (two or more make a cluster) and its vowel.
     * vowel null means the inherent a; "" means none (virama). */
    private static final class Unit {final List<String> cons=new ArrayList<>();String vowel;boolean nasal,deleted,own,open;}

    static String word(String w){
        String known=COMMON.get(w);if(known!=null)return known;
        List<Unit> units=new ArrayList<>();Unit u=null;
        for(int i=0;i<w.length();i++){
            char c=w.charAt(i);String cons=consonant(c),m;
            if(cons!=null){
                if(u!=null&&u.open){u.cons.add(cons);u.open=false;}   // after a virama: a cluster
                else{u=new Unit();u.cons.add(cons);units.add(u);}
            }else if(c=='\u093C'&&u!=null&&!u.cons.isEmpty()){int k=u.cons.size()-1;u.cons.set(k,nukta(u.cons.get(k)));}
            else if(c=='\u094D'&&u!=null){u.open=true;}
            else if((m=matra(c))!=null&&u!=null){u.vowel=m;}
            else if((m=vowel(c))!=null){u=new Unit();u.vowel=m;u.own=true;units.add(u);}
            else if((c=='\u0902'||c=='\u0901')&&u!=null){u.nasal=true;}
            else if(c=='\u0903'&&u!=null){u.vowel=(u.vowel==null?"a":u.vowel)+"h";}
        }
        for(Unit x:units)if(x.open){x.vowel="";x.open=false;}
        int n=units.size();
        // Schwa deletion, right to left. The last inherent a goes ("naam"), except
        // after clusters ending in r, y or v ("mitra"). Inside a word it goes between
        // two sounded syllables ("karte"), unless that would pile up three consonants
        // ("vishwakarma").
        for(int i=n-1;i>=0;i--){
            Unit x=units.get(i);if(x.vowel!=null||x.own||x.nasal||n==1)continue;
            boolean cluster=x.cons.size()>1;
            if(i==n-1){String end=x.cons.get(x.cons.size()-1);x.deleted=!(cluster&&(end.equals("r")||end.equals("y")||end.equals("v")));continue;}
            if(i==0||cluster)continue;
            Unit prev=units.get(i-1),next=units.get(i+1);
            boolean prevSounded=!prev.deleted&&!"".equals(prev.vowel);
            boolean nextSounded=!next.own&&!next.deleted&&!"".equals(next.vowel);
            if(prevSounded&&nextSounded&&prev.cons.size()<=1&&next.cons.size()<=1)x.deleted=true;
        }
        StringBuilder out=new StringBuilder();
        for(int i=0;i<n;i++){
            Unit x=units.get(i);boolean last=i==n-1;
            for(int k=0;k<x.cons.size();k++){String c=x.cons.get(k);out.append(k>0&&c.equals("v")?"w":c);}
            String v=x.vowel==null?(x.deleted?"":"a"):x.vowel;
            // Everyday spelling: ee is written i (hamari), a final aa as a (mera).
            if("ee".equals(v))v="i";
            else if(last&&"aa".equals(v)&&!x.nasal&&n>1)v="a";
            if(x.nasal){
                if(last&&"e".equals(v))v="ein";
                else if(last&&"ai".equals(v))v="ain";
                else{Unit next=last?null:units.get(i+1);String nc=next==null||next.cons.isEmpty()?"":next.cons.get(0);
                    v=v+(nc.startsWith("p")||nc.startsWith("b")||nc.startsWith("m")?"m":"n");}
            }
            out.append(v);
        }
        return out.toString();
    }
    /** Converts every Hindi-script word in the text; the rest stays as it is. */
    static String hinglish(String text){
        if(!hasDevanagari(text))return text;
        StringBuilder out=new StringBuilder(text.length()+16);int i=0,n=text.length();
        while(i<n){
            char c=text.charAt(i);
            if(devanagari(c)&&c!='।'&&c!='॥'){
                int j=i;while(j<n&&devanagari(text.charAt(j))&&text.charAt(j)!='।'&&text.charAt(j)!='॥')j++;
                String w=text.substring(i,j);
                String r=word(w);
                if(!r.isEmpty()&&(out.length()==0||sentenceStart(out)))r=Character.toUpperCase(r.charAt(0))+r.substring(1);
                out.append(r);i=j;
            }else if(c=='।'||c=='॥'){out.append('.');i++;}
            else{out.append(c);i++;}
        }
        return out.toString();
    }
    private static boolean sentenceStart(StringBuilder b){
        for(int k=b.length()-1;k>=0;k--){char c=b.charAt(k);if(c==' ')continue;return c=='.'||c=='?'||c=='!';}
        return true;
    }
}
