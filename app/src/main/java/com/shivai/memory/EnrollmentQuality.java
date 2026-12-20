package com.shivai.memory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Rejects insufficient or inconsistent enrollment evidence. These conservative
 * research thresholds must be calibrated on real consenting speakers. */
final class EnrollmentQuality {
    static final int WINDOW_SECONDS=5,MIN_WINDOW_FRAMES=150,MIN_TOTAL_FRAMES=600,MIN_WINDOWS=3;
    static final double MIN_AGREEMENT=.68,MIN_EXISTING_MATCH=.70,MIN_MARGIN=.08;
    private final List<double[]> windows=new ArrayList<>();
    private final SpeakerMath.Average average=new SpeakerMath.Average();
    private int frames=0;
    static final class Result {
        final double[] sample; final String reason;
        Result(double[] v,String r){sample=v;reason=r;}
        boolean accepted(){return sample!=null;}
    }
    void add(double[] sample,int speechFrames){
        if(sample==null||sample.length!=512||speechFrames<MIN_WINDOW_FRAMES||windows.size()>=5)return;
        double[] n=SpeakerMath.normalize(sample);if(n==null)return;
        windows.add(n);frames+=speechFrames;average.add(n,speechFrames);
    }
    int acceptedWindows(){return windows.size();}
    int speechSeconds(){return frames/100;}
    Result finish(List<double[]> existing,List<List<double[]>> otherProfiles){
        if(windows.size()<MIN_WINDOWS||frames<MIN_TOTAL_FRAMES)
            return new Result(null,"Not enough clear speech. Speak naturally for the full sample, alone and close to the phone.");
        for(int i=0;i<windows.size();i++)for(int j=i+1;j<windows.size();j++)
            if(SpeakerMath.cosine(windows.get(i),windows.get(j))<MIN_AGREEMENT)
                return new Result(null,"The sample changed too much between sections. Use one speaker, a quiet room and a steady microphone distance.");
        double[] sample=average.get();
        if(sample==null)return new Result(null,"Could not create a reliable voice sample.");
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
