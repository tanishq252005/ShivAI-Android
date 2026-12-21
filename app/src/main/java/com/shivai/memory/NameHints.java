package com.shivai.memory;

import java.util.*;
import java.util.regex.Pattern;

/** Tells Whisper which registered people may be speaking, so it spells their
 * names correctly. A hint never identifies a speaker: names stay unconfirmed. */
final class NameHints {
    static final int MAX_NAMES=12;
    private static final String LEAD="People in this conversation: ";
    static String build(Collection<String> names){
        LinkedHashMap<String,String> kept=new LinkedHashMap<>();
        for(String raw:names){
            if(raw==null)continue;String name=raw.trim().replaceAll("\\s+"," ");
            // English decoding: Latin letters only, so a profile name can never act as other text.
            if(name.length()<2||name.length()>40||!name.matches("[A-Za-z\\u00C0-\\u024F]+(?:[ '-][A-Za-z\\u00C0-\\u024F]+){0,3}"))continue;
            String key=name.toLowerCase(Locale.ROOT);if(!kept.containsKey(key))kept.put(key,name);if(kept.size()==MAX_NAMES)break;
        }
        if(kept.isEmpty())return "";
        StringBuilder out=new StringBuilder(LEAD);for(String n:kept.values())out.append(out.length()>LEAD.length()?", ":"").append(n);
        return out.append('.').toString();
    }
    /** The clip introduces someone whose name we suggested to Whisper. */
    static boolean needsCheck(String text,String hint){
        NameDetector.Intro intro=hint==null||hint.isEmpty()?null:NameDetector.find(text);
        return intro!=null&&Pattern.compile("(?iu)(?<!\\p{L})"+Pattern.quote(intro.name.split(" ")[0])+"(?!\\p{L})").matcher(hint.substring(LEAD.length())).find();
    }
    /** Without the hint Whisper heard another real name: Aditya, not Aditi. */
    static boolean overrode(String hinted,String plain){
        NameDetector.Intro a=NameDetector.find(hinted),b=NameDetector.find(plain);
        if(a==null||b==null)return false;
        String x=a.name.split(" ")[0],y=b.name.split(" ")[0];
        return !x.equalsIgnoreCase(y)&&KnownNames.contains(y);
    }
    /** Whisper can repeat its hint when a clip holds no clear speech. */
    static boolean leaked(String text,String hint){
        return hint!=null&&!hint.isEmpty()&&text!=null&&text.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]","").contains("people in this conversation");
    }
}
