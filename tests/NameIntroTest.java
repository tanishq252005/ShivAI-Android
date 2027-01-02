package com.shivai.memory;

/** Self-introductions in English, Hinglish and Hindi, as the speech models write them,
 * and sentences that only mention a name or describe a state (never a self-introduction). */
public class NameIntroTest {
    static int f=0;
    static void intro(String text,String expected){
        NameDetector.Intro i=NameDetector.find(text);String got=i==null?null:i.name;
        if(expected==null?got!=null:!expected.equals(got)){f++;System.out.println("  FAIL \""+text+"\" -> "+got+" (expected "+expected+")");}
    }
    public static void main(String[] a){
        // English
        intro("My name is Rahul. I will send the report on Monday.","Rahul");
        intro("Hi everyone, I am Neha and I work in sales.","Neha");
        intro("Hello, this is Vikram from the finance team.","Vikram");
        // Hinglish in Roman letters
        intro("Hello, main Rahul hoon, sales dekhta hoon.","Rahul");
        intro("Mera naam Priya hai aur main design karti hoon.","Priya");
        // Hindi script, including how the models write it
        intro("मेरा नाम राहुल है। मैं कल रिपोर्ट भेजूँगा।","राहुल");
        intro("हाय, मैं राहुल हूँ, मैं sales team में काम करता हूँ।","राहुल");
        intro("नमस्कार, मैं अदिति हूँ","अदिति");
        intro("मै प्रिया हूँ और मैं डिज़ाइन देखती हूँ","प्रिया");
        intro("मेरा नाम करण भाई मैं कल आऊँगा","करण");
        intro("मेरा नाम समीर हैई मैं कल रिपोर्ट भेजूँगा","समीर");
        // Mentions, reports and states: no self-introduction
        intro("Rahul is our new manager.",null);
        intro("कल राहुल से बात करो, वो budget देखेगा।",null);
        intro("उसने कहा मैं राहुल हूँ",null);
        intro("She told me, my name is Kritika.",null);
        intro("मैं ठीक हूँ",null);
        intro("मैं घर पर हूँ",null);
        intro("main thoda busy hoon",null);
        intro("I am happy to help.",null);
        System.out.println(f==0?"PASS: English, Hinglish and Hindi self-introductions found; mentions, reports and moods ignored":"NameIntroTest: "+f+" failure(s)");
        if(f>0)System.exit(1);
    }
}
