import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {once} from 'node:events';
import WebSocket,{WebSocketServer} from 'ws';
import {createServer} from './server.mjs';
const TOKEN='mock-'+'x'.repeat(48);
const headers={Authorization:'Bearer '+TOKEN,'X-ShivAi-Test-Consent':'synthetic-only'};
const listen=server=>new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
const close=server=>new Promise(resolve=>server.close(resolve));
function rejected(url,headers,status){
 return new Promise((resolve,reject)=>{const ws=new WebSocket(url,{headers});ws.on('unexpected-response',(_,res)=>{res.resume();try{assert.equal(res.statusCode,status);resolve();}catch(e){reject(e);}});ws.on('open',()=>{ws.terminate();reject(Error('Unexpected successful connection'));});ws.on('error',()=>{});});
}
test('Grok is disabled by default; requires a separate credit acknowledgement',async()=>{
 assert.throws(()=>createServer({SHIVAI_ACCESS_TOKEN:TOKEN,GROK_LIVE_ENABLE:'true'}),/credit-only/);
 const dir=mkdtempSync(join(tmpdir(),'grok-disabled-'));const s=createServer({SHIVAI_ACCESS_TOKEN:TOKEN,SHIVAI_QUOTA_FILE:join(dir,'q.json')},()=>{throw Error('Never call provider');},null,()=>{throw Error('Never connect');});
 try{await listen(s);await rejected('ws://127.0.0.1:'+s.address().port+'/v1/grok/live',headers,503);}
 finally{await close(s);rmSync(dir,{recursive:true,force:true});}
});
test('authenticated streaming, consent, speaker labels, final result and persistent session cap',async()=>{
 const dir=mkdtempSync(join(tmpdir(),'grok-live-'));const path=join(dir,'q.json');
 const env={SHIVAI_ACCESS_TOKEN:TOKEN,SHIVAI_QUOTA_FILE:path,GROK_LIVE_ENABLE:'true',GROK_API_KEY:'mock-only',GROK_CREDIT_ONLY_ACK:'true',GROK_LIVE_DAILY_LIMIT:'1',GROK_LIVE_TOTAL_LIMIT:'1'};
 const cloud=new WebSocketServer({port:0,host:'127.0.0.1'});await once(cloud,'listening');
 let calls=0,frames=0,finalized=false;
 cloud.on('connection',ws=>{
   ws.send(JSON.stringify({type:'transcript.created'}));
   ws.on('message',(data,binary)=>{
     if(binary){frames++;assert.equal(data.length,3200);ws.send(JSON.stringify({type:'transcript.partial',text:'Sample test',start:0,is_final:true,speech_final:true,words:[{text:'Sample',speaker:0,start:0},{text:'test',speaker:1,start:.3}]}));}
     else if(JSON.parse(data.toString()).type==='audio.done'){finalized=true;ws.send(JSON.stringify({type:'transcript.done',text:'Sample test',duration:.1,words:[{text:'Sample',speaker:0},{text:'test',speaker:1}]}));}
   });
 });
 const connect=(url,opts)=>{calls++;const p=new URL(url);assert.equal(p.hostname,'api.grok.com');assert.equal(p.searchParams.get('diarize'),'true');assert.equal(p.searchParams.get('sample_rate'),'16000');assert.equal(opts.headers.Authorization,'Bearer mock-only');return new WebSocket('ws://127.0.0.1:'+cloud.address().port);};
 let s=createServer(env,fetch,undefined,connect);
 try{
  await listen(s);let endpoint='ws://127.0.0.1:'+s.address().port+'/v1/grok/live?language=en';
  await rejected(endpoint,{...headers,Authorization:'Bearer wrong'},401);
  await rejected(endpoint,{Authorization:headers.Authorization},403);
  await rejected(endpoint+'&language_bad=x',headers,400);
  assert.equal(calls,0);
  const client=new WebSocket(endpoint,{headers});const events=[];
  await new Promise((resolve,reject)=>{
   client.on('error',reject);client.on('message',raw=>{
    try{const e=JSON.parse(raw);events.push(e);
      if(e.type==='ready'){assert.equal(e.maxSeconds,60);client.send(Buffer.alloc(3200));}
      if(e.type==='partial'){assert.equal(e.words[1].speaker,1);client.send(JSON.stringify({type:'audio.done'}));}
      if(e.type==='done'){assert.equal(e.text,'Sample test');resolve();}
    }catch(err){reject(err);}
   });
  });
  await once(client,'close');
  assert.equal(calls,1);assert.equal(frames,1);assert.equal(finalized,true);
  assert.deepEqual(events.map(x=>x.type),['ready','partial','done']);
  assert.equal(JSON.parse(readFileSync(path,'utf8')).grok_live.total,1);
  await rejected(endpoint,headers,429);
  await close(s);s=createServer(env,fetch,undefined,connect);await listen(s);
  endpoint='ws://127.0.0.1:'+s.address().port+'/v1/grok/live';await rejected(endpoint,headers,429);assert.equal(calls,1);
 }finally{if(s.listening)await close(s);for(const ws of cloud.clients)ws.terminate();await close(cloud);rmSync(dir,{recursive:true,force:true});}
});

