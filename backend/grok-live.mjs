/** Opt-in live evaluation relay. Never persists audio, names, transcripts or keys. */
import WebSocket,{WebSocketServer} from 'ws';
const MAX_SECONDS=60, MAX_BYTES=MAX_SECONDS*32000, MAX_FRAME=6400;
const doneMessage=JSON.stringify({type:'audio.done'});
export function attachGrokLive(server,{config,quota,authenticate,connect=(url,options)=>new WebSocket(url,options)}) {
  const wsServer=new WebSocketServer({noServer:true,maxPayload:MAX_FRAME,perMessageDeflate:false});
  let busy=false;
  function reject(socket,status){socket.end('HTTP/1.1 '+status+'\r\nConnection: close\r\nContent-Length: 0\r\n\r\n');}
  server.on('upgrade',(req,socket,head)=>{
    let url;try{url=new URL(req.url,'http://localhost');}catch{return reject(socket,'400 Bad Request');}
    if(url.pathname!=='/v1/grok/live')return reject(socket,'404 Not Found');
    if(!authenticate(req.headers.authorization))return reject(socket,'401 Unauthorized');
    if(req.headers['x-shivai-test-consent']!=='synthetic-only')return reject(socket,'403 Forbidden');
    const lang=url.searchParams.get('language')||'en';
    if(!['en','hi','auto'].includes(lang)||[...url.searchParams.keys()].some(k=>k!=='language'))return reject(socket,'400 Bad Request');
    if(String(req.headers.upgrade||'').toLowerCase()!=='websocket'||req.headers['sec-websocket-version']!=='13'||!/^[+/A-Za-z0-9]{22}==$/.test(req.headers['sec-websocket-key']||''))return reject(socket,'400 Bad Request');
    if(!config.enabled)return reject(socket,'503 Service Unavailable');
    if(busy)return reject(socket,'429 Too Many Requests');
    // A failed connection still consumes a test attempt. No automatic reconnection.
    try{if(!quota.reserve('grok_live',config))return reject(socket,'429 Too Many Requests');}catch{return reject(socket,'503 Service Unavailable');}
    wsServer.handleUpgrade(req,socket,head,client=>{
      busy=true;
      const qs=new URLSearchParams({model:'grok-voice-transcribe-2.0',sample_rate:'16000',encoding:'pcm',interim_results:'true',diarize:'true'});
      if(lang!=='auto')qs.set('language',lang);
      let upstream,ready=false,finished=false,closed=false,bytes=0,start=0;
      let timer,flushTimer;
      const send=data=>{if(client.readyState===WebSocket.OPEN)client.send(JSON.stringify(data));};
      const cleanup=()=>{if(closed)return;closed=true;busy=false;clearTimeout(timer);clearTimeout(flushTimer);if(upstream&&upstream.readyState!==WebSocket.CLOSED)upstream.terminate();if(client.readyState===WebSocket.OPEN)client.close();};
      const fail=()=>{send({type:'error',message:'Live test unavailable or interrupted. Offline recording is unchanged.'});cleanup();};
      const finish=()=>{if(finished)return;finished=true;clearTimeout(timer);if(!ready||upstream?.readyState!==WebSocket.OPEN)return fail();upstream.send(doneMessage);flushTimer=setTimeout(fail,8000);};
      client.on('close',cleanup);client.on('error',cleanup);
      // Hard timeout includes handshake. A malicious client cannot keep the upstream open.
      timer=setTimeout(fail,12000);
      try{upstream=connect('wss://api.grok.com/v1/stt?'+qs,{headers:{Authorization:'Bearer '+config.key},handshakeTimeout:10000,maxPayload:1024*1024,perMessageDeflate:false,followRedirects:false});}
      catch{return fail();}
      upstream.on('error',fail);upstream.on('close',()=>{if(!closed)fail();});
      upstream.on('message',(raw,isBinary)=>{
        if(isBinary||closed)return;
        let e;try{e=JSON.parse(raw.toString());}catch{return fail();}
        if(e.type==='transcript.created'&&!ready){
          ready=true;start=Date.now();clearTimeout(timer);timer=setTimeout(finish,MAX_SECONDS*1000+1000);send({type:'ready',maxSeconds:MAX_SECONDS});
        }else if(e.type==='transcript.partial'||e.type==='transcript.done'){
          const words=Array.isArray(e.words)?e.words.slice(0,4000).map(w=>({text:typeof w.text==='string'?w.text.slice(0,256):'',speaker:Number.isInteger(w.speaker)&&w.speaker>=0&&w.speaker<100?w.speaker:null,start:Number.isFinite(w.start)?w.start:null})):undefined;
          send({type:e.type==='transcript.done'?'done':'partial',text:typeof e.text==='string'?e.text.slice(0,20000):'',words,isFinal:e.is_final===true,speechFinal:e.speech_final===true,start:Number.isFinite(e.start)?e.start:null,duration:Number.isFinite(e.duration)?e.duration:null});
          if(e.type==='transcript.done')cleanup();
        }else if(e.type==='error')fail();
      });
      client.on('message',(data,binary)=>{
        if(closed||finished)return;
        if(!ready)return fail();
        if(binary){
          const n=data.length;
          if(!n||n%2||n>MAX_FRAME||bytes+n>MAX_BYTES||bytes+n>(Date.now()-start+2000)*32||upstream.bufferedAmount>128000)return fail();
          bytes+=n;upstream.send(data,{binary:true});if(bytes===MAX_BYTES)finish();
        }else{
          try{if(JSON.parse(data.toString()).type==='audio.done')return finish();}catch{}
          fail();
        }
      });
    });
  });
  return wsServer;
}

