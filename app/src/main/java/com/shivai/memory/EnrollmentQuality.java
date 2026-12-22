package com.shivai.memory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Rejects insufficient or inconsistent enrollment evidence. These conservative
 * research thresholds must be calibrated on real consenting speakers. */
final class EnrollmentQuality {
    static final int WINDOW_SECONDS=8,MIN_WINDOW_FRAMES=400,MIN_TOTAL_FRAMES=1200,MIN_WINDOWS=3,MAX_SECONDS=40;
    static final double MIN_AGREEMENT=.68,MIN_EXISTING_MATCH=.70,MIN_MARGIN=.08,/** The app treats .70 as probably the same person, so warn from there. */ DUPLICATE_MATCH=.70;
    private final List<double[]> windows=new ArrayList<>();
    private final SpeakerMath.Average average=new SpeakerMath.Average();
    private int frames=0;
    private boolean acousticConflict;
    static final class Result {
        final double[] sample; final String reason; /** Position of an already registered voice this sounds like, or -1. */ final int duplicate;
        Result(double[] v,String r){this(v,r,-1);}
        Result(double[] v,String r,int d){sample=v;reason=r;duplicate=d;}
        boolean accepted(){return sample!=null;}
    }
    /** Any acoustically inconsistent or only provisional window is a reason
     * to restart, not an opportunity to discard evidence of a second voice. */
    void addWindow(double[] sample,int speechFrames,boolean inconsistent,boolean provisional){
        if(inconsistent||provisional){acousticConflict=true;return;}
        add(sample,speechFrames);
    }
    void add(double[] sample,int speechFrames){
        if(sample==null||sample.length!=512||speechFrames<MIN_WINDOW_FRAMES||windows.size()>=5)return;
        double[] n=SpeakerMath.normalize(sample);if(n==null)return;
        for(double[] previous:windows)if(SpeakerMath.cosine(previous,n)<MIN_AGREEMENT)acousticConflict=true;
        windows.add(n);frames+=speechFrames;average.add(n,speechFrames);
    }
    boolean ready(){return !acousticConflict&&windows.size()>=MIN_WINDOWS&&frames>=MIN_TOTAL_FRAMES;}
    boolean conflicting(){return acousticConflict;}
    int acceptedWindows(){return windows.size();}
    int speechSeconds(){return frames/100;}
    Result finish(List<double[]> existing,List<List<double[]>> otherProfiles){
        if(acousticConflict)return new Result(null,"Voice consistency check failed. Record one person alone, with a steady microphone distance.");
        if(!ready())
            return new Result(null,"Not enough clear speech. Speak naturally for the full sample, alone and close to the phone.");
        for(int i=0;i<windows.size();i++)for(int j=i+1;j<windows.size();j++)
            if(SpeakerMath.cosine(windows.get(i),windows.get(j))<MIN_AGREEMENT)
                return new Result(null,"The sample changed too much between sections. Use one speaker, a quiet room and a steady microphone distance.");
        double[] sample=average.get();
        if(sample==null)return new Result(null,"Could not create a reliable voice sample.");
        if((existing==null||existing.isEmpty())&&otherProfiles!=null){
            int closest=-1;double match=DUPLICATE_MATCH;
            for(int i=0;i<otherProfiles.size();i++){double score=SpeakerMath.profileSimilarity(sample,otherProfiles.get(i));if(score>=match){match=score;closest=i;}}
            if(closest>=0)return new Result(sample,null,closest);
        }
        if(existing!=null&&!existing.isEmpty()){
            double selected=SpeakerMath.profileSimilarity(sample,existing);
            if(selected<MIN_EXISTING_MATCH)
                return new Result(null,"This voice is not sufficiently consistent with the selected profile. Re-record the registered person or create a separate profile.");
            double competing=-1;
            if(otherProfiles!=null)for(List<double[]> other:otherProfiles)
                competing=Math.max(competing,SpeakerMath.profileSimilarity(sample,other));
            if(competing>=MIN_EXISTING_MATCH&&selected-competing<MIN_MARGIN)
                return new Result(null,"This voice is too close to another profile. Check the selected person and record a clearer sample.");
        }
        return new Result(sample,null);
    }
}
