package com.shivai.memory;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;

/** Compare recognized facts without treating alternate number formatting as
 * a change in value. Unparsed phrases are kept as separate tokens. */
final class CriticalFacts {
    private static final String[] UNITS={"zero","one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve","thirteen","fourteen","fifteen","sixteen","seventeen","eighteen","nineteen"};
    private static final String[] TENS={"","","twenty","thirty","forty","fifty","sixty","seventy","eighty","ninety"};
    private static final Map<String,Integer> VALUES=new HashMap<>();
    private static final Map<String,Long> SCALES=new HashMap<>();
    static{
        for(int i=0;i<UNITS.length;i++)VALUES.put(UNITS[i],i);
        for(int i=2;i<TENS.length;i++)VALUES.put(TENS[i],i*10);
        SCALES.put("hundred",100L);SCALES.put("thousand",1000L);SCALES.put("lakh",100000L);SCALES.put("lakhs",100000L);SCALES.put("million",1000000L);SCALES.put("crore",10000000L);SCALES.put("crores",10000000L);
        String[][] hindi={{"3","teen"},{"4","char","chaar"},{"5","paanch","panch","पांच","पाँच"},{"6","chhe","cheh","छह","छः"},{"7","saat","सात"},{"8","aath","आठ"},{"9","nau","नौ"},{"10","das","दस"},{"11","gyarah","ग्यारह"},{"12","barah","बारह"},{"13","terah","तेरह"},{"14","chaudah","चौदह"},{"15","pandrah","pandra","पंद्रह","पन्द्रह"},{"16","solah","सोलह"},{"17","satrah","सत्रह"},{"18","atharah","अठारह"},{"19","unnis","उन्नीस"},{"20","bees","बीस"},{"25","pachees","pachchis","पच्चीस"},{"30","tees","तीस"},{"35","paintees","पैंतीस"},{"40","chalis","chaalis","चालीस"},{"45","paintalis","पैंतालीस"},{"50","pachaas","pachas","पचास"},{"60","साठ"},{"70","sattar","सत्तर"},{"75","pachattar","पचहत्तर"},{"80","assi","अस्सी"},{"90","nabbe","नब्बे"},{"1","ek","एक"},{"2","do","दो"},{"3","तीन"},{"4","चार"}};
        for(String[] row:hindi)for(int i=1;i<row.length;i++)VALUES.put(plain(row[i]),Integer.parseInt(row[0]));
        for(String t:new String[]{"sau","सौ"})SCALES.put(plain(t),100L);
        for(String t:new String[]{"hazaar","hazar","hajar","hajaar","हजार"})SCALES.put(plain(t),1000L);
        SCALES.put(plain("लाख"),100000L);for(String t:new String[]{"karod","karor","करोड़"})SCALES.put(plain(t),10000000L);
    }
    /** Hindi words that also have another everyday meaning: numbers only before a scale. */
    private static final Set<String> NEEDS_SCALE=new HashSet<>(Arrays.asList("do","ek","teen","char","saat","das","bees","tees","nau","assi",plain("एक"),plain("दो")));
    /** The value of a single number word or numeral, or null. */
    static Integer number(String word){
        if(word.matches("[0-9]{1,9}"))return Integer.valueOf(word);
        return NEEDS_SCALE.contains(word)?null:VALUES.get(plain(word));
    }
    private static final Map<String,String> HALVES=new HashMap<>();
    static{for(String t:new String[]{"dhai","dhaai","adhai","ढाई"})HALVES.put(plain(t),"2.5");for(String t:new String[]{"dedh","ded","डेढ़"})HALVES.put(plain(t),"1.5");}
    /** One spelling for letters typed with or without a nukta dot. */
    private static String plain(String t){return java.text.Normalizer.normalize(t,java.text.Normalizer.Form.NFD).replace("\u093c","").replaceAll("[\u200c\u200d]","");}
    // Lexical tokens include punctuation inside written numbers but keep the
    // sentence separators, so "five, six" never becomes the number eleven.
    private static final Pattern TOKEN=Pattern.compile("[\\p{N}]+(?:[.,:][\\p{N}]+)*|[\\p{L}\\p{M}]+(?:['’][\\p{L}\\p{M}]+)?|[^\\s]");
    private static final Set<String> OTHER=new HashSet<>(Arrays.asList(("monday tuesday wednesday thursday friday saturday sunday tomorrow today tonight before after next am pm deadline first second third fourth fifth kal aaj सोमवार मंगलवार बुधवार गुरुवार शुक्रवार शनिवार रविवार कल आज somvar somvaar mangalvar mangalvaar budhvar budhvaar guruvar guruvaar shukravar shukravaar shanivar shanivaar ravivar ravivaar nahi nahin not never no don't won't cannot can't isn't aren't wasn't weren't didn't doesn't haven't hasn't hadn't shouldn't wouldn't couldn't नहीं मत").split(" ")));
    private static final Set<String> OTHER_PLAIN=new HashSet<>();static{for(String t:OTHER)OTHER_PLAIN.add(plain(t));}
    // Lexical cues protect the *kind* of claim as well as its numeric value.
    // This is deliberately conservative: different wording requires review,
    // not an automated assertion that either recognizer is correct.
    private static final Pattern CLAIM=Pattern.compile("(?iu)\\b(?:budgets?|costs?|prices?|deadlines?|due dates?|invoices?|meetings?|approved?|rejected?|cancel(?:led|ed)?|postponed?|launch(?:ed|ing)?|submit(?:ted)?|send|sent|deliver(?:ed|y)?|review(?:ed)?|decided?|agreed?|must|should|if|unless|maybe|might|could|only|at least|at most|january|february|march|april|may|june|july|august|september|october|november|december)\\b|बजट|कीमत|समय|बैठक|रद्द|मंजूर|अगर|यदि|भेज|समीक्षा");
    static List<String> claimCues(String text){
        List<String> out=new ArrayList<>();if(text==null)return out;
        Matcher m=CLAIM.matcher(text.toLowerCase(Locale.ROOT));
        while(m.find())out.add(m.group().replaceAll("\\s+"," "));
        return out;
    }
    static boolean sensitive(String text){
        return text!=null&&(!tokens(text).isEmpty()||!claimCues(text).isEmpty());
    }
    static boolean conflictingCurrency(String text){
        if(text==null)return false;
        boolean amount=false;int units=0;
        for(String t:tokens(text)){
            if(t.startsWith("#")){amount=true;units=0;}
            else if(amount&&t.startsWith("@")){if(++units>1)return true;}
            else{amount=false;units=0;}
        }
        return false;
    }
    private static String numeric(String token){
        StringBuilder ascii=new StringBuilder();boolean hasDigit=false;
        for(int i=0;i<token.length();i++){
            char c=token.charAt(i);int digit=Character.digit(c,10);
            if(digit>=0){ascii.append(digit);hasDigit=true;}else if(c=='.'||c==','||c==':')ascii.append(c);else return null;
        }
        if(!hasDigit)return null;
        String t=ascii.toString();
        // A colon can be a time/ratio; preserve it exactly, do not turn it
        // into a decimal. Only remove valid Western or Indian digit grouping.
        if(t.contains(":"))return t;
        if(t.contains(",")&&!t.matches("[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]+)?")&&!t.matches("[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3}(?:\\.[0-9]+)?"))return t;
        try{return new BigDecimal(t.replace(",","")).stripTrailingZeros().toPlainString();}catch(NumberFormatException e){return null;}
    }
    private static final class NumberPhrase {final long value;final int end;NumberPhrase(long v,int e){value=v;end=e;}}
    private static NumberPhrase words(List<String> tokens,int start){
        Integer first=VALUES.get(tokens.get(start));if(first==null||NEEDS_SCALE.contains(tokens.get(start))&&(start+1>=tokens.size()||!SCALES.containsKey(tokens.get(start+1))))return null;
        long group=first,total=0,previousScale=Long.MAX_VALUE;int i=start+1;boolean hadScale=false;
        while(i<tokens.size()){
            String t=tokens.get(i);
            if("-".equals(t)&&i+1<tokens.size()&&group>=20&&group%10==0){Integer u=VALUES.get(tokens.get(i+1));if(u!=null&&u>0&&u<10){group+=u;i+=2;continue;}}
            if("and".equals(t)&&hadScale&&i+1<tokens.size()&&VALUES.containsKey(tokens.get(i+1))){i++;continue;}
            Long scale=SCALES.get(t);
            if(scale!=null&&group>0&&scale<previousScale){
                if(scale==100){if(group>=10)break;group*=100;hadScale=true;}
                else {total+=group*scale;group=0;previousScale=scale;hadScale=true;}
                i++;continue;
            }
            Integer n=VALUES.get(t);if(n==null)break;
            if((group==0&&hadScale)||(hadScale&&group%100==0&&n<100)||(group>=20&&group%100>=20&&group%10==0&&n>0&&n<10)){group+=n;i++;}
            else break;
        }
        return new NumberPhrase(total+group,i);
    }
    private static String currency(String t){
        if(Arrays.asList("₹","rs","inr","rupee","rupees",plain("रुपये"),plain("रुपए"),plain("रुपया"),"rupaye","rupay","rupaiye","rupiya").contains(t))return "@INR";
        if(Arrays.asList("$","usd","dollar","dollars").contains(t))return "@USD";
        if(Arrays.asList("€","eur","euro","euros").contains(t))return "@EUR";
        if(Arrays.asList("£","gbp","pound","pounds").contains(t))return "@GBP";
        return null;
    }
    private static int addAmount(List<String> source,List<String> out,int start,int end,String value,int lastStandaloneCurrency){
        Set<String> units=new TreeSet<>();
        int before=start-1;if(before>=0&&source.get(before).equals("."))before--;
        if(before>=0&&before==lastStandaloneCurrency&&currency(source.get(before))!=null&&!out.isEmpty()){
            String prefix=currency(source.get(before));
            if(out.get(out.size()-1).equals(prefix)){out.remove(out.size()-1);units.add(prefix);}
        }
        if(end<source.size()&&currency(source.get(end))!=null){units.add(currency(source.get(end)));end++;}
        out.add("#"+value);out.addAll(units);return end;
    }
    static List<String> tokens(String text){
        List<String> source=new ArrayList<>(),out=new ArrayList<>();
        Matcher m=TOKEN.matcher(text.toLowerCase(Locale.ROOT).replace('’','\''));
        while(m.find())source.add(plain(m.group()));
        int lastStandaloneCurrency=-1;
        for(int i=0;i<source.size();){
            String t=source.get(i);String n=numeric(t);
            if(n!=null){
                int start=i;
                if(i+1<source.size()&&SCALES.containsKey(source.get(i+1)))try{
                    n=new BigDecimal(n).multiply(BigDecimal.valueOf(SCALES.get(source.get(i+1)))).stripTrailingZeros().toPlainString();i++;
                }catch(NumberFormatException ignored){}
                i=addAmount(source,out,start,i+1,n,lastStandaloneCurrency);continue;
            }
            String half=HALVES.get(t);
            if(half!=null&&i+1<source.size()&&SCALES.containsKey(source.get(i+1))){
                i=addAmount(source,out,i,i+2,new BigDecimal(half).multiply(BigDecimal.valueOf(SCALES.get(source.get(i+1)))).stripTrailingZeros().toPlainString(),lastStandaloneCurrency);continue;
            }
            NumberPhrase phrase=words(source,i);
            if(phrase!=null){i=addAmount(source,out,i,phrase.end,String.valueOf(phrase.value),lastStandaloneCurrency);continue;}
            String unit=currency(t);if(unit!=null){out.add(unit);lastStandaloneCurrency=i;i++;continue;}
            if(OTHER_PLAIN.contains(t)||SCALES.containsKey(t))out.add(t);
            i++;
        }
        return out;
    }
}
