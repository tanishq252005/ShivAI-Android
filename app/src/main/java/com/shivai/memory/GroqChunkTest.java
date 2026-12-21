package com.shivai.memory;

import android.content.Context;
import android.media.*;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.json.*;
import org.vosk.Model;
import org.vosk.Recognizer;

/** Explicit test only. Vosk and Groq receive the same PCM in memory.
 * Groq is file-based: 10-second chunks arrive while recording, not true streaming.
 * No registered voices, stored recordings or saved memories are read or modified. */
final class GroqChunkTest implements Runnable {
    private static final int CHUNK=320000, MAX=1920000, MIN=8000;
    private final Context context;
    private final String origin,token,localLanguage,cloudLanguage;
    private final GrokLiveTest.Listener listener;
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private final StringBuilder remoteDraft=new StringBuilder();
    private volatile boolean stop,cancelled,cloudFailed,finished;
    private volatile HttpURLConnection active;
    private volatile String localText="",cloudText="";
    private volatile long startAt,firstLocal=-1,firstCloud=-1,lastRequest=-1,finalLag=-1;
    private volatile int completedChunks=0,sentChunks=0;
    GroqChunkTest(Context context,String origin,String token,String localLanguage,String cloudLanguage,GrokLiveTest.Listener listener){
        this.context=context.getApplicationContext();this.origin=origin;this.token=token;this.localLanguage=localLanguage;this.cloudLanguage=cloudLanguage;this.listener=listener;
    }
    void stop(){stop=true;}
    void cancel(){cancelled=true;stop=true;HttpURLConnection c=active;if(c!=null)c.disconnect();network.shutdownNow();}
    private void update(String state){if(!cancelled&&!finished)listener.update(state,localText,cloudText);}
    private String metrics(){return "First local text: "+(firstLocal<0?"not received":firstLocal+" ms")+" • First Groq text: "+(firstCloud<0?"not received":firstCloud+" ms")+" • Last chunk request: "+(lastRequest<0?"not received":lastRequest+" ms")+" • Chunks: "+completedChunks+"/"+sentChunks;}
    private String request(byte[] pcm)throws Exception{
        URL base=CloudReview.endpoint(origin);
        URL endpoint=new URI("https",null,base.getHost(),base.getPort(),"/v1/groq/transcribe","language="+cloudLanguage,null).toURL();
        HttpURLConnection c=(HttpURLConnection)endpoint.openConnection();active=c;
        try{
            if(cancelled)throw new IOException("Cancelled");
            c.setRequestMethod("POST");c.setConnectTimeout(6000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setDoOutput(true);
            c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","application/octet-stream");
            c.setRequestProperty("X-ShivAi-Test-Consent","synthetic-only");c.setFixedLengthStreamingMode(pcm.length);
            try(OutputStream out=c.getOutputStream()){if(cancelled)throw new IOException("Cancelled");out.write(pcm);}
            int status=c.getResponseCode();
            if(status!=200)throw new IOException(status==429?"Groq limit reached":"Groq unavailable");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>64000)throw new IOException("Unexpected response");bytes.write(b,0,n);}}
            JSONObject result=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
            if(!"groq".equals(result.optString("provider"))||!"whisper-large-v3-turbo".equals(result.optString("model")))throw new IOException("Unexpected response");
            return result.optString("text","").trim();
        }finally{c.disconnect();active=null;}
    }
    private void enqueue(byte[] pcm){
        if(pcm.length<MIN||cancelled||cloudFailed)return;
        sentChunks++;
        try{network.execute(()->{
            if(cancelled||cloudFailed)return;
            long before=SystemClock.elapsedRealtime();
            try{
                String transcript=request(pcm);
                if(cancelled||finished)return;
                lastRequest=SystemClock.elapsedRealtime()-before;completedChunks++;
                if(!transcript.isEmpty()){
                    if(firstCloud<0)firstCloud=SystemClock.elapsedRealtime()-startAt;
                    if(remoteDraft.length()>0)remoteDraft.append('\n');remoteDraft.append(transcript);
                    cloudText=remoteDraft.toString();
                }
                update("Groq chunk received • "+metrics());
            }catch(Exception e){cloudFailed=true;update("Groq unavailable or quota reached. No retries. Offline comparison continues. • "+metrics());}
        });}catch(RejectedExecutionException ignored){}
    }
    @Override public void run(){
        Model model=null;Recognizer rec=null;AudioRecord mic=null;
        String outcome="Test stopped";StringBuilder offline=new StringBuilder();
        ByteArrayOutputStream buffer=new ByteArrayOutputStream(CHUNK);
        try{
            update("Preparing local comparison model…");model=new Model(Models.unpack(context,localLanguage).getAbsolutePath());rec=new Recognizer(model,16000);
            if(stop)return;
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new IOException("16 kHz microphone unavailable");
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,6400));
            if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone unavailable");
            if(stop)return;
            mic.startRecording();if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Microphone unavailable");
            startAt=SystemClock.elapsedRealtime();long last=0;int bytes=0;byte[] pcm=new byte[3200];
            while(!stop&&SystemClock.elapsedRealtime()-startAt<60000&&bytes<MAX){
                int n=mic.read(pcm,0,Math.min(pcm.length,MAX-bytes));if(n<=0)throw new IOException("Microphone interrupted");
                if(stop)break;bytes+=n;
                if(!cloudFailed){
                    int offset=0;while(offset<n){int count=Math.min(n-offset,CHUNK-buffer.size());buffer.write(pcm,offset,count);offset+=count;if(buffer.size()==CHUNK){enqueue(buffer.toByteArray());buffer.reset();}}
                }else buffer.reset();
                if(rec.acceptWaveForm(pcm,n)){String t=new JSONObject(rec.getResult()).optString("text").trim();if(!t.isEmpty())offline.append(t).append('\n');}
                long now=SystemClock.elapsedRealtime();
                if(now-last>=250){localText=offline.toString()+new JSONObject(rec.getPartialResult()).optString("partial").trim();last=now;
                    if(firstLocal<0&&!localText.trim().isEmpty())firstLocal=now-startAt;
                    update((cloudFailed?"Offline comparison only":"Recording "+((now-startAt)/1000)+"/60 s • Groq sends 10 s chunks")+" • "+metrics());
                }
            }
            mic.stop();mic.release();mic=null;
            long stopAt=SystemClock.elapsedRealtime();
            String t=new JSONObject(rec.getFinalResult()).optString("text").trim();if(!t.isEmpty())offline.append(t);localText=offline.toString().trim();
            if(!cancelled&&buffer.size()>=MIN&&!cloudFailed)enqueue(buffer.toByteArray());buffer.reset();
            network.shutdown();
            if(!cancelled){
                update("Finishing queued Groq chunks… • "+metrics());
                if(!network.awaitTermination(24,TimeUnit.SECONDS)){cloudFailed=true;HttpURLConnection c=active;if(c!=null)c.disconnect();network.shutdownNow();}
                finalLag=SystemClock.elapsedRealtime()-stopAt;
            }
            outcome=(cloudFailed?"Groq unavailable or incomplete; local draft kept":"Comparison complete")+"\n"+metrics()+" • Finalization: "+Math.max(0,finalLag)+" ms after stop";
        }catch(Exception e){outcome="Test interrupted. Check microphone permission and backend setup. No memory was modified.";}
        finally{
            finished=true;buffer.reset();
            if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
            if(rec!=null)rec.close();if(model!=null)model.close();
            HttpURLConnection c=active;if(c!=null)c.disconnect();network.shutdownNow();
            listener.finished(cancelled?"Test cancelled. Nothing saved.":outcome,cancelled?"":localText,cancelled?"":cloudText);
        }
    }
}

