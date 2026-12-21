package com.shivai.memory;

import android.annotation.TargetApi;
import android.media.*;
import java.util.List;

/** Android 10+ feeds silence to an app when a call or another recorder takes the
 * microphone. Report that instead of presenting the gap as a quiet room.
 * Load this class only when SDK_INT is at least 29. */
@TargetApi(29)
final class MicMonitor extends AudioManager.AudioRecordingCallback implements AutoCloseable {
    interface Listener{void changed(boolean silenced);}
    private final AudioRecord mic;private final Listener listener;
    private volatile boolean silenced,everSilenced;
    MicMonitor(AudioRecord mic,Listener listener){
        this.mic=mic;this.listener=listener;mic.registerAudioRecordingCallback(Runnable::run,this);
    }
    boolean everSilenced(){return everSilenced;}
    @Override public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs){
        boolean now=false;
        for(AudioRecordingConfiguration c:configs)
            if(c.getClientAudioSessionId()==mic.getAudioSessionId()&&c.isClientSilenced())now=true;
        if(now)everSilenced=true;
        if(now!=silenced){silenced=now;listener.changed(now);}
    }
    @Override public void close(){try{mic.unregisterAudioRecordingCallback(this);}catch(RuntimeException ignored){}}
}
