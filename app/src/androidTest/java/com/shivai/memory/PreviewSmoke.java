package com.shivai.memory;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;
import org.json.JSONObject;
import java.util.Arrays;

/** Runs only in the CI test APK against a freshly installed preview. */
public final class PreviewSmoke extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    private void require(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context ctx = getTargetContext();
            try (Store store = new Store(ctx)) {
                long memory = store.save("en-in", "vosk", Arrays.asList(
                    new Store.Line(0, 0, "We will meet Monday", "Unknown speaker", "Riya", "high"),
                    new Store.Line(0, 3, "Send the report", "Unknown speaker", "Riya", "high")));
                require(store.lines(memory).size() == 2, "memory insert");
                store.confirmMatches(memory, "Riya");
                require("Riya".equals(store.lines(memory).get(1).name), "group confirmation");
                Store.Line line = store.lines(memory).get(0);
                store.correct(line, "We will meet Tuesday", "Riya", false);
                require("We will meet Tuesday".equals(store.lines(memory).get(0).text), "corrected passage");
                require(!store.memories("Tuesday").isEmpty(), "search corrected passage");
                store.deleteMemory(memory);
                require(store.lines(memory).isEmpty(), "delete conversation");
                double[] a=new double[512],b=new double[512];a[0]=1;b[1]=1;
                long p1=store.savePerson("Same name",a),p2=store.savePerson("Same name",b);
                require(p1!=p2,"same-name profiles are distinct");
                store.savePerson("Same name",p1,a);
                for(Store.Person person:store.people())if(person.id==p1||person.id==p2)
                    require(person.samples.size()==(person.id==p1?2:1),"sample added only to selected profile");
                byte[] key=ProfileTransfer.newKey();
                byte[] file=ProfileTransfer.seal("Same name",Arrays.asList(a,b),key);
                ProfileTransfer.Profile imported=ProfileTransfer.open(file,key);
                long shared=store.importProfile(imported);
                require(shared!=p1&&shared!=p2,"shared profile creates a distinct ID");
                boolean found=false;
                for(Store.Person person:store.people())if(person.id==shared){
                    found=true;
                    require("shared".equals(person.source)&&person.samples.size()==2,"shared profile provenance and samples");
                    require(SpeakerMath.cosine(person.samples.get(0),a)>.999,"imported voice vector");
                }
                require(found,"shared profile is readable");
                store.deletePerson(shared);
                Arrays.fill(key,(byte)0);
                store.deletePerson(p1);store.deletePerson(p2);
                Store.Line first=new Store.Line(0,0,"We will meet Monday","Unknown speaker","Same name","high");first.segment=0;first.key="person:1";
                Store.Line second=new Store.Line(0,1,"The report is ready","Unknown speaker","Same name","high");second.segment=1;second.key="person:2";
                long draft=store.saveWithState("en-in","vosk",Arrays.asList(first,second),"recording");
                store.recoverInterrupted();
                require(store.memories("").stream().anyMatch(m->m.id==draft&&"interrupted".equals(m.state)),"interrupted session recovered");
                store.confirmMatches(draft,"Same name","person:1");
                require("Unknown speaker".equals(store.lines(draft).get(1).name),"group confirmation uses profile key");
                store.correct(store.lines(draft).get(0),"We will meet Tuesday","Same name",false);
                Store.Line corrected1=new Store.Line(0,0,"We will meet Friday","Unknown speaker",null,null);corrected1.segment=0;
                Store.Line corrected2=new Store.Line(0,1,"The report is now ready","Unknown speaker",null,null);corrected2.segment=1;corrected2.reviewText="The report is not ready";
                require(store.applyRefinement(draft,"mixed",Arrays.asList(corrected1,corrected2)),"refinement in-place");
                require(store.lines(draft).size()==2,"no duplicate conversation passages");
                require("We will meet Tuesday".equals(store.lines(draft).get(0).text),"manual edit not overwritten");
                require("The report is ready".equals(store.lines(draft).get(1).originalText),"original text retained");
                require("The report is not ready".equals(store.lines(draft).get(1).reviewText),"alternative retained");
                store.deleteMemory(draft);
                require(!store.applyRefinement(draft,"whisper",Arrays.asList(corrected1)),"deleted memory not recreated");

            }
            byte[] silence = new byte[64000];
            byte[] sample;
            try (InputStream in = getContext().getAssets().open("english-fixture.pcm");
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                sample = out.toByteArray();
            }
            require(sample.length > 32000, "English speech fixture");
            for (String language : new String[]{"en-in", "hi-in"}) {
                Model model = new Model(Models.unpack(ctx, language).getAbsolutePath());
                try {
                    Recognizer recognizer = new Recognizer(model, 16000f);
                    try {
                        recognizer.acceptWaveForm(silence, silence.length);
                        require(recognizer.getFinalResult() != null, "Vosk result for "+language);
                        if ("en-in".equals(language)) {
                            recognizer.reset();
                            StringBuilder utterances = new StringBuilder();
                            for (int start=0; start<sample.length; start+=3200) {
                                byte[] chunk = Arrays.copyOfRange(sample,start,Math.min(sample.length,start+3200));
                                if (recognizer.acceptWaveForm(chunk,chunk.length))
                                    utterances.append(new JSONObject(recognizer.getResult()).optString("text")).append(" ");
                            }
                            utterances.append(new JSONObject(recognizer.getFinalResult()).optString("text"));
                            String recognized = utterances.toString().toLowerCase(Locale.ROOT);
                            Log.i("ShivAiSmoke","Vosk synthetic fixture: "+recognized);
                            require(recognized.contains("report") || recognized.contains("monday"), "Vosk English speech fixture keywords: "+recognized);
                        }
                    } finally { recognizer.close(); }
                } finally { model.close(); }
            }
            try (LocalVoice voice = new LocalVoice(ctx, true)) {
                require(voice.vadReady(), "Silero initialization");
                require(voice.speakerReady(), "CAM++ initialization");
                voice.append(silence, silence.length);
                LocalVoice.Features features = voice.finish();
                require(features.vadAvailable && features.vector == null, "silence has no speaker");
                voice.append(sample, sample.length);
                LocalVoice.Features speech = voice.finish();
                require(speech.vadAvailable && speech.speechSamples >= 16000, "Silero speech detected");
                require(speech.vector != null && speech.vector.length == 512, "CAM++ speech embedding");
            }
            File pcm = new File(ctx.getCacheDir(), "smoke-silence.pcm");
            try {
                try (FileOutputStream out = new FileOutputStream(pcm)) { out.write(sample); }
                SpeechSegments.Segment clip=new SpeechSegments.Segment(pcm,0,"",null,0,0,0,0);
                LiveWhisper live=new LiveWhisper(ctx,Models.EN);
                try{
                    live.offer(clip);
                    long until=android.os.SystemClock.elapsedRealtime()+120000;
                    while(clip.liveText==null&&android.os.SystemClock.elapsedRealtime()<until)android.os.SystemClock.sleep(100);
                    String recognized=clip.liveText==null?"":clip.liveText.toLowerCase(Locale.ROOT);
                    Log.i("ShivAiSmoke","Live Whisper synthetic fixture: "+recognized);
                    require(recognized.contains("report") || recognized.contains("monday"),"Live Whisper worker synthetic fixture keywords: "+recognized);
                }finally{live.seal();live.await();}
            } finally { pcm.delete(); }
            result.putString("stream", "\nSHIVAI_SMOKE_PASS: database and recovery, same-name profiles, encrypted profile import, edit preservation, both Vosk models, English speech fixture, Silero, CAM++, live Whisper JNI\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            Log.e("ShivAiSmoke", "Smoke test failed", failure);
            result.putString("stream", "\nSHIVAI_SMOKE_FAIL: " + Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}

