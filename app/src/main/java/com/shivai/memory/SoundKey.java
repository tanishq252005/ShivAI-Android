package com.shivai.memory;

import java.util.*;
import java.util.regex.Pattern;

/** A rough Roman spelling of how a word sounds, the same for Hindi and Roman
 * script: मीटिंग and "meeting" match. Used to compare two recognisers and to
 * match names; it is never shown. */
final class SoundKey {
    private static final Map<Character,String> CONSONANT=new HashMap<>(),VOWEL=new HashMap<>();
    static{
        String c="कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह";String[] l="k kh g gh n ch chh j jh n t th d dh n t th d dh n p f b bh m y r l v sh sh s h".split(" ");
        for(int i=0;i<l.length;i++)CONSONANT.put(c.charAt(i),l[i]);
        String v="ािीुूृेैोौॉॅअआइईउऊऋएऐओऔऑऍ";String[] r="a i i u u ri e e o o o e a a i i u u ri e e o o o e".split(" ");
        for(int i=0;i<r.length;i++)VOWEL.put(v.charAt(i),r[i]);
    }
    /** Roman Hindi words whose final n is only a nasal sound. */
    private static final Set<String> NASAL=new HashSet<>(Arrays.asList("hain main mein hoon hun nahin kahan yahan wahan jahan haan maan unhen inhen hamen tumhen karen kahen karun jaun dono saalon logon baaton kyon chalen jaen".split(" ")));
    private static final String[][] RULES={{"aw(?![aeiou])","o"},{"n(?=[pb])","m"},{"dg","j"},{"tion","shan"},{"ph","f"},{"ck","k"},{"sch","sk"},{"c+h+c?h*","ch"},{"ce","se"},{"ci","si"},{"c(?!h)","k"},{"q","k"},{"x","ks"},{"w","v"},{"z","j"},{"ee|ea|ie|ey","i"},{"oo|ou","u"},{"ai|ay|ei","e"},{"au|aw","o"},{"y$","i"},{"e$",""},{"(.)\\1+","$1"},{"aa+","a"}};
    private static final Pattern[] FROM=new Pattern[RULES.length];
    static{for(int i=0;i<RULES.length;i++)FROM[i]=Pattern.compile(RULES[i][0]);}
    private static final Map<String,String> CACHE=Collections.synchronizedMap(new LinkedHashMap<String,String>(256,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,String> e){return size()>4000;}});

    static boolean hindi(String w){for(int i=0;i<w.length();i++)if(w.charAt(i)>='\u0900'&&w.charAt(i)<='\u097f')return true;return false;}
    /** Lower-case words without punctuation, joiners or nukta dots. */
    static List<String> words(String text){
        String t=java.text.Normalizer.normalize(text==null?"":text,java.text.Normalizer.Form.NFD).replaceAll("[\\u200c\\u200d\\u093c]","");
        t=java.text.Normalizer.normalize(t,java.text.Normalizer.Form.NFC).replaceAll("[\\u200c\\u200d\\u093c]","").toLowerCase(Locale.ROOT);
        List<String> out=new ArrayList<>();for(String w:t.split("[^\\p{L}\\p{M}\\p{Nd}_]+"))if(!w.isEmpty())out.add(w);return out;
    }
    private static String roman(String w){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<w.length();i++){
            char c=w.charAt(i);
            if(CONSONANT.containsKey(c)){
                out.append(CONSONANT.get(c));
                if(i+1<w.length()){char n=w.charAt(i+1);if(!(n>='\u093e'&&n<='\u094d'))out.append('a');}
            }else if(VOWEL.containsKey(c))out.append(VOWEL.get(c));
            else if((c=='\u0902'||c=='\u0901')&&i+1<w.length())out.append('n');
            else if(c<128)out.append(c);
        }
        return out.toString();
    }
    static String key(String word){
        String known=CACHE.get(word);if(known!=null)return known;
        String s=hindi(word)?roman(word):NASAL.contains(word)?word.substring(0,word.length()-1):word;
        for(int i=0;i<FROM.length;i++)s=FROM[i].matcher(s).replaceAll(RULES[i][1]);
        CACHE.put(word,s);return s;
    }
    static int distance(String a,String b){
        int[] d=new int[b.length()+1];for(int j=0;j<d.length;j++)d[j]=j;
        for(int i=1;i<=a.length();i++){int p=d[0];d[0]=i;for(int j=1;j<=b.length();j++){int old=d[j];d[j]=Math.min(Math.min(d[j]+1,d[j-1]+1),p+(a.charAt(i-1)==b.charAt(j-1)?0:1));p=old;}}
        return d[b.length()];
    }
    /** The same word, allowing for script and spelling. */
    static boolean close(String x,String y){
        if(x.equals(y))return true;
        // "fifteen" sounds nearly like "fifty", but a number is never another number.
        Integer m=CriticalFacts.number(x),k=CriticalFacts.number(y);if(m!=null&&k!=null)return m.equals(k);
        String a=key(x),b=key(y);if(a.equals(b))return true;
        String p=a.replaceAll("[aeiouy]",""),q=b.replaceAll("[aeiouy]","");
        if(p.equals(q)&&(p.length()>=3||p.length()==2&&a.length()==b.length()))return true;
        int n=Math.max(a.length(),b.length());
        return n>=4&&!a.isEmpty()&&!b.isEmpty()&&a.charAt(0)==b.charAt(0)&&distance(a,b)<=(n<7?1:2);
    }
    /** 0 to 1: how alike the consonants are. For English written in Hindi letters. */
    static double likeness(String x,String y){
        String a=key(x),b=key(y),p=a.replaceAll("[aeiouyh]",""),q=b.replaceAll("[aeiouyh]","");
        if(p.isEmpty())p=a;if(q.isEmpty())q=b;
        int n=Math.max(p.length(),q.length());return n==0?1:1-(double)distance(p,q)/n;
    }
}
