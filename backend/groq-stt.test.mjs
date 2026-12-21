import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createServer} from './server.mjs';
const TOKEN='test-'+'x'.repeat(48);
const headers={Authorization:'Bearer '+TOKEN,'x-shivai-test-consent':'synthetic-only','Content-Type':'application/octet-stream'};
const audio=Buffer.alloc(32000);
const listen=async s=>{await new Promise(r=>s.listen(0,'127.0.0.1',r));return 'http://127.0.0.1:'+s.address().port;};
const close=s=>new Promise(r=>s.close(r));
test('Groq STT is disabled by default, and config requires explicit Free tier acknowledgement',async()=>{
 const dir=mkdtempSync(join(tmpdir(),'groq-'));
 const env={SHIVAI_ACCESS_TOKEN:TOKEN,SHIVAI_QUOTA_FILE:join(dir,'quota.json')};
 assert.throws(()=>createServer({...env,GROQ_STT_ENABLE:'true'}),/free-tier/);
 const s=createServer(env,()=>{throw Error('must not call provider')});
 try{const base=await listen(s);const r=await fetch(base+'/v1/groq/transcribe',{method:'POST',headers,body:audio});assert.equal(r.status,503);}
 finally{await close(s);rmSync(dir,{recursive:true,force:true});}
});
test('validates PCM and attestation, wraps it in WAV, uses real Groq contract, persists quota and never exposes key',async()=>{
 const dir=mkdtempSync(join(tmpdir(),'groq-'));const path=join(dir,'quota.json');
 const env={SHIVAI_ACCESS_TOKEN:TOKEN,SHIVAI_QUOTA_FILE:path,GROQ_STT_ENABLE:'true',GROQ_API_KEY:'mock-key',GROQ_FREE_TIER_ACK:'true',GROQ_STT_DAILY_LIMIT:'2',GROQ_STT_TOTAL_LIMIT:'2'};
 let calls=0;
 const fetcher=async(url,opts)=>{
  calls++;assert.equal(url,'https://api.groq.com/openai/v1/audio/transcriptions');assert.equal(opts.headers.Authorization,'Bearer mock-key');
  assert.equal(opts.body.get('model'),'whisper-large-v3-turbo');assert.equal(opts.body.get('response_format'),'json');
  assert.equal(opts.body.get('language'),calls===1?null:'hi');
  const wav=Buffer.from(await opts.body.get('file').arrayBuffer());assert.equal(wav.subarray(0,4).toString(),'RIFF');
  assert.equal(wav.readUInt32LE(24),16000);assert.equal(wav.readUInt16LE(22),1);assert.equal(wav.readUInt16LE(34),16);
  assert.equal(wav.readUInt32LE(40),audio.length);assert.deepEqual(wav.subarray(44),audio);
  if(calls===2)return new Response('{}',{status:429});
  return new Response(JSON.stringify({text:'The sample prototype is due on Monday.'}),{status:200});
 };
 let s=createServer(env,fetcher);try{
  let base=await listen(s);
  const send=(path='/v1/groq/transcribe',h=headers,b=audio)=>fetch(base+path,{method:'POST',headers:h,body:b});
  assert.equal((await send(undefined,{...headers,Authorization:'Bearer wrong'})).status,401);
  assert.equal((await send(undefined,{...headers,'x-shivai-test-consent':'no'})).status,403);
  assert.equal((await send(undefined,headers,Buffer.alloc(320001))).status,400);
  assert.equal((await send(undefined,headers,Buffer.alloc(7999))).status,400);
  assert.equal((await send('/v1/groq/transcribe?language=xx')).status,400);assert.equal(calls,0);
  let r=await send();assert.equal(r.status,200);const j=await r.json();assert.equal(j.provider,'groq');assert.equal(j.text,'The sample prototype is due on Monday.');assert.equal(j.audioSeconds,1);
  r=await send('/v1/groq/transcribe?language=hi');assert.equal(r.status,429);assert.equal(calls,2);
  assert.equal((await send()).status,429);assert.equal(JSON.parse(readFileSync(path)).groq_stt.total,2);
  const status=await (await fetch(base+'/v1/status',{headers:{Authorization:headers.Authorization}})).json();assert.equal(status.groqStt.dailyRemaining,0);assert.ok(!JSON.stringify(status).includes('mock-key'));
  await close(s);s=createServer(env,fetcher);base=await listen(s);assert.equal((await send()).status,429);assert.equal(calls,2);
 }finally{if(s.listening)await close(s);rmSync(dir,{recursive:true,force:true});}
});

