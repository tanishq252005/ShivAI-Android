package com.shivai.memory;

import android.app.*;
import android.content.*;
import android.os.*;

/** Keeps a recording the user started alive while the phone is locked or another
 * app is open. Always visible as a notification with Stop. It holds no audio and
 * never starts a recording: MainActivity owns capture, consent and storage. */
public final class RecordingService extends Service {
    private static final String CHANNEL="recording",STOP="com.shivai.memory.STOP_RECORDING";
    private static final int ID=41;
    private static volatile boolean active,checking;
    private static Runnable onStop,onReady;
    private static RecordingService running;
    static boolean active(){return active;}
    /** Call on the main thread while the activity is visible. startService (not
     * startForegroundService) cannot crash if the user stops immediately. */
    static void start(Context context,Runnable ready,Runnable stop){start(context,ready,stop,false);}
    /** checkingOnly: no recording, just finishing the check of one that already stopped. */
    static void start(Context context,Runnable ready,Runnable stop,boolean checkingOnly){
        checking=checkingOnly;onReady=ready;onStop=stop;
        try{context.startService(new Intent(context,RecordingService.class));}
        catch(RuntimeException e){android.util.Log.w("ShivAi","Background recording unavailable; keep the app open");}
    }
    static void stop(Context context){
        active=false;onReady=null;onStop=null;
        try{context.stopService(new Intent(context,RecordingService.class));}catch(RuntimeException ignored){}
    }
    /** The microphone is off, but speech is still being checked. Say so. */
    static void finishing(){
        RecordingService service=running;if(service==null||!active)return;
        try{((NotificationManager)service.getSystemService(NOTIFICATION_SERVICE)).notify(ID,service.notification(true));}catch(RuntimeException ignored){}
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&STOP.equals(intent.getAction())){
            Runnable action=onStop;if(action!=null)action.run();else stopSelf();
            return START_NOT_STICKY;
        }
        if(onStop==null){stopSelf();return START_NOT_STICKY;}
        try{
            startForeground(ID,notification(checking));running=this;active=true;
            Runnable ready=onReady;if(ready!=null)ready.run();
        }catch(RuntimeException e){
            // Recording continues, but only while the app stays open.
            android.util.Log.w("ShivAi","Background recording was not allowed by Android");stopSelf();
        }
        return START_NOT_STICKY;
    }
    private Notification notification(boolean finishing){
        Notification.Builder builder;
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Recording",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shown while ShivAi is recording");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
            builder=new Notification.Builder(this,CHANNEL);
        }else builder=new Notification.Builder(this);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,RecordingService.class).setAction(STOP),flags);
        builder.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle(finishing?"ShivAi is checking the transcript":"ShivAi is recording")
            .setContentText(finishing?"Recording has stopped. Tap to open.":"Audio stays on this phone. Tap to open.").setContentIntent(open).setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PUBLIC);
        if(!finishing)builder.addAction(new Notification.Action.Builder(null,"Stop recording",stop).build());
        return builder.build();
    }
    @Override public void onTaskRemoved(Intent root){
        Runnable action=onStop;if(action!=null)action.run();
        super.onTaskRemoved(root);
    }
    @Override public void onDestroy(){active=false;if(running==this)running=null;super.onDestroy();}
}
