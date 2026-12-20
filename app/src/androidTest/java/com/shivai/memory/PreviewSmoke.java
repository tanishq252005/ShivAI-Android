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
                try (WhisperEngine whisper = new WhisperEngine(ctx)) {
                    String recognized = whisper.decode(pcm, "en").toLowerCase(Locale.ROOT);
                    Log.i("ShivAiSmoke","Whisper synthetic fixture: "+recognized);
                    require(recognized.contains("report") || recognized.contains("monday"), "Whisper English speech fixture keywords: "+recognized);
                }
            } finally { pcm.delete(); }
            result.putString("stream", "\nSHIVAI_SMOKE_PASS: database, both Vosk models, English speech fixture, Silero, CAM++, Whisper JNI\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            Log.e("ShivAiSmoke", "Smoke test failed", failure);
            result.putString("stream", "\nSHIVAI_SMOKE_FAIL: " + Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
