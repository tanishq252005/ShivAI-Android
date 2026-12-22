package com.shivai.memory;

import java.util.Arrays;

/** Decides where one passage ends. Cutting inside a word costs far more accuracy
 * than any other choice, so a passage ends in the middle of a real pause, or,
 * when nobody pauses, at the quietest moment of the last few seconds. */
final class PauseCutter {
    static final int FRAME=640 /* 20 ms of 16 kHz 16-bit audio */,LEAST=3*32000,MOST=15*32000;
    private static final int PAUSE=20,HISTORY=1000,LOOK_BACK=4*50;
    private final double[] recent=new double[HISTORY];private int seen;
    private final byte[] partial=new byte[FRAME];private int held;
    private double[] levels=new double[MOST/FRAME+64];private int frames,quietRun;
    private double loud=0;
    /** Add audio of the current passage. @return bytes of it that belong to this passage, or -1 to continue. */
    int add(byte[] pcm,int length){
        int cut=-1;
        for(int i=0;i<length;i++){
            partial[held++]=pcm[i];
            if(held==FRAME){held=0;cut=frame(level(partial),cut);}
        }
        return cut;
    }
    private int frame(double level,int cut){
        recent[seen++%HISTORY]=level;
        if(seen%25==0||loud==0){double[] s=Arrays.copyOf(recent,Math.min(seen,HISTORY));Arrays.sort(s);loud=s[(int)(.9*(s.length-1))];}
        if(frames==levels.length)levels=Arrays.copyOf(levels,frames*2);
        levels[frames++]=level;quietRun=level<Math.max(10,.12*loud)?quietRun+1:0;
        if(cut>=0)return cut;
        if(quietRun>=PAUSE&&(long)frames*FRAME>=LEAST)return (frames-quietRun/2)*FRAME;
        if((long)frames*FRAME>=MOST){
            int best=frames;double lowest=Double.MAX_VALUE;
            for(int i=Math.max(5,frames-LOOK_BACK);i<=frames-5;i++){double sum=0;for(int k=i-5;k<i+5;k++)sum+=levels[k];if(sum<lowest){lowest=sum;best=i;}}
            return best*FRAME;
        }
        return -1;
    }
    /** Start the next passage with the audio that followed the cut. */
    void cut(int bytes){
        int first=bytes/FRAME,left=Math.max(0,frames-first);
        System.arraycopy(levels,first,levels,0,left);frames=left;quietRun=0;
        double floor=Math.max(10,.12*loud);for(int i=left-1;i>=0&&levels[i]<floor;i--)quietRun++;
    }
    private static double level(byte[] b){
        double sum=0;for(int i=0;i<b.length;i+=2){int v=(short)((b[i]&255)|(b[i+1]&255)<<8);sum+=(double)v*v;}
        return Math.sqrt(sum/(b.length/2));
    }
}
