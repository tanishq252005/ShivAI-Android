package com.shivai.memory;

import java.util.*;

/** Plain-text copy of one conversation. Unconfirmed names and disputed words
 * keep their warnings, because the reader cannot see the app's own labels. */
final class ShareText {
    static final class Row {
        final long seconds;final String speaker,text,alternative;final boolean confirmed;
        Row(long s,String who,boolean sure,String words,String alt){seconds=s;speaker=who;confirmed=sure;text=words;alternative=alt;}
    }
    static String time(long s){
        return s>=3600?String.format(Locale.US,"%d:%02d:%02d",s/3600,s/60%60,s%60):String.format(Locale.US,"%02d:%02d",s/60,s%60);
    }
    static String build(String date,Map<String,List<String>> notes,List<Row> rows){
        StringBuilder out=new StringBuilder("ShivAi conversation, ").append(date).append("\nAutomatic transcript. Check names, dates and amounts before relying on it.\n");
        for(Map.Entry<String,List<String>> group:notes.entrySet()){
            if(group.getValue().isEmpty())continue;
            out.append('\n').append(group.getKey()).append('\n');
            for(String note:group.getValue())out.append("- ").append(note).append('\n');
        }
        out.append("\nTranscript\n");
        for(Row r:rows){
            out.append('[').append(time(r.seconds)).append("] ").append(r.speaker);
            if(!r.confirmed&&!"Unknown speaker".equals(r.speaker))out.append(" (unconfirmed)");
            out.append(": ").append(r.text).append('\n');
            if(r.alternative!=null&&!r.alternative.trim().isEmpty())out.append("    Possible alternative: ").append(r.alternative.trim()).append('\n');
        }
        return out.toString();
    }
}
