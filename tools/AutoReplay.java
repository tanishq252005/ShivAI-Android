package com.shivai.memory;

import java.nio.file.*;
import java.util.*;

/** Replays the app's automatic-mode decision (AutoChoice) on readings decoded offline by
 * tools/auto_eval.py. fresh: each clip is its own conversation (first-passage behaviour);
 * session: one conversation per set, in order, as the emulator test runs it.
 * Usage: AutoReplay DECODED.tsv OUT.tsv */
public class AutoReplay {
    public static void main(String[] a)throws Exception{
        List<String> out=new ArrayList<>();Map<String,MixedText.Language> sessions=new HashMap<>();Map<String,Integer> pos=new HashMap<>();
        for(String line:Files.readAllLines(Paths.get(a[0]))){
            String[] f=line.split("\t",-1);String kind=f[0],m=f[3],h=f[4],e=f[5];
            String fresh=keep(new MixedText.Language(),0,m,h,e);
            MixedText.Language s=sessions.computeIfAbsent(kind,k->new MixedText.Language());int p=pos.merge(kind,1,Integer::sum)-1;
            String session=keep(s,p,m,h,e);
            out.add(kind+"\t"+f[1]+"\t"+fresh.replace('\t',' ')+"\t"+session.replace('\t',' '));
        }
        Files.write(Paths.get(a[1]),out);System.out.println("replayed "+out.size());
    }
    static String keep(MixedText.Language l,int p,String m,String h,String e){
        String[] k=AutoChoice.pick(l,p,m,h,!h.isEmpty(),false,()->e);
        return AutoChoice.finish(EnglishWords.normalise(k[0]),Collections.<String>emptyList());
    }
}
