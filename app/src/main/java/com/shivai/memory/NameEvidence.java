package com.shivai.memory;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Token-score evidence for the exact name span, not overall phrase confidence.
 * Scores remain heuristics, never identity probabilities. Missing coverage abstains. */
final class NameEvidence {
    static final class Span {
        final int start,end;final double score;
        Span(int a,int b,double s){start=a;end=b;score=s;}
    }
    static boolean supported(String raw,List<Span> spans){
        NameDetector.Intro intro=NameDetector.find(raw);
        if(intro==null)return true;
        if(intro.weakSyntax)return false;
        int start=raw.substring(0,intro.nameStart).getBytes(StandardCharsets.UTF_8).length;
        int end=raw.substring(0,intro.nameEnd).getBytes(StandardCharsets.UTF_8).length;
        if(end<=start)return false;
        byte[] name=raw.substring(intro.nameStart,intro.nameEnd).getBytes(StandardCharsets.UTF_8);
        double[] scores=new double[end-start];Arrays.fill(scores,-1);
        for(Span span:spans){
            if(Double.isNaN(span.score)||Double.isInfinite(span.score)||span.score<0||span.score>1||span.end<=span.start)continue;
            for(int i=Math.max(start,span.start);i<Math.min(end,span.end);i++)
                scores[i-start]=scores[i-start]<0?span.score:Math.min(scores[i-start],span.score);
        }
        double sum=0;int count=0;
        for(int i=0;i<scores.length;i++){
            int b=name[i]&255;
            // Skip whitespace and ASCII punctuation, but require letters and
            // every UTF-8 byte of non-ASCII text to have acoustic evidence.
            if(b<128&&!Character.isLetterOrDigit((char)b))continue;
            if(scores[i]<.45)return false;sum+=scores[i];count++;
        }
        return count>0&&sum/count>=.76;
    }
}
