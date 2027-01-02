package com.shivai.memory;

/** Which phones keep one, two or three large speech models in memory. */
public class MemoryTierTest {
    static void check(int got,int want,String what){if(got!=want)throw new AssertionError(what+": got "+got+", expected "+want);}
    public static void main(String[] a){
        long G=MemoryTier.GB;
        check(MemoryTier.of(true,8*G,6*G,false),MemoryTier.LIGHT,"Android's low-RAM flag always wins");
        check(MemoryTier.of(false,2*G,1*G,false),MemoryTier.LIGHT,"2 GB phone");
        check(MemoryTier.of(false,8*G,600_000_000L,false),MemoryTier.LIGHT,"big phone with almost nothing free");
        check(MemoryTier.of(false,3*G,1_200_000_000L,false),MemoryTier.TIGHT,"3 GB phone");
        check(MemoryTier.of(false,4*G,2*G,false),MemoryTier.TIGHT,"4 GB phone");
        check(MemoryTier.of(false,8*G,1_000_000_000L,false),MemoryTier.TIGHT,"8 GB phone under memory pressure");
        check(MemoryTier.of(false,8*G,4*G,true),MemoryTier.TIGHT,"Android reports low memory now");
        check(MemoryTier.of(false,6*G,3*G,false),MemoryTier.FULL,"6 GB phone with memory free");
        check(MemoryTier.of(false,12*G,6*G,false),MemoryTier.FULL,"12 GB phone");
        System.out.println("PASS: memory tiers (low-RAM and 2 GB: one model; 3-4 GB or busy: two; 6 GB+ free: three)");
    }
}
