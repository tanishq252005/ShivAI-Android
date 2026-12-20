package com.shivai.memory;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reference-based word error rate; punctuation/case are excluded, words and
 * numbers are not silently treated as equivalent. Works on Unicode scripts. */
final class SpeechAccuracy {
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
    static List<String> words(String text){
        List<String> out=new ArrayList<>();
        Matcher m=WORD.matcher(Normalizer.normalize(text==null?"":text,Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        while(m.find())out.add(m.group());
        return out;
    }
    static double wordErrorRate(String reference,String actual){
        List<String> a=words(reference),b=words(actual);
        if(a.isEmpty())throw new IllegalArgumentException("Non-empty reference required");
        int[] previous=new int[b.size()+1],current=new int[b.size()+1];
        for(int j=0;j<=b.size();j++)previous[j]=j;
        for(int i=1;i<=a.size();i++){
            current[0]=i;
            for(int j=1;j<=b.size();j++)current[j]=Math.min(Math.min(previous[j]+1,current[j-1]+1),previous[j-1]+(a.get(i-1).equals(b.get(j-1))?0:1));
            int[] tmp=previous;previous=current;current=tmp;
        }
        return (double)previous[b.size()]/a.size();
    }
}
