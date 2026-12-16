package com.shivai.memory;

final class SpeakerMath {
    static double[] normalize(double[] x) {
        double sum=0; for(double v:x) { if(Double.isNaN(v)||Double.isInfinite(v)) return null; sum+=v*v; }
        if(sum<=1e-12)return null;
        double[] out=new double[x.length]; double norm=Math.sqrt(sum);
        for(int i=0;i<x.length;i++)out[i]=x[i]/norm;
        return out;
    }
    static double cosine(double[] a,double[] b) {
        if(a==null||b==null||a.length!=b.length)return -1;
        double[] x=normalize(a),y=normalize(b);if(x==null||y==null)return -1;
        double dot=0;for(int i=0;i<x.length;i++)dot+=x[i]*y[i];return dot;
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
