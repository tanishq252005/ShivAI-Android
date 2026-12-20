package com.shivai.memory;
public class TranscriptPolicyTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(!TranscriptPolicy.shouldRefine("balanced","the report is ready",.96,.88,4));
        check(TranscriptPolicy.shouldRefine("balanced","the report is ready",.8,.76,4));
        check(TranscriptPolicy.shouldRefine("balanced","my name is Priya",.98,.91,4));
        check(TranscriptPolicy.shouldRefine("balanced","मेरा नाम राहुल है",.99,.91,4));
        check(TranscriptPolicy.shouldRefine("balanced","",0,0,0));
        check(TranscriptPolicy.shouldRefine("accurate","the report is ready",1,1,4));
        check(!TranscriptPolicy.shouldRefine("fast","",0,0,0));
        check(!TranscriptPolicy.accept("[Music]","we agreed"));
        check(!TranscriptPolicy.accept("Thanks for watching.",""));
        check(!TranscriptPolicy.accept("yes yes yes yes yes ","yes"));
        check(TranscriptPolicy.accept("कल रिपोर्ट भेजना",""));
        check(TranscriptPolicy.accept("We decided to meet on Friday.",""));
        check(!TranscriptPolicy.accept("We have met before.","My name is Riya."));
        check(TranscriptPolicy.accept("My name is Riya.","my name is riya"));
        System.out.println("TranscriptPolicyTest passed");
    }
}

