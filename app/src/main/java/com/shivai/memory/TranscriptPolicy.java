package com.shivai.memory;

import java.util.*;
import java.util.regex.*;

/** A conservative heuristic, not a calibrated transcription confidence score. */
final class TranscriptPolicy {
    static final String FAST="fast", BALANCED="balanced", ACCURATE="accurate";
    // Explicit Hindi must never silently use the poorly performing Base model.
    static String effectiveMode(String requested,boolean hindi,boolean optionalHindiReady){
        return hindi&&!optionalHindiReady?FAST:requested;
    }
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
    private static boolean valid(String text,String original){
        if(text==null)return false;
        if(original==null)original="";
        String t=text.trim().toLowerCase(Locale.ROOT);
        // No supported language uses Arabic script; Whisper falls into it on Hindi speech.
        if(t.matches("(?s).*\\p{IsArabic}.*"))return false;
        if(t.indexOf('\uFFFD')>=0||t.isEmpty()||!t.matches("(?s).*\\p{L}.*")||t.matches("(?s)^[\\[(].*[\\])]$"))return false;
        if(t.matches("(?s).*(?:thanks? for watching|please subscribe|subtitles by|amara\\.org).*")
                && !original.toLowerCase(Locale.ROOT).contains(t.replaceAll("[.!?]+$","")))return false;
        return !t.matches("(?s).*(\\b[\\p{L}]+[ ,.!]+)\\1{3,}.*");
    }
    enum Decision { ACCEPT, KEEP_DRAFT_REVIEW, USE_WHISPER_REVIEW, REJECT }
    // Prefer a valid second pass if the draft is weak, but retain disputed
    // facts for explicit review rather than presenting them as verified.
    static Decision decide(String candidate,String original,double mean,double lowest,int words){
        if(!valid(candidate,original))return Decision.REJECT;
        if(!criticalConflict(candidate,original))return Decision.ACCEPT;
        return words>0&&(mean<.75||lowest<.35)?Decision.USE_WHISPER_REVIEW:Decision.KEEP_DRAFT_REVIEW;
    }
    static Decision decide(String candidate,String original,double mean,double lowest,int words,double candidateMean){
        if(!valid(candidate,original)||!Double.isFinite(candidateMean)||candidateMean<.40)return Decision.REJECT;
        boolean draft=original!=null&&!original.trim().isEmpty();
        if(!draft)return Decision.ACCEPT;
        boolean different=!SpeechAccuracy.words(candidate).equals(SpeechAccuracy.words(original));
        if(!different)return Decision.ACCEPT;
        // Vosk scores and Whisper probabilities are not on a common scale.
        // A strong Vosk score must not veto a valid completed Whisper pass.
        // Prefer Whisper's observed stronger text quality while keeping both
        // readings whenever consequential words disagree or evidence is weak.
        boolean disputed=criticalConflict(candidate,original);
        if(candidateMean>=.65)return disputed?Decision.USE_WHISPER_REVIEW:Decision.ACCEPT;
        if(candidateMean>=.50&&(mean<.75||lowest<.35))return Decision.USE_WHISPER_REVIEW;
        return Decision.KEEP_DRAFT_REVIEW;
    }
    // The Hindi CTC candidate outperformed the pinned Hindi draft engine on
    // two small real-speech batches. Its API exposes no token confidence.
    // Keep both readings on every disagreement; never auto-learn its names.
    static Decision decideHindi(String candidate,String original){
        if(!valid(candidate,original)||!candidate.matches("(?s).*\\p{IsDevanagari}.*"))return Decision.REJECT;
        if(original==null||original.trim().isEmpty()||SpeechAccuracy.words(candidate).equals(SpeechAccuracy.words(original)))return Decision.ACCEPT;
        return Decision.USE_WHISPER_REVIEW;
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
    static String label(String mode){return FAST.equals(mode)?"Fast offline (Vosk)":ACCURATE.equals(mode)?"Accurate offline (Whisper)":"Balanced offline (Vosk + selective Whisper)";}
}

