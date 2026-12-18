/** Interactive local-only setup for a test backend. No provider requests are made. */
import {readFileSync, writeFileSync, existsSync, renameSync} from 'node:fs';
import {join, dirname} from 'node:path';
import {fileURLToPath} from 'node:url';
import {randomBytes} from 'node:crypto';
import {parseEnv} from 'node:util';
import {createInterface} from 'node:readline/promises';
import {Writable} from 'node:stream';

const base=dirname(fileURLToPath(import.meta.url));
const file=join(base,'.env');
const example=join(base,'.env.example');
const original=existsSync(file)?parseEnv(readFileSync(file,'utf8')):{};
const cfg={...parseEnv(readFileSync(example,'utf8')),...original};
if(process.argv.includes('--show-app-token')){
  if(!original.SHIVAI_ACCESS_TOKEN)throw new Error('Run node setup.mjs first.');
  console.log('Private app access token — enter it in ShivAi Settings; do not share it:\n'+original.SHIVAI_ACCESS_TOKEN);
  process.exit(0);
}
if(!process.stdin.isTTY)throw new Error('Run in an interactive terminal. Do not pass provider keys as command-line arguments.');
let hidden=false;
const output=new Writable({write(chunk,enc,cb){if(!hidden)process.stdout.write(chunk);cb();}});
const rl=createInterface({input:process.stdin,output,terminal:true,historySize:0});
rl.on('SIGINT',()=>{rl.close();process.stdout.write('\nSetup cancelled.\n');process.exit(130);});
const yes=async q=>(await rl.question(q+' [y/N] ')).trim().toLowerCase()==='y';
const visible=async q=>(await rl.question(q)).trim();
const secret=async q=>{
  process.stdout.write(q);hidden=true;
  try{return (await rl.question('')).trim();}
  finally{hidden=false;process.stdout.write('\n');}
};
try{
  console.log('ShivAi optional cloud review — local test configuration');
  console.log('Never enter secrets in chat, screenshots, Git or the Android APK.');
  console.log('Enable only verified no-charge allowances or existing grants. Do not attach paid funding or enable auto-recharge.');
  cfg.SHIVAI_ACCESS_TOKEN=cfg.SHIVAI_ACCESS_TOKEN||randomBytes(32).toString('hex');
  if(cfg.SHIVAI_ACCESS_TOKEN.length<32)throw new Error('Existing app access token is too short. Fix private .env manually.');
  cfg.HOST='127.0.0.1';cfg.PORT='8787';
  for(const [prefix,label] of [['GEMINI','Gemini'],['GPT','GPT'],['CLAUDE','Claude']]){
    const enabled=cfg[prefix+'_ENABLE']==='true';
    console.log('\n'+label+': '+(enabled?'already configured':'disabled'));
    if(enabled&&!await yes('Reconfigure '+label+'?'))continue;
    if(!await yes('Enable '+label+' using your verified no-charge API allowance?')){
      if(enabled){cfg[prefix+'_ENABLE']='false';cfg[prefix+'_CREDIT_ONLY_ACK']='false';}
      continue;
    }
    if(!await yes('I checked eligible model access and no paid funding / automatic recharge is available'))continue;
    let model=await visible('Eligible model ID from the provider console: ');
    if(!/^[a-zA-Z0-9._-]{1,120}$/.test(model)){console.log('Invalid or missing model ID; existing configuration left unchanged.');continue;}
    let key=await secret('API key (input hidden): ');
    if(!/^[A-Za-z0-9_.-]{12,1024}$/.test(key)){console.log('Invalid key format; existing configuration left unchanged.');continue;}
    cfg[prefix+'_MODEL']=model;cfg[prefix+'_API_KEY']=key;cfg[prefix+'_ENABLE']='true';cfg[prefix+'_CREDIT_ONLY_ACK']='true';
    // Defaults are conservative local attempt limits; preserve any existing limits.
    cfg[prefix+'_DAILY_LIMIT']=cfg[prefix+'_DAILY_LIMIT']||'3';
    cfg[prefix+'_TOTAL_LIMIT']=cfg[prefix+'_TOTAL_LIMIT']||'10';
    console.log(label+' configured (not live-verified).');
  }
  console.log('\nGrok live test: '+(cfg.GROK_LIVE_ENABLE==='true'?'configured':'disabled'));
  if(await yes('Configure Grok live test using verified no-charge API credits?')){
    if(await yes('I verified an eligible Grok speech grant and disabled paid billing / recharge')){
      const key=await secret('Grok API key (input hidden): ');
      if(/^[A-Za-z0-9_.-]{12,1024}$/.test(key)){
        cfg.GROK_API_KEY=key;cfg.GROK_CREDIT_ONLY_ACK='true';cfg.GROK_LIVE_ENABLE='true';
        console.log('Grok live configured (not live-verified).');
      }else console.log('Invalid key, previous settings unchanged.');
    }
  }else if(cfg.GROK_LIVE_ENABLE==='true'&&await yes('Disable the Grok live test?')){
    cfg.GROK_LIVE_ENABLE='false';cfg.GROK_CREDIT_ONLY_ACK='false';
  }
  console.log('\nGroq Whisper (not Grok): '+(cfg.GROQ_STT_ENABLE==='true'?'configured':'disabled'));
  if(await yes('Configure Groq transcription on your verified Free organization tier?')){
    if(await yes('I verified this organization has no paid plan / billing and Whisper STT is available')){
      const key=await secret('Groq API key (input hidden): ');
      if(/^[A-Za-z0-9_.-]{12,1024}$/.test(key)){
        cfg.GROQ_API_KEY=key;cfg.GROQ_FREE_TIER_ACK='true';cfg.GROQ_STT_ENABLE='true';
        console.log('Groq configured (not live-verified).');
      }else console.log('Invalid key, previous settings unchanged.');
    }
  }else if(cfg.GROQ_STT_ENABLE==='true'&&await yes('Disable Groq transcription?')){
    cfg.GROQ_STT_ENABLE='false';cfg.GROQ_FREE_TIER_ACK='false';
  }
  const content=Object.entries(cfg).map(([k,v])=>{
    if(!/^[A-Z0-9_]+$/.test(k)||/[\r\n"'#]/.test(v))throw new Error('Unsupported .env entry; no file overwritten.');
    return k+'="'+v+'"';
  }).join('\n')+'\n';
  const tmp=file+'.partial';
  writeFileSync(tmp,content,{mode:0o600,flag:'wx'});
  renameSync(tmp,file);
  console.log('\nPrivate settings saved to backend/.env. No live AI requests made.');
  console.log('From backend: node --env-file=.env server.mjs');
  console.log('In another terminal: cloudflared tunnel --url http://127.0.0.1:8787');
  console.log('In another terminal from backend: node setup.mjs --show-app-token (copy privately into the app).');
}finally{rl.close();}
