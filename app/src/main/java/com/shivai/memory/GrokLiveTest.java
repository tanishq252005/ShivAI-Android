package com.shivai.memory;

import android.content.Context;
import android.media.*;
import android.os.SystemClock;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;
import okio.ByteString;
import org.json.*;
import org.vosk.Model;
import org.vosk.Recognizer;

/** Explicit, disposable 60-second test. Neither transcript nor audio is saved.
 * Regular recordings and registered voice profiles never pass through this class. */
final class GrokLiveTest implements Runnable {
    interface Listener { void update(String status,String offline,String online); void finished(String status,String offline,String online); }
    private final Context context; private final String origin,token,language; private final Listener listener;
    private final CountDownLatch ready=new CountDownLatch(1),done=new CountDownLatch(1);
    private final OkHttpClient http=new OkHttpClient.Builder().connectTimeout(10,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).pingInterval(15,TimeUnit.SECONDS).build();
    private volatile WebSocket socket;
    private volatile boolean stop,cancelled,onlineReady,failed,complete;
    private volatile String localText="",cloudText="";
    private volatile long speechStarted,firstLocal=-1,firstCloud=-1,finalLatency=-1,stopAt;
    private final TreeMap<Double,String> finalTurns=new TreeMap<>();
    GrokLiveTest(Context context,String origin,String token,String language,Listener listener){
        this.context=context.getApplicationContext();this.origin=origin;this.token=token;this.language=language;this.listener=listener;
    }
    void stop(){stop=true;ready.countDown();}
    void cancel(){cancelled=true;stop();WebSocket ws=socket;if(ws!=null)ws.cancel();done.countDown();}
    private void update(String status){if(!cancelled)listener.update(status,localText,cloudText);}
    private void fail(){failed=true;onlineReady=false;ready.countDown();done.countDown();}
    private String timings(){
        return "First local text: "+(firstLocal<0?"not received":firstLocal+" ms")+" • First Grok text: "+(firstCloud<0?"not received":firstCloud+" ms")+" • Final Grok result: "+(finalLatency<0?"not received":finalLatency+" ms after stop");
    }
    /** Diarization indexes are session-local labels, not voice identification. */
    static String speakerText(JSONArray words,String fallback){
        if(words==null||words.length()==0)return fallback;
        StringBuilder out=new StringBuilder();Integer last=null;boolean any=false;
        for(int i=0;i<words.length();i++){
            JSONObject w=words.optJSONObject(i);if(w==null)continue;
            String t=w.optString("text","").trim();if(t.isEmpty())continue;
            Integer speaker=w.isNull("speaker")?null:w.optInt("speaker",-1);
            if(speaker!=null&&speaker<0)speaker=null;
            if(speaker!=null)any=true;
            if(i==0||!Objects.equals(last,speaker)){if(out.length()>0)out.append('\n');out.append(speaker==null?"Unlabeled speaker":"Speaker "+(speaker+1)).append(": ");}
            else if(out.length()>0)out.append(' ');
            out.append(t);last=speaker;
        }
        if(!any)return fallback;
        return out.toString();
    }
    private WebSocket connect() throws Exception {
        URL base=CloudReview.endpoint(origin);
        String lang=Models.HI.equals(language)?"hi":"en";
        String url=new URL("https",base.getHost(),base.getPort(),"/v1/grok/live?language="+lang).toString().replaceFirst("^https:","wss:");
        Request req=new Request.Builder().url(url).header("Authorization","Bearer "+token).header("X-ShivAi-Test-Consent","synthetic-only").build();
        return http.newWebSocket(req,new WebSocketListener(){
            @Override public void onMessage(WebSocket ws,String message){
                if(cancelled||message.length()>300000)return;
                try{
                    JSONObject event=new JSONObject(message);String type=event.optString("type");
                    if(type.equals("ready")){onlineReady=true;ready.countDown();return;}
                    if(type.equals("error")){fail();return;}
                    if(type.equals("partial")||type.equals("done")){
                        String t=event.optString("text","").trim();String formatted=speakerText(event.optJSONArray("words"),t);
                        if(firstCloud<0&&!t.isEmpty()&&speechStarted>0)firstCloud=SystemClock.elapsedRealtime()-speechStarted;
                        if(type.equals("done")){
                            cloudText=formatted.isEmpty()?cloudText:formatted;
                            // Some provider final events contain text only; retain labeled finalized turns as a comparison.
                            if(event.optJSONArray("words")==null&&!finalTurns.isEmpty())cloudText=cloudText+"\n\nFinalized speaker turns:\n"+android.text.TextUtils.join("\n",finalTurns.values());
                            complete=true;finalLatency=stopAt>0?Math.max(0,SystemClock.elapsedRealtime()-stopAt):-1;done.countDown();
                        }else{
                            if(event.optBoolean("speechFinal")&&!formatted.isEmpty())finalTurns.put(event.optDouble("start",finalTurns.size()),formatted);
                            String previous=android.text.TextUtils.join("\n",finalTurns.values());
                            cloudText=event.optBoolean("speechFinal")?previous:(previous+(previous.isEmpty()?"":"\n")+formatted);
                        }
                        update("Grok live test • "+timings());
                    }
                }catch(Exception e){fail();}
            }
            @Override public void onFailure(WebSocket ws,Throwable t,Response response){if(!complete)fail();}
            @Override public void onClosed(WebSocket ws,int code,String reason){if(!complete)fail();}
        });
    }
    @Override public void run(){
        Model model=null;Recognizer rec=null;AudioRecord mic=null;String outcome="Test stopped";StringBuilder localFinal=new StringBuilder();
        try{
            update("Preparing offline comparison model…");
            model=new Model(Models.unpack(context,language).getAbsolutePath());rec=new Recognizer(model,16000);
            if(stop)return;
            update("Connecting optional Grok live test…");
            socket=connect();ready.await(12,TimeUnit.SECONDS);
            if(stop)return;
            if(!onlineReady){failed=true;socket.cancel();update("Grok disabled, busy or unavailable. Local comparison only.");}
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new IllegalStateException("16 kHz microphone unavailable");
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,6400));
            if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Microphone unavailable");
            if(stop)return;
            mic.startRecording();if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone unavailable");
            speechStarted=SystemClock.elapsedRealtime();long last=0;int sent=0;byte[] pcm=new byte[3200];
            while(!stop&&SystemClock.elapsedRealtime()-speechStarted<60000&&sent<1920000){
                int n=mic.read(pcm,0,Math.min(pcm.length,1920000-sent));if(n<=0)throw new IllegalStateException("Microphone interrupted");if(stop)break;
                sent+=n;
                if(onlineReady&&!failed){WebSocket ws=socket;if(ws.queueSize()>128000||!ws.send(ByteString.of(pcm,0,n))){fail();ws.cancel();}}
                if(rec.acceptWaveForm(pcm,n)){String t=new JSONObject(rec.getResult()).optString("text").trim();if(!t.isEmpty())localFinal.append(t).append('\n');}
                long now=SystemClock.elapsedRealtime();
                if(now-last>=250){
                    String interim=new JSONObject(rec.getPartialResult()).optString("partial").trim();localText=localFinal.toString()+interim;last=now;
                    if(firstLocal<0&&!localText.trim().isEmpty())firstLocal=now-speechStarted;
                    update((failed?"Offline comparison only":"Listening: "+((now-speechStarted)/1000)+"/60 seconds")+" • "+timings());
                }
            }
            mic.stop();String t=new JSONObject(rec.getFinalResult()).optString("text").trim();if(!t.isEmpty())localFinal.append(t);localText=localFinal.toString().trim();
            stopAt=SystemClock.elapsedRealtime();
            if(!cancelled&&onlineReady&&!failed&&!complete){socket.send("{\"type\":\"audio.done\"}");update("Waiting for final Grok result…");done.await(9,TimeUnit.SECONDS);}
            outcome=(complete?"Comparison complete":"Grok unavailable or incomplete; local result kept on this screen")+"\n"+timings();
        }catch(Exception e){outcome="Test could not finish. Check microphone, backend setup and verified credits. No memory was changed.";}
        finally{
            if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
            if(rec!=null)rec.close();if(model!=null)model.close();
            WebSocket ws=socket;if(ws!=null)ws.cancel();
            http.dispatcher().executorService().shutdown();http.connectionPool().evictAll();
            listener.finished(cancelled?"Test cancelled. Nothing saved.":outcome,cancelled?"":localText,cancelled?"":cloudText);
        }
    }
}

