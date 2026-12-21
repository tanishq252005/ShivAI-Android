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
        String[][] same={{"ten thousand rupees","10,000 rupees"},{"two lakh","2,00,000"},{"two lakh","2 lakh"},{"five people","5 people"},{"twenty five","25"},{"one crore five lakh","10500000"},{"three hundred twelve","312"}};
        for(String[] p:same)if(SpeechAccuracy.numberAwareErrorRate(p[0],p[1])!=0)throw new AssertionError("Same number, different style: "+p[1]+" -> "+SpeechAccuracy.numbersAsWords(p[1]));
        String[][] other={{"eight thousand","80,000"},{"five people","6 people"},{"two lakh","2 crore"},{"at five thirty","at 5:30"},{"fifteen","50"},{"seven","007"}};
        for(String[] p:other)if(SpeechAccuracy.numberAwareErrorRate(p[0],p[1])==0)throw new AssertionError("A different value must stay an error: "+p[1]);
        System.out.println("PASS: WER substitutions, deletions, insertions, Unicode and critical numbers");
    }
}
