package com.shivai.memory;

import java.util.Locale;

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
    static boolean accept(String text,String original){
        if(text==null)return false;
        String t=text.trim().toLowerCase(Locale.ROOT);
        if(t.isEmpty()||!t.matches("(?s).*\\p{L}.*")||t.matches("(?s)^[\\[(].*[\\])]$"))return false;
        if(t.matches("(?s).*(?:thanks? for watching|please subscribe|subtitles by|amara\\.org).*")
                && !original.toLowerCase(Locale.ROOT).contains(t.replaceAll("[.!?]+$","")))return false;
        return !t.matches("(?s).*(\\b[\\p{L}]+[ ,.!]+)\\1{3,}.*");
    }
    static String label(String mode){return FAST.equals(mode)?"Fast offline (Vosk)":ACCURATE.equals(mode)?"Accurate offline (Whisper)":"Balanced offline (Vosk + selective Whisper)";}
}
