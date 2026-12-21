package com.shivai.memory;
public class SpeakerMathTest {
  public static void main(String[] args) {
    if(Math.abs(SpeakerMath.cosine(new double[]{1,0},new double[]{2,0})-1)>1e-9)throw new AssertionError("normalization");
    if(Math.abs(SpeakerMath.cosine(new double[]{1,0},new double[]{0,1}))>1e-9)throw new AssertionError("different vectors");
    if(SpeakerMath.cosine(new double[]{0,0},new double[]{1,0})!=-1)throw new AssertionError("invalid vector");
    SpeakerMath.Average a=new SpeakerMath.Average();a.add(new double[]{1,0},49);if(a.get()!=null)throw new AssertionError("short sample");
    a.add(new double[]{1,0},100);a.add(new double[]{1,0},100);if(a.get()==null||Math.abs(a.get()[0]-1)>1e-9)throw new AssertionError("profile");
    double match=SpeakerMath.profileSimilarity(new double[]{1,0},java.util.Arrays.asList(new double[]{1,0},new double[]{.55,Math.sqrt(1-.55*.55)}));
    if(match>=.70)throw new AssertionError("one close sample cannot override insufficient supporting evidence");
    if(!SpeakerMath.provisionalSuggestion(.74,.40,500,3))throw new AssertionError("well separated provisional suggestion");
    if(SpeakerMath.provisionalSuggestion(.84,.72,500,3))throw new AssertionError("similar voices must remain ambiguous");
    if(SpeakerMath.provisionalSuggestion(.74,.40,500,1))throw new AssertionError("one sample cannot support fallback");
    if(SpeakerMath.provisionalSuggestion(.74,.40,350,3))throw new AssertionError("short evidence cannot support fallback");
    System.out.println("Speaker vector arithmetic PASS (synthetic vectors only; no real-world accuracy claim)");
  }
}

