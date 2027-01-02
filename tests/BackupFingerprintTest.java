package com.shivai.memory;

import java.util.*;

/** Restore must skip true copies only: same time, language and words. */
public class BackupFingerprintTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    public static void main(String[] args){
        long t=1735689600000L;
        List<String> a=Arrays.asList("Budget ₹5,000 rakhte hain","Monday tak prototype"),b=Arrays.asList("Let's meet after the demo","Send the deck");
        String fa=BackupFile.fingerprint(t,"mix",a);
        check(fa.equals(BackupFile.fingerprint(t,"mix",new ArrayList<>(a))),"same conversation must match");
        check(!fa.equals(BackupFile.fingerprint(t,"mix",b)),"same time and line count but different words must be kept");
        check(!fa.equals(BackupFile.fingerprint(t,"hi",a)),"different language is a different conversation");
        check(!fa.equals(BackupFile.fingerprint(t+1,"mix",a)),"different start time is a different conversation");
        check(!fa.equals(BackupFile.fingerprint(t,"mix",Arrays.asList(a.get(1),a.get(0)))),"order of lines matters");
        check(!BackupFile.fingerprint(t,"mix",Arrays.asList("ab","c")).equals(BackupFile.fingerprint(t,"mix",Arrays.asList("a","bc"))),"line boundaries matter");
        check(BackupFile.fingerprint(t,"mix",Arrays.asList((String)null)).equals(BackupFile.fingerprint(t,"mix",Arrays.asList(""))),"missing text is read as empty");
        check(fa.length()==64,"SHA-256 hex");
        System.out.println("PASS: restore skips only true copies (time, language and exact words)");
    }
}
