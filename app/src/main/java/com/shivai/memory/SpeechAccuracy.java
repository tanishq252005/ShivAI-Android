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
    private static final String[] SMALL="zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
    private static final String[] TENS=",,twenty,thirty,forty,fifty,sixty,seventy,eighty,ninety".split(",");
    static String spoken(long n){
        if(n<20)return SMALL[(int)n];
        if(n<100)return TENS[(int)(n/10)]+(n%10==0?"":" "+SMALL[(int)(n%10)]);
        long[] size={10000000,100000,1000,100};String[] unit={"crore","lakh","thousand","hundred"};
        for(int i=0;i<4;i++)if(n>=size[i])return spoken(n/size[i])+" "+unit[i]+(n%size[i]==0?"":" "+spoken(n%size[i]));
        return SMALL[0];
    }
    /** Writes whole numbers as words, so "10,000" and "ten thousand" match while
     * any different value still counts as an error. Times, decimals and codes stay as written. */
    static String numbersAsWords(String text){
        Matcher m=Pattern.compile("(?<![\\p{L}\\p{N}.,:])([0-9]{1,3}(?:,[0-9]{2,3})+|[0-9]{1,9})(?![\\p{L}\\p{N}]|[.,:][0-9])").matcher(text==null?"":text);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String raw=m.group(1);boolean grouped=raw.contains(",");
            boolean valid=!grouped||raw.matches("[0-9]{1,3}(,[0-9]{3})+")||raw.matches("[0-9]{1,2}(,[0-9]{2})*,[0-9]{3}");
            String digits=raw.replace(",","");
            m.appendReplacement(out,valid&&digits.length()<10&&(digits.length()==1||digits.charAt(0)!='0')?spoken(Long.parseLong(digits)):Matcher.quoteReplacement(raw));
        }
        return m.appendTail(out).toString();
    }
    /** Word error rate that ignores only how a number is written. Report it beside the strict rate. */
    static double numberAwareErrorRate(String reference,String actual){return wordErrorRate(numbersAsWords(reference),numbersAsWords(actual));}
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
