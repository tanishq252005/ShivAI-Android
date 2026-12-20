package com.shivai.memory;

import java.util.*;
import java.util.regex.*;

/** Conservative self-introduction extraction. All results are suggestions, never enrollment. */
final class NameDetector {
    private static final Pattern EXPLICIT=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])(?:my\\s+name\\s+(?:is|['’]s)|my\\s+name['’]s|i\\s+am\\s+called|i['’]m\\s+called|myself|call\\s+me|mera\\s+na+m(?:\\s+hai)?|मेरा\\s+नाम(?:\\s+है)?)\\s*[:,-]?\\s+");
    private static final Pattern GREETING=Pattern.compile("(?iu)(?:^|[.!?।]\\s*)(?:hi|hello|hey|namaste|नमस्ते)[, !.-]*\\s+(?:i\\s+am|i['’]m|this\\s+is)\\s+");
    private static final Pattern BARE=Pattern.compile("(?iu)(?:^|[.!?।]\\s*)(?:i\\s+am|i['’]m|this\\s+is)\\s+");
    private static final Pattern HINGLISH=Pattern.compile("(?iu)(?:^|[.!?।]\\s*|(?:hi|hello|hey|namaste)[, ]+)(?:main|mein|mai|मैं)\\s+([\\p{L}\\p{M}]+(?:[ -][\\p{L}\\p{M}]+){0,2}?)\\s+(?:hoon|hun|hu|हूँ|हूं|हू)(?![\\p{L}\\p{M}])");
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M}'’.-]*");
    private static final Set<String> STOP=new HashSet<>(Arrays.asList(("back later when please at on for if in after before and or but i we you he she they will would can could from am is are this that today tomorrow my your here working student hi hello thanks thank hai hoon hun aur main mein hu h nice meet good morning evening pleased glad a an the happy ready busy fine tired sorry hungry going trying looking feeling doing learning excited speaking talking meeting waiting recording calling starting stopping running studying watching listening sending making planning checking reviewing coming leaving sitting standing driving eating drinking confident sure confused interested available unavailable responsible concerned proud nervous late early online offline done finished named known not available there new unknown name someone nothing taxi doctor engineer बोल रहा रही से है हूँ हूं और मैं आज कल जी काम पढ़ रहा हूँ हूँगा हूं जीहां नमस्ते").split(" ")));
    static final class Intro { final String name; final int start,end;
        Intro(String n,int s,int e){name=n;start=s;end=e;}
    }
    private static String display(String value) {
        StringBuilder b=new StringBuilder();
        for(String s:value.trim().split("\\s+")){if(b.length()>0)b.append(' ');b.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1));}
        return b.toString();
    }
    private static Intro scan(String text, Pattern pattern, boolean requireBoundary){
        Matcher m=pattern.matcher(text);
        while(m.find()){
            Matcher w=WORD.matcher(text);w.region(m.end(),text.length());
            StringBuilder n=new StringBuilder();int end=m.end(),count=0;boolean boundary=false;
            while(count<3&&w.find()){
                String original=w.group(), token=original.replaceAll("[.]+$","");
                if(!text.substring(end,w.start()).matches("\\s*")){boundary=true;break;}
                if(token.isEmpty()||STOP.contains(token.toLowerCase(Locale.ROOT))){boundary=true;break;}
                if(n.length()>0)n.append(' ');n.append(token);end=w.end();count++;
                if(original.endsWith(".")){boundary=true;break;}
            }
            if(end>=text.length()||text.substring(end).trim().matches("^[,;:!?।.].*"))boundary=true;
            // Greetings without explicit "name" require a clear boundary; do not guess long phrases.
            if(count>0&&n.length()<=80&&(!requireBoundary||boundary||count<3))return new Intro(display(n.toString()),m.start(),end);
        }
        return null;
    }
    static Intro find(String input){
        if(input==null)return null;
        Intro explicit=scan(input,EXPLICIT,false);if(explicit!=null)return explicit;
        Intro greeting=scan(input,GREETING,true);if(greeting!=null)return greeting;
        Intro bare=scan(input,BARE,true);
        if(bare!=null){Matcher m=BARE.matcher(input);if(m.find()){
            String spoken=input.substring(m.end(),bare.end).trim();if(!spoken.isEmpty()&&Character.isUpperCase(spoken.charAt(0)))return bare;
        }}
        Matcher m=HINGLISH.matcher(input);
        while(m.find()){
            String value=m.group(1);boolean ok=true;
            for(String word:value.split("\\s+"))if(STOP.contains(word.toLowerCase(Locale.ROOT)))ok=false;
            if(ok&&value.length()<=80)return new Intro(display(value),m.start(),m.end());
        }
        return null;
    }
}
