package com.shivai.memory;

final class SpeakerMath {
    static double[] normalize(double[] x) {
        double sum=0; for(double v:x) { if(Double.isNaN(v)||Double.isInfinite(v)) return null; sum+=v*v; }
        if(Double.isInfinite(sum)||sum<=1e-12)return null;
        double[] out=new double[x.length]; double norm=Math.sqrt(sum);
        for(int i=0;i<x.length;i++)out[i]=x[i]/norm;
        return out;
    }
    static double cosine(double[] a,double[] b) {
        if(a==null||b==null||a.length!=b.length)return -1;
        double dot=0,aa=0,bb=0;for(int i=0;i<a.length;i++){if(Double.isNaN(a[i])||Double.isInfinite(a[i])||Double.isNaN(b[i])||Double.isInfinite(b[i]))return -1;dot+=a[i]*b[i];aa+=a[i]*a[i];bb+=b[i]*b[i];}
        double norm=Math.sqrt(aa)*Math.sqrt(bb);return norm>1e-12?Math.max(-1,Math.min(1,dot/norm)):-1;
    }
    static int tier(double best,double second,int frames){
        // These are research thresholds, not calibrated identity probabilities.
        if(frames>=100&&best>=.78&&best-second>=.12)return 2;
        if(frames>=100&&best>=.70&&best-second>=.08)return 1;
        return 0;
    }
    static class Average {
        double[] total; int frames;
        void add(double[] a,int f){
            double[] n=normalize(a);if(n==null||f<50)return;
            if(total==null)total=new double[n.length];
            if(total.length!=n.length)return;
            for(int i=0;i<n.length;i++)total[i]+=n[i]*f;
            frames+=f;
        }
        double[] get(){return frames<200||total==null?null:normalize(total);}
    }
}

