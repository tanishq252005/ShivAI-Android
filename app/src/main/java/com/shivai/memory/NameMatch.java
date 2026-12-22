package com.shivai.memory;

import java.util.*;
import java.util.regex.Pattern;

/** Uses names the phone already knows, or common Indian names, to judge or repair a spoken introduction.
 * It only ever changes a word that is not a real name into a registered one
 * that sounds the same; the result is still an unconfirmed suggestion. */
final class NameMatch {
    private static String first(String name){for(String w:name.trim().split("[\\s-]+"))if(!w.isEmpty())return w;return name;}
    private static boolean registered(String word,Collection<String> names){
        if(names!=null)for(String n:names)if(n!=null&&first(n).equalsIgnoreCase(word))return true;return false;
    }
    static String repair(String text,Collection<String> names){
        NameDetector.Intro intro=NameDetector.find(text);if(names==null)names=java.util.Collections.emptyList();if(intro==null)return text;
        String heard=first(intro.name);if(KnownNames.contains(heard)||registered(heard,names))return text;
        String match=null;
        for(String n:names){
            if(n==null||SoundKey.words(n).isEmpty()||SoundKey.hindi(n)!=SoundKey.hindi(heard))continue;String candidate=first(n);if(SoundKey.words(candidate).isEmpty())continue;
            String a=KnownNames.skeleton(heard),b=KnownNames.skeleton(candidate);if(a.length()<2||!a.equals(b))continue;
            if(match!=null&&!match.equalsIgnoreCase(candidate))return text; // Two people fit: do not choose.
            match=candidate;
        }
        // Nobody registered fits: a common Indian name that sounds the same, once.
        if(match==null&&!SoundKey.hindi(heard))match=KnownNames.soundsLike(heard);
        return match==null?text:Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])"+Pattern.quote(heard)+"(?![\\p{L}\\p{M}])").matcher(text).replaceFirst(java.util.regex.Matcher.quoteReplacement(match));
    }
    /** A real or registered name, or one that two models heard alike. */
    static boolean supported(String text,String other,Collection<String> names){
        NameDetector.Intro intro=NameDetector.find(text);if(intro==null)return false;
        String heard=first(intro.name);if(KnownNames.contains(heard)||registered(heard,names))return true;
        NameDetector.Intro again=other==null?null:NameDetector.find(other);
        return again!=null&&SoundKey.close(heard.toLowerCase(Locale.ROOT),first(again.name).toLowerCase(Locale.ROOT));
    }
}
