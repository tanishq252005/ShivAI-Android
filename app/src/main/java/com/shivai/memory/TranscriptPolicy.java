package com.shivai.memory;

import java.util.*;
import java.util.regex.*;

/** A conservative heuristic, not a calibrated transcription confidence score. */
final class TranscriptPolicy {
    static final String FAST="fast", BALANCED="balanced", ACCURATE="accurate";
    static boolean shouldRefine(String mode,String fast,double mean,double lowest,int words){
        if(FAST.equals(mode))return false;
        if(ACCURATE.equals(mode))return true;
        String t=fast==null?"":fast.toLowerCase(Locale.ROOT).trim();
        // Missing text, weak recognizer scores and names get a second pass.
        if(t.isEmpty()||words<2||mean<0.89||lowest<0.65)return true;
        return NameDetector.find(t)!=null||t.contains("my name")||t.contains("i am called")||t.contains("i'm called")||t.contains("mera naam")||t.contains("mera nam")||t.contains("मेरा नाम")||t.contains("नाम है");
    }
    private static final Pattern CRITICAL=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:[0-9०-९]+(?:[.,:][0-9०-९]+)*|zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|thousand|lakh|million|crore|monday|tuesday|wednesday|thursday|friday|saturday|sunday|tomorrow|today|kal|aaj|सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार|कल|आज|पांच|पाँच|दस|पचास|हजार|लाख|not|never|no|don't|won't|cannot|नहीं|मत)(?![\\p{L}\\p{N}])");
    private static List<String> tokens(String text){
        List<String> out=new ArrayList<>();Matcher m=CRITICAL.matcher(text.toLowerCase(Locale.ROOT));while(m.find())out.add(m.group());return out;
    }
    static boolean criticalConflict(String proposed,String original){
        if(proposed==null||proposed.trim().isEmpty()||original==null||original.trim().isEmpty())return false;
        NameDetector.Intro before=NameDetector.find(original),after=NameDetector.find(proposed);
        if(before!=null&&(after==null||!before.name.equalsIgnoreCase(after.name)))return true;
        return !tokens(original).equals(tokens(proposed));
    }
    static boolean accept(String text,String original){
        if(text==null||criticalConflict(text,original))return false;
        if(original==null)original="";
        String t=text.trim().toLowerCase(Locale.ROOT);
        if(t.isEmpty()||!t.matches("(?s).*\\p{L}.*")||t.matches("(?s)^[\\[(].*[\\])]$"))return false;
        if(t.matches("(?s).*(?:thanks? for watching|please subscribe|subtitles by|amara\\.org).*")
                && !original.toLowerCase(Locale.ROOT).contains(t.replaceAll("[.!?]+$","")))return false;
        return !t.matches("(?s).*(\\b[\\p{L}]+[ ,.!]+)\\1{3,}.*");
    }
    static String label(String mode){return FAST.equals(mode)?"Fast offline (Vosk)":ACCURATE.equals(mode)?"Accurate offline (Whisper)":"Balanced offline (Vosk + selective Whisper)";}
}

