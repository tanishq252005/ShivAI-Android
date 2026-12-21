package com.shivai.memory;

import java.util.*;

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
            kept.putIfAbsent(name.toLowerCase(Locale.ROOT),name);if(kept.size()==MAX_NAMES)break;
        }
        return kept.isEmpty()?"":LEAD+String.join(", ",kept.values())+".";
    }
    /** Whisper can repeat its hint when a clip holds no clear speech. */
    static boolean leaked(String text,String hint){
        return hint!=null&&!hint.isEmpty()&&text!=null&&text.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]","").contains("people in this conversation");
    }
}
