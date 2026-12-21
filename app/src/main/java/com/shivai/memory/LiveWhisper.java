package com.shivai.memory;

import android.content.Context;
import java.util.concurrent.*;

/** One reusable inference context; bounded queue never blocks microphone/recognizer work.
 * Unqueued or unfinished segments remain available for optional post-stop refinement. */
final class LiveWhisper {
    private final LiveWorkQueue<SpeechSegments.Segment> queue=new LiveWorkQueue<>(3,SpeechSegments::priority);
    private final Thread worker;
    private final Context context;
    private final String language;private final boolean smallModel;
    private volatile boolean sealed,failed,checking;
    boolean isRunning(){return worker.isAlive();}
    boolean checking(){return checking;}
    int queued(){return queue.size();}
    boolean failed(){return failed;}
    LiveWhisper(Context ctx,String language){this(ctx,language,false);}
    LiveWhisper(Context ctx,String language,boolean small){
        context=ctx.getApplicationContext();this.language=language;smallModel=small;
        worker=new Thread(this::work,"shivai-live-whisper");worker.setPriority(Thread.NORM_PRIORITY-1);worker.start();
    }
    boolean offer(SpeechSegments.Segment s){return !sealed&&!failed&&s!=null&&s.pcm!=null&&queue.offer(s);}
    synchronized void seal(){sealed=true;queue.seal();}
    boolean await(long timeoutMs) throws InterruptedException {worker.join(timeoutMs);return !worker.isAlive();}
    private void work(){
        SpeechRefiner engine=null;
        try{
            while(!sealed){
                SpeechSegments.Segment s=queue.poll(200);
                if(s==null)continue;
                synchronized(this){if(sealed)continue;s.liveStarted=true;}
                try{
                    checking=true;
                    if(engine==null)engine=new SpeechRefiner(context,language,smallModel);
                    WhisperEngine.Decoded candidate=engine.decode(s.pcm,language,true,60000);
                    SpeechSegments.applyCandidate(s,candidate,engine.isHindi());
                }catch(Exception | LinkageError e){
                    s.liveError=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
                    android.util.Log.w("ShivAi","Live speech refinement skipped: "+s.liveError);
                    if(engine==null||s.liveError.contains("timed out"))failed=true;
                }finally{if(s.pcm!=null)s.pcm.delete();s.liveDone=true;checking=false;}
                if(failed)break;
            }
        }catch(Exception | LinkageError e){failed=true;android.util.Log.w("ShivAi","Live refinement unavailable; keeping draft");}
        finally{if(engine!=null)engine.close();queue.seal();}
    }
}
