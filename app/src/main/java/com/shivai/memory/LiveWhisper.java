package com.shivai.memory;

import android.content.Context;
import java.util.concurrent.*;

/** One reusable inference context; bounded queue never blocks microphone/recognizer work.
 * Unqueued or unfinished segments remain available for optional post-stop refinement. */
final class LiveWhisper {
    private final ArrayBlockingQueue<SpeechSegments.Segment> queue=new ArrayBlockingQueue<>(2);
    private final Thread worker;
    private final Context context;
    private final String language;
    private volatile boolean sealed,failed;
    LiveWhisper(Context ctx,String language){
        context=ctx.getApplicationContext();this.language=language;
        worker=new Thread(this::work,"shivai-live-whisper");worker.setPriority(Thread.NORM_PRIORITY-1);worker.start();
    }
    boolean offer(SpeechSegments.Segment s){return !sealed&&!failed&&s!=null&&s.pcm!=null&&queue.offer(s);}
    void seal(){sealed=true;queue.clear();}
    boolean await(long timeoutMs) throws InterruptedException {worker.join(timeoutMs);return !worker.isAlive();}
    private void work(){
        WhisperEngine engine=null;
        try{
            while(!sealed){
                SpeechSegments.Segment s=queue.poll(200,TimeUnit.MILLISECONDS);
                if(s==null||sealed)continue;
                try{
                    if(engine==null)engine=new WhisperEngine(context);
                    String candidate=engine.decode(s.pcm,SpeechSegments.decodeLanguage(language),true,60000);
                    if(TranscriptPolicy.accept(candidate,s.fastText))s.liveText=candidate;
                    else if(TranscriptPolicy.criticalConflict(candidate,s.fastText))s.reviewText=candidate;
                }catch(Exception | LinkageError e){
                    s.liveError=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
                    android.util.Log.w("ShivAi","Live speech refinement skipped: "+s.liveError);
                    if(engine==null||s.liveError.contains("timed out"))failed=true;
                }finally{s.liveDone=true;}
                if(failed)break;
            }
        }catch(Exception | LinkageError e){failed=true;android.util.Log.w("ShivAi","Live refinement unavailable; keeping draft");}
        finally{if(engine!=null)engine.close();queue.clear();}
    }
}
