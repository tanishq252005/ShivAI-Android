package com.shivai.memory;
public class VoiceConsistencyTest {
    static void check(boolean p){if(!p)throw new AssertionError();}
    public static void main(String[] args){
        VoiceConsistency.Result same=VoiceConsistency.combine(new double[]{1,0},new double[]{.95,.05});check(same.vector!=null&&!same.inconsistent);
        VoiceConsistency.Result mixed=VoiceConsistency.combine(new double[]{1,0},new double[]{0,1});check(mixed.vector==null&&mixed.inconsistent);
        check(VoiceConsistency.combine(new double[]{1,0},null).vector==null);
        VoiceConsistency.Result recovered=VoiceConsistency.resolve(new double[]{1,0},new double[]{.6,.8},new double[]{.894,.447});
        check(recovered.vector!=null&&recovered.provisional&&!recovered.inconsistent);
        check(VoiceConsistency.resolve(new double[]{1,0},new double[]{0,1},new double[]{.7,.7}).inconsistent);
        check(VoiceConsistency.resolve(new double[]{1,0},new double[]{.6,.8},new double[]{1,0}).inconsistent);
        System.out.println("PASS: two-window agreement and mixed-evidence abstention");
    }
}
