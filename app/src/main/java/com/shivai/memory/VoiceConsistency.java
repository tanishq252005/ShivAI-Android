package com.shivai.memory;

/** Abstain rather than identify a blended utterance as a single speaker.
 * Acoustic agreement is a heuristic, not an overlap detector. */
final class VoiceConsistency {
    static final double MIN_AGREEMENT=.65;
    static final class Result {
        final double[] vector;final boolean inconsistent,provisional;
        Result(double[] v,boolean i){this(v,i,false);}
        Result(double[] v,boolean i,boolean p){vector=v;inconsistent=i;provisional=p;}
    }
    static Result combine(double[] left,double[] right){
        if(left==null||right==null)return new Result(null,false);
        if(SpeakerMath.cosine(left,right)<MIN_AGREEMENT)return new Result(null,true);
        double[] a=SpeakerMath.normalize(left),b=SpeakerMath.normalize(right);
        if(a==null||b==null||a.length!=b.length)return new Result(null,false);
        for(int i=0;i<a.length;i++)a[i]+=b[i];
        return new Result(SpeakerMath.normalize(a),false);
    }
    /** A third acoustic view can rescue ordinary within-speaker variation.
     * Only provisional matches are allowed; never enroll or learn a name from
     * this weaker evidence. Thresholds need independent real-speaker testing. */
    static Result resolve(double[] left,double[] right,double[] full){
        Result primary=combine(left,right);
        if(!primary.inconsistent||full==null)return primary;
        if(SpeakerMath.cosine(left,right)>=.50 &&
           SpeakerMath.cosine(left,full)>=.82 &&
           SpeakerMath.cosine(right,full)>=.82){
            double[] v=SpeakerMath.normalize(full);
            if(v!=null)return new Result(v,false,true);
        }
        return primary;
    }
}
