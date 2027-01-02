package com.shivai.memory;

/** Real microphones always pick up a little noise, even in a silent room. A long run of
 * exact zeros means the phone gave this app no sound at all: a call, another recorder, or
 * a muted input. Works on every Android version (MicMonitor covers Android 10+ only). */
final class DeadAir {
    static final int SECONDS=3;
    private final long limit;private long zeros;private volatile boolean now,ever;
    DeadAir(int sampleRate){limit=(long)sampleRate*SECONDS;}
    /** Feeds 16-bit mono PCM. @return true when this block changed the dead/alive state. */
    boolean feed(byte[] pcm,int n){
        boolean allZero=n>=2;
        for(int i=0;i+1<n;i+=2)if(pcm[i]!=0||pcm[i+1]!=0){allZero=false;break;}
        zeros=allZero?zeros+n/2:0;
        boolean dead=zeros>=limit;if(dead)ever=true;
        if(dead==now)return false;now=dead;return true;
    }
    boolean now(){return now;}
    boolean ever(){return ever;}
}
