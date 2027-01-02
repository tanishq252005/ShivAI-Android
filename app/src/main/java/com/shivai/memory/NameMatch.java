package com.shivai.memory;

import java.util.*;
import java.util.regex.Pattern;

/** Uses names the phone already knows (registered voices and people met at events), or common
 * Indian names, to repair a misheard self-introduction ("My name is Rival" for Rahul).
 * It only changes a word that is not itself a real name, only when exactly one known name
 * clearly sounds like it, and the result is still an unconfirmed suggestion. When two names
 * fit about equally (Rahul and Rahil), nothing is changed. */
final class NameMatch {
    /** A listed name this close or closer, with no rival nearby, replaces the heard word. */
    static final double SURE=.30;
    /** Names further than this never count as a fit. */
    static final double LIMIT=.45;
    /** The best fit must beat the next one by this much. */
    static final double MARGIN=.12;

    private static String first(String name){for(String w:name.trim().split("[\\s-]+"))if(!w.isEmpty())return w;return name;}
    private static boolean registered(String word,Collection<String> names){
        if(names!=null)for(String n:names)if(n!=null&&first(n).equalsIgnoreCase(word))return true;return false;
    }
    static String repair(String text,Collection<String> names){
        NameDetector.Intro intro=NameDetector.find(text);if(names==null)names=Collections.emptyList();if(intro==null)return text;
        String heard=first(intro.name);if(KnownNames.contains(heard)||registered(heard,names))return text;
        String match=SoundKey.hindi(heard)?null:closest(heard,names);
        // Nobody known fits: a common Indian name that sounds the same, once.
        if(match==null&&!SoundKey.hindi(heard))match=KnownNames.soundsLike(heard);
        return match==null?text:Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])"+Pattern.quote(heard)+"(?![\\p{L}\\p{M}])").matcher(text).replaceFirst(java.util.regex.Matcher.quoteReplacement(match));
    }
    /** The one known first name that clearly sounds like the heard word, or null (none, or two alike). */
    static String closest(String heard,Collection<String> names){
        double best=9,second=9;String found=null;Set<String> seen=new HashSet<>();
        for(String n:names){
            if(n==null||SoundKey.hindi(n))continue;String c=first(n);if(c.length()<2||!seen.add(c.toLowerCase(Locale.ROOT)))continue;
            double d=distance(heard,c);
            if(d<best){second=best;best=d;found=c;}else if(d<second)second=d;
        }
        if(found==null||best>SURE||second-best<MARGIN)return null;
        return Character.toUpperCase(found.charAt(0))+found.substring(1);
    }
    /** Names that fit about as well as the best one: shown as choices, never applied silently. */
    static List<String> choices(String heard,Collection<String> names){
        List<double[]> scored=new ArrayList<>();List<String> list=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(String n:names){if(n==null||SoundKey.hindi(n))continue;String c=first(n);if(c.length()>=2&&seen.add(c.toLowerCase(Locale.ROOT))){list.add(c);scored.add(new double[]{distance(heard,c),list.size()-1});}}
        scored.sort((a,b)->Double.compare(a[0],b[0]));List<String> out=new ArrayList<>();
        for(double[] s:scored)if(s[0]<=LIMIT&&s[0]-scored.get(0)[0]<MARGIN&&out.size()<3)out.add(list.get((int)s[1]));
        return out;
    }

    /** "Rahul/Priya/…" from the likely names: first names in Latin letters only. */
    static String hotwords(Collection<String> names){
        if(names==null)return null;LinkedHashSet<String> out=new LinkedHashSet<>();
        for(String n:names){
            if(n==null)continue;String f=n.trim().split("[\\s-]+")[0];
            if(f.matches("[A-Za-z]{2,20}"))out.add(Character.toUpperCase(f.charAt(0))+f.substring(1).toLowerCase(Locale.ROOT));
            if(out.size()>=60)break;
        }
        return out.isEmpty()?null:String.join("/",out);
    }

    /** Every listed Indian first name, for when no person or event is known yet. Listened for
     * gently (see SpeechTeam): it helps Rahul, Neha and the like without turning Oliver into an Indian name. */
    static String generic(){return String.join("/",KnownNames.latin());}
    static final float LIKELY_SCORE=1.0f,GENERIC_SCORE=0.5f;

    /* ---------- How alike two names sound, 0 (same) to about 1 (unrelated) ---------- */
    private static final String[][] SPELL={{"ph","f"},{"w","v"},{"kh","k"},{"gh","g"},{"th","t"},{"dh","d"},{"bh","b"},{"sh","s"},{"ch","c"},{"ee","i"},{"oo","u"},{"y","i"},{"z","j"},{"q","k"},{"ck","k"},{"x","ks"}};
    static String sound(String word){
        String w=word.toLowerCase(Locale.ROOT).replaceAll("[^a-z]","");
        for(String[] s:SPELL)w=w.replace(s[0],s[1]);
        w=w.replaceAll("(.)\\1+","$1");                       // doubled letters
        return w.replaceAll("(?<=[aeiou])r(?=[^aeiou]|$)","");  // the 'r' English models add after a vowel
    }
    private static boolean vowel(char c){return "aeiou".indexOf(c)>=0;}
    private static final Set<String> NEAR=new HashSet<>(Arrays.asList("vb","vh","td","kg","sj","mn","lr","pb","fv"));
    private static double swap(char a,char b){
        if(a==b)return 0;if(vowel(a)&&vowel(b))return .35;    // vowels blur easily
        return NEAR.contains(""+a+b)||NEAR.contains(""+b+a)?.6:1;
    }
    static double distance(String x,String y){
        String a=sound(x),b=sound(y);double[][] d=new double[a.length()+1][b.length()+1];
        for(int i=0;i<=a.length();i++)d[i][0]=i*.8;for(int j=0;j<=b.length();j++)d[0][j]=j*.8;
        for(int i=1;i<=a.length();i++)for(int j=1;j<=b.length();j++){
            char p=a.charAt(i-1),q=b.charAt(j-1);
            double del=vowel(p)||p=='h'?.5:.8,ins=vowel(q)||q=='h'?.5:.8;
            d[i][j]=Math.min(Math.min(d[i-1][j]+del,d[i][j-1]+ins),d[i-1][j-1]+swap(p,q));
        }
        return d[a.length()][b.length()]/Math.max(1,Math.max(a.length(),b.length()));
    }

    /** A real or registered name, or one that two models heard alike. */
    static boolean supported(String text,String other,Collection<String> names){
        NameDetector.Intro intro=NameDetector.find(text);if(intro==null)return false;
        String heard=first(intro.name);if(KnownNames.contains(heard)||registered(heard,names))return true;
        NameDetector.Intro again=other==null?null:NameDetector.find(other);
        return again!=null&&SoundKey.close(heard.toLowerCase(Locale.ROOT),first(again.name).toLowerCase(Locale.ROOT));
    }
}
