package com.shivai.memory;
final class SpeechAccuracyTest {
    private static void eq(double actual,double expected){if(Math.abs(actual-expected)>1e-9)throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        eq(SpeechAccuracy.wordErrorRate("The report is ready.","THE REPORT IS READY!"),0);
        eq(SpeechAccuracy.wordErrorRate("the report is ready","the report ready"),.25);
        eq(SpeechAccuracy.wordErrorRate("the report is ready","the report isn't ready"),.5);
        eq(SpeechAccuracy.wordErrorRate("the report is ready","the report is very ready"),.25);
        eq(SpeechAccuracy.wordErrorRate("मैं राहुल हूँ।","मैं राहुल हूँ"),0);
        eq(SpeechAccuracy.wordErrorRate("5 thousand rupees","50 thousand rupees"),1.0/3);
        eq(SpeechAccuracy.wordErrorRate("report monday",""),1);
        boolean rejected=false;try{SpeechAccuracy.wordErrorRate("","test");}catch(IllegalArgumentException e){rejected=true;}
        if(!rejected)throw new AssertionError("empty reference");
        System.out.println("PASS: WER substitutions, deletions, insertions, Unicode and critical numbers");
    }
}
