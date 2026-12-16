package com.shivai.memory;
public class SpeakerMathTest {
  public static void main(String[] args) {
    if(Math.abs(SpeakerMath.cosine(new double[]{1,0},new double[]{2,0})-1)>1e-9)throw new AssertionError("normalization");
    if(Math.abs(SpeakerMath.cosine(new double[]{1,0},new double[]{0,1}))>1e-9)throw new AssertionError("different vectors");
    if(SpeakerMath.cosine(new double[]{0,0},new double[]{1,0})!=-1)throw new AssertionError("invalid vector");
    SpeakerMath.Average a=new SpeakerMath.Average();a.add(new double[]{1,0},49);if(a.get()!=null)throw new AssertionError("short sample");
    a.add(new double[]{1,0},100);a.add(new double[]{1,0},100);if(a.get()==null||Math.abs(a.get()[0]-1)>1e-9)throw new AssertionError("profile");
    System.out.println("Speaker vector arithmetic PASS (synthetic vectors only; no real-world accuracy claim)");
  }
}
