package com.shivai.memory;

import android.content.Context;
import java.util.concurrent.*;

/** Checks passages in order while recording continues; the queue never blocks the microphone.
 * Unqueued or unfinished segments remain available for optional post-stop refinement. */
final class LiveChecker {
    private final LiveWorkQueue<SpeechSegments.Segment> queue=new LiveWorkQueue<>(400,s->0);
    private final Thread worker;
    private final Context context;
    private final String language;private final java.util.Collection<String> names;
    private volatile boolean sealed,failed,checking;
    boolean isRunning(){return worker.isAlive();}
    boolean checking(){return checking;}
    int queued(){return queue.size();}
    boolean failed(){return failed;}
    LiveChecker(Context ctx,String language,java.util.Collection<String> names){
        context=ctx.getApplicationContext();this.language=language;this.names=names;
        worker=new Thread(this::work,"shivai-live-check");worker.setPriority(Thread.NORM_PRIORITY-1);worker.start();
    }
    boolean offer(SpeechSegments.Segment s){return !sealed&&!failed&&s!=null&&s.pcm!=null&&queue.offer(s);}
    synchronized void seal(){sealed=true;queue.seal();}
    boolean await(long timeoutMs) throws InterruptedException {worker.join(timeoutMs);return !worker.isAlive();}
    private void work(){
        SpeechTeam engine=null;
        try{
            while(!sealed){
                SpeechSegments.Segment s=queue.poll(200);
                if(s==null)continue;
                synchronized(this){if(sealed)continue;s.liveStarted=true;}
                try{
                    checking=true;
                    if(engine==null)engine=new SpeechTeam(context,language,names);
                    SpeechSegments.applyCandidate(s,engine.decode(s.pcm,s.position));
                }catch(Exception | LinkageError e){
                    s.liveError=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
                    android.util.Log.w("ShivAi","Live speech refinement skipped: "+s.liveError);
                    if(engine==null)failed=true;
                }finally{if(s.pcm!=null)s.pcm.delete();s.liveDone=true;checking=false;}
                if(failed)break;
            }
        }catch(Exception | LinkageError e){failed=true;android.util.Log.w("ShivAi","Live refinement unavailable; keeping draft");}
        finally{if(engine!=null)engine.close();queue.seal();}
    }
}
