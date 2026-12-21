#include "../app/src/main/cpp/whisper_decode_config.h"
#include <chrono>
#include <fstream>
#include <iostream>
#include <sstream>
#include <vector>
#include <string>
static void silence_log(enum ggml_log_level,const char*,void*){}
int main(int argc,char** argv){
    if(argc<4){std::cerr<<"Usage: whisper-quality MODEL LANGUAGE PCM...\n";return 2;}
    whisper_log_set(silence_log,nullptr);
    auto cp=whisper_context_default_params();cp.use_gpu=false;
    auto*ctx=whisper_init_from_file_with_params(argv[1],cp);
    if(!ctx)return 3;
    std::string language=argv[2];int status=0;
    for(int i=3;i<argc;++i){
        std::ifstream in(argv[i],std::ios::binary);
        if(!in){status=4;break;}
        std::vector<float> audio;unsigned char pair[2];
        while(in.read((char*)pair,2)){int v=pair[0]|(pair[1]<<8);if(v>=32768)v-=65536;audio.push_back(float(v)/32768.f);}
        if(audio.empty()||audio.size()>30*WHISPER_SAMPLE_RATE){status=5;break;}
        auto params=shivai_decode_params(ctx,(int)audio.size(),language,2);
        auto started=std::chrono::steady_clock::now();
        int code=0;ShivaiDecoded decoded;
        if(shivai_has_signal(audio)){
            code=whisper_full(ctx,params,audio.data(),(int)audio.size());
            if(code==0)decoded=shivai_collect(ctx);
        }
        auto elapsed=std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-started).count();
        std::string text=decoded.text;
        for(char &ch:text)if(ch=='\n'||ch=='\r'||ch=='\t')ch=' ';
        std::cout<<argv[i]<<'\t'<<params.audio_ctx<<'\t'<<elapsed<<'\t'<<code<<'\t'<<decoded.mean<<'\t'<<text<<'\t';
        for(const auto& span:decoded.scores)std::cout<<span.start<<':'<<span.end<<':'<<span.score<<',';
        std::cout<<std::endl;
        if(code!=0)status=6;
    }
    whisper_free(ctx);return status;
}
