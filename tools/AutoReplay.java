package com.shivai.memory;

import java.nio.file.*;
import java.util.*;

/** Replays the app's automatic-mode decision (AutoChoice) on readings decoded offline by
 * tools/auto_eval.py, plus two alternatives for comparison.
 * Columns: kind, index, app (fresh conversation per clip), app (one session per set),
 * branch the app took (english/pure_hindi/combined), alt_shruti (English model when judged
 * English, otherwise Shruti alone), alt_no_pure (as the app, but never the Hindi model alone).
 * Usage: AutoReplay DECODED.tsv OUT.tsv */
public class AutoReplay {
    public static void main(String[] a)throws Exception{
        List<String> out=new ArrayList<>();Map<String,MixedText.Language> sessions=new HashMap<>();Map<String,Integer> pos=new HashMap<>();
        for(String line:Files.readAllLines(Paths.get(a[0]))){
            String[] f=line.split("\t",-1);String kind=f[0],m=f[3],h=f[4],e=f[5];
            String fresh=keep(new MixedText.Language(),0,m,h,e);
            MixedText.Language s=sessions.computeIfAbsent(kind,k->new MixedText.Language());int p=pos.merge(kind,1,Integer::sum)-1;
            String session=keep(s,p,m,h,e);
            boolean english=new MixedText.Language().english(m,h,0)&&!SoundKey.words(e).isEmpty()&&!MixedText.looped(e);
            String branch=english?"english":MixedText.pureHindi(m,h)?"pure_hindi":"combined";
            String altShruti=clean(english?e:m);
            String altNoPure=clean(english?e:MixedText.combine(m,h,false));
            out.add(String.join("\t",kind,f[1],tab(fresh),tab(session),branch,tab(altShruti),tab(altNoPure)));
        }
        Files.write(Paths.get(a[1]),out);System.out.println("replayed "+out.size());
    }
    static String tab(String s){return s.replace('\t',' ');}
    static String clean(String t){return AutoChoice.finish(EnglishWords.normalise(t),Collections.<String>emptyList());}
    static String keep(MixedText.Language l,int p,String m,String h,String e){
        String[] k=AutoChoice.pick(l,p,m,h,!h.isEmpty(),false,()->e);
        return clean(k[0]);
    }
}
