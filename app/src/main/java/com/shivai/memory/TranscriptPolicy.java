package com.shivai.memory;

import java.util.*;
import java.util.regex.*;

/** A conservative heuristic, not a calibrated transcription confidence score. */
final class TranscriptPolicy {
    static final String FAST="fast", BALANCED="balanced", ACCURATE="accurate";
    /** Slow phones may need several times the length of the recording. */
    static long refinementBudgetMs(long audioMs){return Math.max(600000L,Math.min(6*3600000L,audioMs*4));}
    static boolean shouldRefine(String mode,String fast,double mean,double lowest,int words){
        if(FAST.equals(mode))return false;
        if(ACCURATE.equals(mode))return true;
        String t=fast==null?"":fast.toLowerCase(Locale.ROOT).trim();
        // Missing text, weak recognizer scores and names get a second pass.
        if(t.isEmpty()||words<2||mean<0.89||lowest<0.65||CriticalFacts.sensitive(t))return true;
        return NameDetector.find(t)!=null||t.contains("my name")||t.contains("i am called")||t.contains("i'm called")||t.contains("mera naam")||t.contains("mera nam")||t.contains("मेरा नाम")||t.contains("नाम है");
    }
    static boolean criticalConflict(String proposed,String original){
        if(proposed==null||proposed.trim().isEmpty()||original==null||original.trim().isEmpty())return false;
        NameDetector.Intro before=NameDetector.find(original),after=NameDetector.find(proposed);
        if(before!=null&&(after==null||!before.name.equalsIgnoreCase(after.name)))return true;
        return !CriticalFacts.tokens(original).equals(CriticalFacts.tokens(proposed))
                ||!CriticalFacts.claimCues(original).equals(CriticalFacts.claimCues(proposed))
                ||CriticalFacts.conflictingCurrency(proposed);
    }
    static boolean accept(String text,String original){
        return valid(text,original)&&!criticalConflict(text,original);
    }
    static boolean valid(String text,String original){
        if(text==null)return false;
        if(original==null)original="";
        String t=text.trim().toLowerCase(Locale.ROOT);
        // No supported language uses Arabic script.
        if(t.matches("(?s).*\\p{IsArabic}.*"))return false;
        if(t.indexOf('\uFFFD')>=0||t.isEmpty()||!t.matches("(?s).*\\p{L}.*")||t.matches("(?s)^[\\[(].*[\\])]$"))return false;
        if(t.matches("(?s).*(?:thanks? for watching|please subscribe|subtitles by|amara\\.org).*")
                && !original.toLowerCase(Locale.ROOT).contains(t.replaceAll("[.!?]+$","")))return false;
        return !t.matches("(?s).*(\\b[\\p{L}]+[ ,.!]+)\\1{3,}.*");
    }
    /** What to show beside a checked passage for the user to compare, or null.
     * The live draft is often wrong, so it counts only when it was very sure. */
    static String review(String checked,String second,String draft,double mean,double lowest,int words){
        if(second!=null&&!second.trim().isEmpty())return second;
        return words>0&&mean>=.9&&lowest>=.6&&MixedText.factsDiffer(checked,draft)?draft:null;
    }
    static boolean introDisagreement(String primary,String alternative){
        if(alternative==null||alternative.trim().isEmpty())return false;
        NameDetector.Intro a=NameDetector.find(primary),b=NameDetector.find(alternative);
        return (a!=null||b!=null)&&(a==null||b==null||!a.name.equalsIgnoreCase(b.name));
    }
    // Prioritize sensitive passages even when the draft recognizer reports
    // high confidence. Draft confidence alone can miss consequential errors.
    static int refinementPriority(String draft,double mean,double lowest){
        String t=draft==null?"":draft.toLowerCase(Locale.ROOT).trim();
        if(NameDetector.find(t)!=null||t.contains("my name")||t.contains("i am called")||t.contains("i'm called")||t.contains("mera naam")||t.contains("mera nam")||t.contains("मेरा नाम"))return 6;
        if(t.isEmpty())return 5;
        if(CriticalFacts.sensitive(t))return 4;
        return mean<.70||lowest<.35?2:1;
    }
    static String label(String mode){return FAST.equals(mode)?"Fast offline (Vosk)":ACCURATE.equals(mode)?"Accurate offline":"Balanced offline";}
}

