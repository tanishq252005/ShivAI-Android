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
    MicPump(AudioRecord mic){
        this.mic=mic;worker=new Thread(this::read,"shivai-mic-reader");worker.start();
    }
    private void read(){
        byte[] buffer=new byte[3200];
        try{
            while(!stopped){
                int n=mic.read(buffer,0,buffer.length);
                if(n<0){if(!stopped)error="Microphone interrupted.";break;}
                if(n>0&&!queue.offer(Arrays.copyOf(buffer,n))){error="Device could not process audio fast enough. The captured portion will be saved.";break;}
            }
        }catch(Exception e){if(!stopped)error="Microphone interrupted.";}
        finally{done=true;}
    }
    void stopInput(){if(!stopped){stopped=true;try{mic.stop();}catch(Exception ignored){}}}
    byte[] poll()throws InterruptedException{return queue.poll(100,TimeUnit.MILLISECONDS);}
    @Override public void close(){stopInput();try{worker.join(2000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
