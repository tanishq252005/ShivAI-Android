/** Bounded, opt-in Groq STT comparison. No audio, transcript or credentials stored. */
const MAX_PCM=320000, MIN_PCM=8000; // 0.25–10 seconds at mono 16 kHz PCM16.
export const GROQ_MODEL='whisper-large-v3-turbo';
export function pcmToWav(pcm){
  const h=Buffer.alloc(44);
  h.write('RIFF',0);h.writeUInt32LE(36+pcm.length,4);h.write('WAVEfmt ',8);
  h.writeUInt32LE(16,16);h.writeUInt16LE(1,20);h.writeUInt16LE(1,22);
  h.writeUInt32LE(16000,24);h.writeUInt32LE(32000,28);h.writeUInt16LE(2,32);h.writeUInt16LE(16,34);
  h.write('data',36);h.writeUInt32LE(pcm.length,40);
  return Buffer.concat([h,pcm]);
}
export function createGroqHandler(config,quota,fetcher,json){
  let active=false;const recent=[];
  return async function(req,res){
    let u;try{u=new URL(req.url,'http://localhost');}catch{return json(res,400,{error:'Invalid request'});}
    const language=u.searchParams.get('language')||'auto';
    if(req.method!=='POST')return json(res,405,{error:'POST required'});
    if(!['en','hi','auto'].includes(language)||[...u.searchParams.keys()].some(k=>k!=='language')||u.searchParams.getAll('language').length>1)return json(res,400,{error:'Unsupported language'});
    if(req.headers['x-shivai-test-consent']!=='synthetic-only')return json(res,403,{error:'Explicit fictional audio test consent required'});
    if(!config.enabled)return json(res,503,{error:'Groq disabled. Continue offline.'});
    if(req.headers['content-type']!=='application/octet-stream')return json(res,415,{error:'Raw mono 16 kHz PCM16 required'});
    const length=Number(req.headers['content-length']);
    if(!Number.isInteger(length)||length<MIN_PCM||length>MAX_PCM||length%2)return json(res,400,{error:'Invalid PCM length'});
    if(active)return json(res,429,{error:'Another Groq chunk is processing'});
    active=true;
    try{
      const parts=[];let size=0;
      for await(const part of req){size+=part.length;if(size>length||size>MAX_PCM)return json(res,400,{error:'Audio too large'});parts.push(part);}
      if(size!==length)return json(res,400,{error:'Incomplete audio'});
      const now=Date.now();while(recent.length&&recent[0]<=now-60000)recent.shift();
      // Conservative local rolling cap (the provider may have other account-specific limits).
      if(recent.length>=8||!quota.reserve('groq_stt',config))return json(res,429,{error:'Groq test quota reached. Continue offline.'});
      recent.push(now);
      const form=new FormData();form.append('model',GROQ_MODEL);form.append('response_format','json');form.append('temperature','0');
      if(language!=='auto')form.append('language',language);
      form.append('file',new Blob([pcmToWav(Buffer.concat(parts))],{type:'audio/wav'}),'test.wav');
      const answer=await fetcher('https://api.groq.com/openai/v1/audio/transcriptions',{
        method:'POST',headers:{Authorization:'Bearer '+config.key},body:form,signal:AbortSignal.timeout(15000),redirect:'error'
      });
      if(answer.status===429)return json(res,429,{error:'Provider rate limit. No automatic retry.'});
      if(!answer.ok)return json(res,503,{error:'Groq unavailable. Continue offline.'});
      const out=await answer.json(),text=typeof out.text==='string'?out.text.trim():'';
      if(text.length>12000)return json(res,503,{error:'Unexpected transcription response'});
      return json(res,200,{provider:'groq',model:GROQ_MODEL,text,audioSeconds:length/32000});
    }catch{return json(res,503,{error:'Groq request unavailable. Offline comparison continues.'});}
    finally{active=false;}
  };
}

