#include <jni.h>
#include <android/log.h>
#include <whisper.h>
#include <algorithm>
#include <cstdint>
#include <chrono>
#include <atomic>
#include <string>
#include <vector>

namespace {
struct InferenceDeadline {
    std::chrono::steady_clock::time_point expires;
    std::atomic<bool> expired{false};
};
bool should_abort(void* data) {
    auto* deadline=static_cast<InferenceDeadline*>(data);
    if(std::chrono::steady_clock::now()>=deadline->expires){
        deadline->expired.store(true,std::memory_order_relaxed);
        return true;
    }
    return false;
}
void fail(JNIEnv* env, const char* msg) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls) env->ThrowNew(cls, msg);
}
std::string string_arg(JNIEnv* env, jstring value) {
    if (!value) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string s(chars);
    env->ReleaseStringUTFChars(value, chars);
    return s;
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_shivai_memory_WhisperEngine_nativeCreate(JNIEnv* env, jclass, jstring path) {
    auto cp = whisper_context_default_params();
    cp.use_gpu = false;
    const std::string file = string_arg(env, path);
    if (file.empty()) { fail(env, "Missing local Whisper model"); return 0; }
    const auto started=std::chrono::steady_clock::now();
    auto* context = whisper_init_from_file_with_params(file.c_str(), cp);
    if (!context) { fail(env, "Could not load the offline Whisper model"); return 0; }
    __android_log_print(ANDROID_LOG_INFO,"ShivAiWhisper","model_init_ms=%lld",(long long)std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-started).count());
    return reinterpret_cast<jlong>(context);
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_shivai_memory_WhisperEngine_nativeDecode(JNIEnv* env, jclass, jlong ptr,
        jshortArray pcm, jstring language, jint threads, jint timeout_ms) {
    auto* ctx = reinterpret_cast<whisper_context*>(ptr);
    if (!ctx || !pcm) { fail(env, "Whisper engine not initialized"); return nullptr; }
    const jsize n = env->GetArrayLength(pcm);
    if (n <= 0 || n > 30 * WHISPER_SAMPLE_RATE) { fail(env, "Unsupported audio segment size"); return nullptr; }
    std::vector<jshort> shorts(n);
    env->GetShortArrayRegion(pcm, 0, n, shorts.data());
    if (env->ExceptionCheck()) return nullptr;
    std::vector<float> samples(n);
    for (jsize i=0;i<n;++i) samples[i]=static_cast<float>(shorts[i])/32768.0f;
    const std::string lang=string_arg(env,language);
    auto params=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads=std::max(1,std::min(static_cast<int>(threads),4));
    params.language=lang.empty()?"auto":lang.c_str();
    params.translate=false;
    params.no_context=true;
    params.no_timestamps=true;
    params.print_progress=false;
    params.print_realtime=false;
    params.print_timestamps=false;
    params.print_special=false;
    params.temperature=0.0f;
    params.temperature_inc=0.0f;
    params.max_tokens=128;
    params.greedy.best_of=1;
    params.no_speech_thold=0.6f;
    // Encoder context in 20ms frames. Retain the entire clip plus padding.
    // Keep the full context for automatic language detection.
    if(lang=="en"||lang=="hi"){
        const int frames=(n+319)/320;
        params.audio_ctx=std::min(whisper_n_audio_ctx(ctx),std::max(512,((frames+224+63)/64)*64));
    }
    const auto started=std::chrono::steady_clock::now();
    __android_log_print(ANDROID_LOG_INFO,"ShivAiWhisper","decode audio_ms=%d audio_ctx=%d threads=%d",(int)(n/16),params.audio_ctx,params.n_threads);
    InferenceDeadline deadline{std::chrono::steady_clock::now()+std::chrono::milliseconds(std::max(1000,std::min(static_cast<int>(timeout_ms),120000)))};
    params.abort_callback=should_abort;
    params.abort_callback_user_data=&deadline;
    const int code=whisper_full(ctx,params,samples.data(),static_cast<int>(samples.size()));
    __android_log_print(ANDROID_LOG_INFO,"ShivAiWhisper","decode_ms=%lld code=%d expired=%d",(long long)std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-started).count(),code,(int)deadline.expired.load());
    if(deadline.expired.load(std::memory_order_relaxed)){fail(env,"Whisper inference timed out; draft retained");return nullptr;}
    if (code != 0) {
        fail(env, "Whisper failed to decode this audio segment"); return nullptr;
    }
    std::string text;
    const int count=whisper_full_n_segments(ctx);
    for(int i=0;i<count;++i) {
        const char* s=whisper_full_get_segment_text(ctx,i);
        if(s){if(!text.empty())text+=' ';text+=s;}
    }
    auto result=env->NewByteArray(static_cast<jsize>(text.size()));
    if(result&&!text.empty())env->SetByteArrayRegion(result,0,static_cast<jsize>(text.size()),reinterpret_cast<const jbyte*>(text.data()));
    return result;
}
extern "C" JNIEXPORT void JNICALL
Java_com_shivai_memory_WhisperEngine_nativeClose(JNIEnv*, jclass, jlong ptr) {
    if(ptr)whisper_free(reinterpret_cast<whisper_context*>(ptr));
}

