package com.shivai.memory;

import java.util.*;
import java.util.regex.*;

final class NameDetector {
    // Only explicit self-introductions, not generic "I am going..." or a third-party name.
    private static final Pattern INTRO=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])(?:my\\s+name\\s+(?:is|['’]s)|my\\s+name['’]s|i\\s+am\\s+called|i['’]m\\s+called|myself|call\\s+me|mera\\s+na+m(?:\\s+hai)?|मेरा\\s+नाम(?:\\s+है)?)\\s*[:,-]?\\s+");
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M}'’.-]*");
    private static final Set<String> STOP=new HashSet<>(Arrays.asList("back","later","when","please","at","on","for","if","in","after","before","and","or","but","i","we","you","he","she","they","will","would","can","could","from","am","is","are","this","that","today","tomorrow","my","your","here","working","student","hi","hello","thanks","thank","hai","hoon","hun","aur","main","mein","hu","h","से","है","हूँ","हूं","और","मैं","आज","कल","जी","जीहां"));
    static final class Intro { final String name; final int start,end;
        Intro(String n,int s,int e){name=n;start=s;end=e;}
    }
    static Intro find(String input){
        if(input==null)return null;
        Matcher m=INTRO.matcher(input);
        while(m.find()){
            int from=m.end();Matcher w=WORD.matcher(input);w.region(from,input.length());
            StringBuilder n=new StringBuilder();int end=from,count=0;
            while(w.find()&&count<3){
                String original=w.group(),token=original.replaceAll("[.]+$","");
                if(!input.substring(end,w.start()).matches("\\s*")||token.isEmpty()||STOP.contains(token.toLowerCase(Locale.ROOT)))break;
                if(token.matches("(?i)^(?:unknown|name|someone|nothing)$"))break;
                if(n.length()>0)n.append(' ');
                n.append(token);end=w.end();count++;
                if(original.endsWith("."))break;
            }
            if(count>0&&n.length()<=80){
                String[] names=n.toString().split("\\s+");StringBuilder display=new StringBuilder();
                for(String token:names){if(display.length()>0)display.append(' ');display.append(Character.toUpperCase(token.charAt(0))).append(token.substring(1));}
                return new Intro(display.toString(),m.start(),end);
            }
        }
        return null;
    }
}
