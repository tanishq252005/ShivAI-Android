#pragma once
#include <algorithm>
#include <cmath>
#include <vector>
#include <string>
#include <whisper.h>

// Reduced encoder context can materially change the transcript. A local
// benchmark on the pinned base-q5 model showed the 512-frame setting lost
// names/words; 1024 frames restored reference accuracy for most clips.
// Never reduce the context below the complete clip + padding; automatic
// language detection uses the unmodified model context.
inline whisper_full_params shivai_decode_params(whisper_context* ctx,int samples,const std::string& lang,int threads){
    auto p=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads=std::max(1,std::min(threads,4));
    p.language=lang.empty()?"auto":lang.c_str();
    p.translate=false;p.no_context=true;p.no_timestamps=true;
    p.print_progress=false;p.print_realtime=false;p.print_timestamps=false;p.print_special=false;
    p.temperature=0.0f;p.temperature_inc=0.0f;p.max_tokens=128;
    p.greedy.best_of=1;p.no_speech_thold=0.6f;
    if(lang=="en"||lang=="hi"){
        const int frames=(samples+319)/320;
        p.audio_ctx=std::min(whisper_n_audio_ctx(ctx),std::max(1024,((frames+224+63)/64)*64));
    }
    return p;
}


// Silence can make even an offline language model hallucinate a word. Reject
// essentially empty PCM before inference; Silero is the speech/noise gate for
// actual microphone recordings. This deliberately low floor is not VAD.
inline bool shivai_has_signal(const std::vector<float>& audio){
    if(audio.empty())return false;
    double power=0;float peak=0;
    for(float v:audio){power+=double(v)*v;peak=std::max(peak,std::abs(v));}
    return peak>=.002f&&std::sqrt(power/audio.size())>=.0006;
}
struct ShivaiTokenScore {size_t start,end;double score;};
struct ShivaiDecoded {std::string text; double mean=0; std::vector<ShivaiTokenScore> scores;};
inline ShivaiDecoded shivai_collect(whisper_context* ctx){
    ShivaiDecoded result;double sum=0;int tokens=0;
    for(int i=0;i<whisper_full_n_segments(ctx);++i){
        const char* part=whisper_full_get_segment_text(ctx,i);
        if(!result.text.empty())result.text+=' ';
        const size_t base=result.text.size();
        const std::string passage=part?part:"";
        result.text+=passage;
        size_t cursor=0;
        for(int j=0;j<whisper_full_n_tokens(ctx,i);++j){
            auto token=whisper_full_get_token_data(ctx,i,j);
            if(token.id<whisper_token_eot(ctx)&&std::isfinite(token.p)){
                sum+=token.p;tokens++;
                const char* raw=whisper_full_get_token_text(ctx,i,j);
                if(raw&&*raw){
                    const std::string word(raw);
                    const size_t offset=passage.find(word,cursor);
                    if(offset!=std::string::npos){
                        result.scores.push_back({base+offset,base+offset+word.size(),token.p});
                        cursor=offset+word.size();
                    }
                }
            }
        }
    }
    result.mean=tokens?sum/tokens:0;
    // Extremely weak output is not a trustworthy alternative. Retain the
    // existing Vosk draft instead. Token probabilities are not calibrated.
    if(result.mean<.40){result.text.clear();result.scores.clear();}
    return result;
}
