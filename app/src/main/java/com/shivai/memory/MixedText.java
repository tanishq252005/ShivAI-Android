package com.shivai.memory;

import java.util.*;

/** Combines what three small recognisers heard in one passage.
 * mixed:   hears Hindi and English and writes each in its own script, but
 *          misses more Hindi words.
 * hindi:   hears Hindi and mixed speech best, but writes English words in
 *          Hindi letters.
 * english: hears English best and nothing else.
 * Rules were chosen on half of a public Indian speech set and checked on the
 * other half. See tools/collect_outputs.py and LOCAL-VALIDATION.md. */
final class MixedText {
    static final double ENGLISH_SHARE=.7,LIKENESS=.7;
    /** What the mixed recogniser writes for a cough or a click. */
    private static final Set<String> NOISE=new HashSet<>(Arrays.asList("thank you","thank you very much"));
    private static boolean latin(String w){for(int i=0;i<w.length();i++){char c=w.charAt(i);if(!(c>='a'&&c<='z'||c>='0'&&c<='9'||c=='_'))return false;}return !w.isEmpty();}
    static double englishShare(String mixed){
        List<String> w=SoundKey.words(mixed);if(w.isEmpty())return 0;int n=0;for(String x:w)if(latin(x))n++;return (double)n/w.size();
    }
    /** At least 0.16 s clearly louder than the passage's own background: six times
     * its quietest tenth, and above -62 dBFS. Relative, so quiet or distant speech
     * is kept while silence and steady room noise are not. */
    static boolean hasSpeech(float[] pcm,int from,int length){
        int frames=length/320;if(frames<8)return false;double[] level=new double[frames];
        for(int f=0;f<frames;f++){double sum=0;for(int i=from+f*320;i<from+f*320+320;i++)sum+=pcm[i]*pcm[i];level[f]=Math.sqrt(sum/320);}
        double[] sorted=level.clone();Arrays.sort(sorted);double limit=Math.max(.0008,6*sorted[frames/10]);
        int loud=0;for(double l:level)if(l>limit&&++loud>=8)return true;
        return false;
    }
    /** A recogniser stuck on one word: "xp xp xp xp". */
    static boolean looped(String text){
        List<String> w=SoundKey.words(text);int run=1;
        for(int i=1;i<w.size();i++){run=w.get(i).equals(w.get(i-1))?run+1:1;if(run>=4)return true;}
        return false;
    }
    /** Remembers whether the last sentences were English, because one unclear
     * sentence in the middle of an English talk is most likely English too. */
    /** Decides, passage by passage, whether people are speaking English. It also
     * learns the conversation: once several full passages are clearly English and
     * none Hindi, it is an English conversation and stays English until someone
     * clearly speaks Hindi. */
    static final class Language {
        private int run,last=-2,englishPassages,hindiPassages;
        boolean englishConversation(){return englishPassages>=3&&hindiPassages==0;}
        boolean english(String mixed,String hindi,int position){
            if(position!=last+1)run=0;last=position;
            List<String> words=SoundKey.words(looped(mixed)?"":mixed);double share=englishShare(looped(mixed)?"":mixed);
            boolean clear=!words.isEmpty()&&share>=ENGLISH_SHARE&&!NOISE.contains(join(words));
            boolean clearlyHindi=words.size()>=3&&share<.2;
            if(words.size()>=4){if(clear)englishPassages++;if(clearlyHindi)hindiPassages++;}
            // A short remark inside a long English stretch is English too: "Goodbye, my love."
            boolean use=clear||run>=2&&words.size()>=2&&share>=.2||run>=3&&words.size()<=4||words.isEmpty()&&SoundKey.words(hindi).isEmpty();
            if(words.size()>=3)run=clear?run+1:0;
            return use||englishConversation()&&!clearlyHindi;
        }
    }
    /** Plain Hindi: the Hinglish model wrote no English word at all. The Hindi
     * model alone is the most accurate on such passages. */
    static boolean pureHindi(String mixed,String hindi){
        List<String> w=SoundKey.words(looped(mixed)?"":mixed);
        if(w.size()<3||SoundKey.words(hindi).isEmpty()||looped(hindi))return false;
        for(String x:w)if(latin(x))return false;
        return true;
    }
    static String combine(String mixed,String hindi){return combine(mixed,hindi,false);}
    /** @param alone the Hindi model is not available on this phone */
    static String combine(String mixed,String hindi,boolean alone){
        mixed=mixed==null?"":mixed.trim();hindi=hindi==null?"":hindi.trim();
        if(looped(mixed))mixed="";if(looped(hindi))hindi="";
        List<String> b=SoundKey.words(mixed);
        if(NOISE.contains(join(b))&&!alone){mixed="";b=Collections.emptyList();}
        if(hindi.isEmpty())return mixed;if(mixed.isEmpty())return hindi;
        List<String> a=SoundKey.words(hindi),shownA=surface(hindi,a),shownB=surface(mixed,b);
        StringBuilder out=new StringBuilder();
        for(int[] pair:align(a,b)){
            if(pair[0]<0)continue;
            String h=a.get(pair[0]),w=shownA.get(pair[0]);
            if(pair[1]>=0){
                String m=b.get(pair[1]);boolean same=SoundKey.close(h,m);
                // The same word: the mixed model spells it better. English: only if it sounds alike.
                if((same||latin(m)&&SoundKey.likeness(h,m)>=LIKENESS)&&(latin(m)||!m.matches(".*[a-z].*")))w=shownB.get(pair[1]);
            }
            if(out.length()>0)out.append(' ');out.append(w);
        }
        return out.toString();
    }
    /** True when two readings disagree about an amount, a date or a "not". Days are
     * compared by sound, so मंडे and Monday agree. */
    static boolean factsDiffer(String a,String b){
        return !facts(a).equals(facts(b));
    }
    private static final Map<String,String> SAME=new HashMap<>();
    static{
        String[][] sets={{"monday","मंडे","सोमवार"},{"tuesday","ट्यूसडे","मंगलवार"},{"wednesday","वेडनेसडे","बुधवार"},{"thursday","थर्सडे","गुरुवार"},{"friday","फ्राइडे","शुक्रवार"},{"saturday","सैटरडे","शनिवार"},{"sunday","संडे","रविवार"},{"not","नहीं","नही","nahi","nahin","no","never","कभी"}};
        for(String[] set:sets)for(String w:set)SAME.put(w,set[0]);
    }
    private static Set<String> facts(String text){
        Set<String> out=new TreeSet<>();
        for(String t:CriticalFacts.tokens(text))if(t.startsWith("#"))out.add(t);
        for(String w:SoundKey.words(text)){String same=SAME.get(w);if(same!=null)out.add(same);}
        return out;
    }
    private static String join(List<String> words){StringBuilder s=new StringBuilder();for(String w:words)s.append(s.length()>0?" ":"").append(w);return s.toString();}
    /** The words as written, with their dots and joiners, one for each compared word. */
    private static List<String> surface(String text,List<String> words){
        List<String> out=new ArrayList<>();
        for(String w:text.split("[^\\p{L}\\p{M}\\p{Nd}_\\u200c\\u200d]+"))if(!SoundKey.words(w).isEmpty())out.add(w);
        return out.size()==words.size()?out:words;
    }
    private static List<int[]> align(List<String> a,List<String> b){
        int n=a.size(),m=b.size();double[][] d=new double[n+1][m+1];boolean[][] same=new boolean[n+1][m+1];
        for(int i=0;i<=n;i++)d[i][0]=i;for(int j=0;j<=m;j++)d[0][j]=j;
        for(int i=1;i<=n;i++)for(int j=1;j<=m;j++){
            same[i][j]=SoundKey.close(a.get(i-1),b.get(j-1));
            d[i][j]=Math.min(Math.min(d[i-1][j]+1,d[i][j-1]+1),d[i-1][j-1]+(same[i][j]?0:1.1));
        }
        LinkedList<int[]> out=new LinkedList<>();int i=n,j=m;
        while(i>0||j>0){
            if(i>0&&j>0&&Math.abs(d[i][j]-d[i-1][j-1]-(same[i][j]?0:1.1))<1e-9)out.addFirst(new int[]{--i,--j});
            else if(i>0&&Math.abs(d[i][j]-d[i-1][j]-1)<1e-9)out.addFirst(new int[]{--i,-1});
            else out.addFirst(new int[]{-1,--j});
        }
        return out;
    }
}
