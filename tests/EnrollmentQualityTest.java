package com.shivai.memory;
import java.util.*;
final class EnrollmentQualityTest {
    static double[] v(double a,double b){double[] x=new double[512];x[0]=a;x[1]=b;return x;}
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static EnrollmentQuality typical(){
        EnrollmentQuality q=new EnrollmentQuality();
        q.add(v(1,0),230);q.add(v(.99,.04),230);q.add(v(.98,-.06),230);return q;
    }
    public static void main(String[] args){
        check(typical().finish(null,null).accepted(),"consistent sample");
        EnrollmentQuality silence=new EnrollmentQuality();
        silence.add(v(1,0),30);check(!silence.finish(null,null).accepted(),"short speech rejected");
        EnrollmentQuality mixed=typical();mixed.add(v(0,1),200);
        check(!mixed.finish(null,null).accepted(),"inconsistent voice rejected");
        EnrollmentQuality shortSample=new EnrollmentQuality();
        shortSample.add(v(1,0),150);shortSample.add(v(1,0),150);shortSample.add(v(1,0),150);
        check(!shortSample.finish(null,null).accepted(),"insufficient total");
        check(!typical().finish(Collections.singletonList(v(0,1)),null).accepted(),"wrong selected profile");
        check(typical().finish(Arrays.asList(v(1,0),v(.99,.05)),Collections.singletonList(Collections.singletonList(v(0,1)))).accepted(),"good existing sample");
        check(!typical().finish(Collections.singletonList(v(1,0)),Collections.singletonList(Collections.singletonList(v(.99,.02)))).accepted(),"near-identical competitor rejected");
        check(SpeakerMath.profileSimilarity(v(1,0),Arrays.asList(v(1,0),v(0,1),v(0,1)))<.70,"outlier must not dominate");
        System.out.println("PASS: enrollment speech duration, consistency, selected profile and near-tie safeguards (synthetic vectors)");
    }
}
