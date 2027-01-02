package com.shivai.memory;

/** A quiet room is not dead air; three seconds of exact zeros is. */
public class DeadAirTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static byte[] block(int samples,int amplitude,long seed){
        byte[] b=new byte[samples*2];java.util.Random r=new java.util.Random(seed);
        for(int i=0;i<samples;i++){int v=amplitude==0?0:r.nextInt(2*amplitude+1)-amplitude;b[2*i]=(byte)v;b[2*i+1]=(byte)(v>>8);}
        return b;
    }
    public static void main(String[] args){
        DeadAir d=new DeadAir(16000);byte[] zero=block(1600,0,1),hiss=block(1600,2,2);
        // A very quiet room: tiny noise (plus or minus 2 of 32767) for 60 seconds never counts as dead.
        for(int i=0;i<600;i++)check(!d.feed(hiss,hiss.length)&&!d.now(),"quiet room is alive");
        // Zeros shorter than 3 seconds (a digital pause) are not reported.
        for(int i=0;i<29;i++)d.feed(zero,zero.length);
        check(!d.now()&&!d.ever(),"2.9 s of zeros is not dead air");
        check(d.feed(zero,zero.length)&&d.now()&&d.ever(),"3 s of zeros is dead air, reported once");
        check(!d.feed(zero,zero.length),"no repeated report while still dead");
        check(d.feed(hiss,hiss.length)&&!d.now()&&d.ever(),"sound returning is reported, and the gap is remembered");
        // One non-zero sample in a block resets the run.
        DeadAir e=new DeadAir(16000);byte[] almost=block(1600,0,3);almost[1000]=1;
        for(int i=0;i<100;i++)e.feed(i%10==9?almost:zero,1600*2);
        check(!e.ever(),"zeros broken by real samples never add up to dead air");
        // Odd or empty reads do not crash or count.
        DeadAir f=new DeadAir(16000);check(!f.feed(new byte[0],0)&&!f.feed(new byte[]{0},1),"empty and odd reads are ignored");
        System.out.println("PASS: dead microphone after 3 s of exact zeros; quiet rooms and short pauses are not flagged");
    }
}
