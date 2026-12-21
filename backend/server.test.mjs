import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createServer} from './server.mjs';
const TOKEN='test-'+'x'.repeat(48);
test('routes all three providers, denies private/unchecked input, and stops on persistent quotas',async()=>{
 const dir=mkdtempSync(join(tmpdir(),'shivai-'));const calls=[];
 const env={SHIVAI_ACCESS_TOKEN:TOKEN,SHIVAI_QUOTA_FILE:join(dir,'quota.json')};
 for(const p of ['GEMINI','GPT','CLAUDE'])Object.assign(env,{[p+'_ENABLE']:'true',[p+'_API_KEY']:'fake-'+p,[p+'_MODEL']:'test-model',[p+'_CREDIT_ONLY_ACK']:'true',[p+'_DAILY_LIMIT']:'1',[p+'_TOTAL_LIMIT']:'2'});
 const mock=async(url,opts)=>{
   calls.push({url,body:JSON.parse(opts.body),headers:opts.headers});
   const j=url.includes('googleapis')?{candidates:[{content:{parts:[{text:'Corrected excerpt'}]}}]}:url.includes('openai')?{output:[{type:'message',content:[{type:'output_text',text:'Explicit decision'}]}]}:{content:[{type:'text',text:'Short summary'}]};
   return new Response(JSON.stringify(j),{status:200});
 };
 let server;
 const clock=()=>new Date('2026-12-17T00:00:00Z');
 async function start(){server=createServer(env,mock,clock);await new Promise(r=>server.listen(0,'127.0.0.1',r));return 'http://127.0.0.1:'+server.address().port;}
 async function close(){await new Promise(r=>server.close(r));}
 try{
  let base=await start();
  const send=(provider,text='Speaker A: finish the sample prototype by Monday.',confirmed=true,token=TOKEN)=>fetch(base+'/v1/review',{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify({provider,text,nonPersonalConfirmed:confirmed})});
  assert.equal((await send('gemini','sample',true,'wrong')).status,401);
  assert.equal((await send('gemini','person@example.com')).status,400);
  assert.equal((await send('gemini','safe',false)).status,400);
  assert.equal(calls.length,0);
  for(const [p,expected] of [['gemini','Corrected excerpt'],['gpt','Explicit decision'],['claude','Short summary']]){
   const res=await send(p);assert.equal(res.status,200);assert.equal((await res.json()).output,expected);
   assert.equal((await send(p)).status,429);
  }
  assert.equal(calls.length,3);assert.equal(calls[1].body.store,false);
  assert.equal(calls[0].body.generationConfig.maxOutputTokens,512);
  const status=await fetch(base+'/v1/status',{headers:{Authorization:'Bearer '+TOKEN}});
  const s=await status.json();assert.equal(s.providers.gpt.dailyRemaining,0);assert.ok(!JSON.stringify(s).includes('fake-'));
  await close();base=await start();assert.equal((await send('gpt')).status,429);assert.equal(calls.length,3);
 }finally{if(server?.listening)await close();rmSync(dir,{recursive:true,force:true});}
});
test('refuses incomplete billing acknowledgement',()=>{
 assert.throws(()=>createServer({SHIVAI_ACCESS_TOKEN:TOKEN,GPT_ENABLE:'true'}),/credit-only/);
});

