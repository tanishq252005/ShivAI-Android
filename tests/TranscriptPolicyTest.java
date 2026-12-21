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
        check(TranscriptPolicy.accept("The budget is 5,000 rupees.","the budget is five thousand rupees"));
        check(TranscriptPolicy.decide("My name is Rahul.","My name is Ray.",.55,.2,4)==TranscriptPolicy.Decision.USE_WHISPER_REVIEW);
        check(TranscriptPolicy.decide("My name is Rahul.","My name is Ray.",.95,.88,4)==TranscriptPolicy.Decision.KEEP_DRAFT_REVIEW);
        check(TranscriptPolicy.decide("Thanks for watching.","not ready",.2,.1,2)==TranscriptPolicy.Decision.REJECT);
        check(TranscriptPolicy.introDisagreement("My name is Rahul.","My name is Ray."));
        check(!TranscriptPolicy.introDisagreement("My name is Rahul, see you Monday.","My name is Rahul, see you Tuesday."));
        check(NameDetector.find("My name is T-A-N-I-S-H-Q, I will send the report.").name.equals("Tanishq"));
        check(NameDetector.find("My name is Anne-Marie.").name.equals("Anne-Marie"));
        check(TranscriptPolicy.decide("The budget is wrong.","The budget is ready.",.92,.85,4,.45)==TranscriptPolicy.Decision.KEEP_DRAFT_REVIEW);
        check(TranscriptPolicy.decide("The budget is ready.","",0,0,0,.39)==TranscriptPolicy.Decision.REJECT);
        check(TranscriptPolicy.shouldRefine("balanced","the budget is 5000 rupees",.99,.98,6));
        check(TranscriptPolicy.shouldRefine("balanced","we approved the design",.99,.98,4));
        check(TranscriptPolicy.criticalConflict("The picture is 5000 rupees.","The budget is 5000 rupees."));
        check(TranscriptPolicy.refinementPriority("The budget is 5000 rupees.",.99,.98)>TranscriptPolicy.refinementPriority("the report is ready",.99,.98));
        check(TranscriptPolicy.refinementPriority("My name is Riya.",.99,.98)>TranscriptPolicy.refinementPriority("The budget is 5000 rupees.",.99,.98));
        check(TranscriptPolicy.decide("We should meet on Monday.","we should meet on Tuesday",.99,.98,5,.90)==TranscriptPolicy.Decision.USE_WHISPER_REVIEW);
        check(TranscriptPolicy.decide("The budget is 5000 rupees.","missing words",.55,.43,2,.59)==TranscriptPolicy.Decision.USE_WHISPER_REVIEW);
        check(TranscriptPolicy.decide("We should meet Monday.","we should meet Tuesday",.97,.92,4,.59)==TranscriptPolicy.Decision.KEEP_DRAFT_REVIEW);
        check(TranscriptPolicy.FAST.equals(TranscriptPolicy.effectiveMode("accurate",true,false)));
        check(TranscriptPolicy.ACCURATE.equals(TranscriptPolicy.effectiveMode("accurate",true,true)));
        check(TranscriptPolicy.ACCURATE.equals(TranscriptPolicy.effectiveMode("accurate",false,false)));
        check(TranscriptPolicy.decideHindi("कल रिपोर्ट भेजें","आज रिपोर्ट भेजें")==TranscriptPolicy.Decision.USE_WHISPER_REVIEW);
        check(TranscriptPolicy.decideHindi("कल रिपोर्ट भेजें","कल रिपोर्ट भेजें")==TranscriptPolicy.Decision.ACCEPT);
        check(TranscriptPolicy.decideHindi("","कल रिपोर्ट भेजें")==TranscriptPolicy.Decision.REJECT);
        check(TranscriptPolicy.decideHindi("hello","कल रिपोर्ट भेजें")==TranscriptPolicy.Decision.REJECT);
        check(TranscriptPolicy.decideHindi("कल रि\uFFFDर्ट भेजें","कल रिपोर्ट भेजें")==TranscriptPolicy.Decision.REJECT);
        System.out.println("TranscriptPolicyTest passed");
    }
}

