package com.shivai.memory;

import android.media.AudioRecord;
import java.util.Arrays;
import java.util.concurrent.*;

/** Dedicated microphone reader. A full queue ends capture visibly instead of silently dropping audio. */
final class MicPump implements AutoCloseable {
    /** 100 ms blocks: a slow phone may fall 60 seconds behind (about 2 MB) before capture ends. */
    final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(600);
    final AudioRecord mic;
    final Thread worker;
    volatile boolean stopped,done;
    volatile String error;
    /** Notices when the phone feeds this app nothing but silence. */
    final DeadAir dead=new DeadAir(16000);
    interface Listener{void changed(boolean dead);}
    private final Listener onDead;
    MicPump(AudioRecord mic){this(mic,null);}
    /** onDead hears true when the input goes dead for 3 seconds, false when sound returns. */
    MicPump(AudioRecord mic,Listener onDead){
        this.mic=mic;this.onDead=onDead;worker=new Thread(this::read,"shivai-mic-reader");worker.start();
    }
    private void read(){
        byte[] buffer=new byte[3200];
        try{
            while(!stopped){
                int n=mic.read(buffer,0,buffer.length);
                if(n<0){if(!stopped)error="Microphone interrupted.";break;}
                if(n>0&&dead.feed(buffer,n)&&onDead!=null)try{onDead.changed(dead.now());}catch(RuntimeException ignored){}
                if(n>0&&!queue.offer(Arrays.copyOf(buffer,n))){error="Device could not process audio fast enough. The captured portion will be saved.";break;}
            }
        }catch(Exception e){if(!stopped)error="Microphone interrupted.";}
        finally{done=true;}
    }
    void stopInput(){if(!stopped){stopped=true;try{mic.stop();}catch(Exception ignored){}}}
    byte[] poll()throws InterruptedException{return queue.poll(100,TimeUnit.MILLISECONDS);}
    @Override public void close(){stopInput();try{worker.join(2000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
