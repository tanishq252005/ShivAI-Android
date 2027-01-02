package com.shivai.memory;

/** How many large speech models a phone can hold at once while checking speech.
 * LIGHT: Shruti alone for Hindi and Hinglish (low-RAM phones, or little memory free).
 * TIGHT: Shruti plus one of the Hindi or English models at a time. Host measurement with
 *   the shipped models: about 470 MB of model memory at peak instead of about 700 MB.
 * FULL: all three stay loaded (6 GB phones and up with memory free). */
final class MemoryTier {
    private MemoryTier(){}
    static final int LIGHT=0,TIGHT=1,FULL=2;
    static final long GB=1_000_000_000L;
    static int of(boolean lowRamDevice,long total,long available,boolean lowNow){
        if(lowRamDevice||total<2_600_000_000L||available<700_000_000L)return LIGHT;
        if(lowNow||total<6*GB||available<1_500_000_000L)return TIGHT;
        return FULL;
    }
}
