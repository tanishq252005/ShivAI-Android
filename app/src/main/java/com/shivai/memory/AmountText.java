package com.shivai.memory;

import java.util.regex.*;

/** Repairs how Whisper writes rupee amounts. It changes notation only when the
 * spoken unit settles it ("... rupees"), never the digits. */
final class AmountText {
    private static final Pattern RUPEES=Pattern.compile("(?i)(?:[$£€]\\s*)?([0-9][0-9.,]*)(\\s*(?:thousand|lakhs?|crores?|hundred))?\\s+(?:rupees?|rubies|ruby|rupies)\\b");
    static String repair(String text){
        if(text==null)return null;
        Matcher m=RUPEES.matcher(text);StringBuffer out=new StringBuffer();
        while(m.find()){
            String n=m.group(1),scale=m.group(2)==null?"":m.group(2);
            // Real gemstones: "five rubies" stays.
            if(m.group().toLowerCase(java.util.Locale.ROOT).contains("rub")&&scale.isEmpty()&&n.length()<4&&"$£€".indexOf(m.group().charAt(0))<0)continue;
            // 2.30,000 can only be the Indian grouping 2,30,000.
            if(n.matches("[0-9]{1,2}(?:[.,][0-9]{2})+,[0-9]{3}"))n=n.replace('.',',');
            m.appendReplacement(out,Matcher.quoteReplacement(n+scale+" rupees"));
        }
        return m.appendTail(out).toString();
    }
    /** Digits grouped in a way that matches no number system: needs review. */
    static boolean doubtful(String text){
        if(text==null)return false;
        Matcher m=Pattern.compile("[0-9]+(?:[.,][0-9]+)+").matcher(text);
        while(m.find()){
            String n=m.group();
            if(!n.matches("[0-9]+\\.[0-9]+")&&!n.matches("[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]+)?")&&!n.matches("[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3}(?:\\.[0-9]+)?")&&!n.matches("[0-9]{1,2}\\.[0-9]{1,2}\\.[0-9]{2,4}")&&!n.matches("[0-9](?:,[0-9])+"))return true;
        }
        return false;
    }
}
