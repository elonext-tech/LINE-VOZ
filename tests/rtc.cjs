// Native libwebrtc on a single QA host. No external signaling or STUN.
const rtc=require('@roamhq/wrtc'),vm=require('node:vm'),assert=require('node:assert/strict')
const {RTCVideoSource,RTCAudioSource,RTCVideoSink,RTCAudioSink}=rtc.nonstandard
const html=require('node:fs').readFileSync('index.html','utf8')
const part=(start,end)=>html.slice(html.indexOf(start),html.indexOf(end,html.indexOf(start)))
const code=part('async function tracks','const levels')+part('const send=(to','setInterval(')+part('async function flush','async function poll')
const clients=[],queue=[],sinks=[]
const wait=ms=>new Promise(ok=>setTimeout(ok,ms))
function client(uid){
 const v=new RTCVideoSource(),a=new RTCAudioSource()
 const c={recordingSource:null,$:()=>null,uid,v,a,session:uid,auth:{currentUser:{uid}},peers:new Map(),counts:{},msg:console.error,
  RTCPeerConnection:class extends rtc.RTCPeerConnection{constructor(){super({iceServers:[]})}},
  MediaStream:rtc.MediaStream,screen:new rtc.MediaStream([v.createTrack()]),mic:new rtc.MediaStream([a.createTrack()]),
  api:async(_,s)=>queue.push({...s,from:uid}),media:(id,k,stream)=>{
    if(!c.counts[id]){
      const sink=new (k==='audio'?RTCAudioSink:RTCVideoSink)(stream.getTracks()[0])
      sinks.push(sink)
      c.counts[id]={n:0}
      sink[k==='audio'?'ondata':'onframe']=event=>{
       c.counts[id].n++
       if(event.frame)c.counts[id].size=[event.frame.width,event.frame.height]
      }
    }
    return {setAttribute(){}}
  }}
 vm.runInNewContext(code,c)
 return c
}
async function pump(){
 while(queue.length){
  const s=queue.shift()
  await clients.find(c=>c.uid===s.to).receive(s)
 }
 for(const c of clients)for(const p of c.peers.values())await c.monitor(p)
}
async function run(){
 setInterval(()=>{for(const c of clients)c.a.onData({samples:new Int16Array(480).fill(2000),sampleRate:48000,bitsPerSample:16,channelCount:1,numberOfFrames:480})},10)
 setInterval(()=>{for(const c of clients)c.v.onFrame({width:160,height:90,data:new Uint8ClampedArray(21600).fill(Date.now()%255)})},150)
 for(let i=1;i<=8;i++){
  const c=client(String(i))
  clients.push(c)
  for(const q of clients.slice(0,-1)){
   c.peer(q.uid)
   await q.connect(q.peer(c.uid))
  }
  if(i%2)continue
  for(let j=0;j<80;j++){
   await pump()
   if(clients.every(q=>Object.keys(q.counts).length===2*(i-1)&&Object.values(q.counts).every(x=>x.n>=2)))break
   await wait(150)
  }
  const n=clients.flatMap(q=>Object.values(q.counts).map(x=>x.n))
  console.log(i,'participants, tracks',n.length,'min samples/frames',Math.min(...n))
  assert.equal(n.length,2*i*(i-1));assert(Math.min(...n)>=2)
 }
 const c=clients[0],p=c.peers.get('2')
 c.$=id=>id==='media'?{querySelector:()=>({id:'v2'})}:null
 await pump()
 await wait(400)
 assert.equal(clients[2].peers.get('1').thumb,true)
 assert.equal(clients[1].peers.get('1').thumb,false)
 console.log('individual thumbnail requests OK')
 await p.pc.setLocalDescription(await p.pc.createOffer({iceRestart:true}))
 await c.api('signal',{to:'2',type:'offer',data:p.pc.localDescription.toJSON()})
 await pump()
 c.screen=null
 for(const t of c.peers.values())await c.tracks(t)
 await wait(900);await pump()
 const q=clients[1].counts,counts=[q.v1.n,q.a1.n,q.v3.n]
 await wait(1000);await pump()
 assert.equal(q.v1.n,counts[0]);assert(q.a1.n>counts[1]);assert(q.v3.n>counts[2])
 assert.equal(p.pc.iceConnectionState==='connected'||p.pc.iceConnectionState==='completed',true)
 console.log('ICE restart, independent stop and audio continuity OK')
}
// Start a second source after the initial SDP exchange and measure each direction.
async function duplex(){
 const first=client('1'),second=client('2')
 clients.push(first,second)
 const reverse=process.argv.includes('--reverse')
 const [a,b]=reverse?[second,first]:[first,second]
 console.log('late source',b.uid,'prebound',reverse)
 const late=b.screen
 if(!reverse)b.screen=null
 second.peer('1')
 await first.connect(first.peer('2'))
 const frame=(c,w,h,n)=>c.v.onFrame({width:w,height:h,data:new Uint8ClampedArray(w*h*1.5).fill(32+n%180)})
 for(let n=0;n<120&&!b.counts['v'+a.uid]?.n;n++){
  await pump();frame(a,1280,720,n);await wait(33)
 }
 assert(b.counts['v'+a.uid]?.n>0)
 console.log('first source decoded before second starts',b.counts['v'+a.uid])
 b.screen=late
 await b.tracks(b.peers.get(a.uid))
 for(const [w,h] of [[1280,720],[854,480],[1920,1080],[2560,1440],[3840,2160],[720,1280]]){
  const totals=()=>[a.counts['v'+b.uid]?.n||0,b.counts['v'+a.uid].n]
  const before=totals(),start=Date.now()
  for(let n=0;n<60;n++){
   frame(a,1280,720,n);frame(b,w,h,n)
   if(n%10===0)await pump()
   await wait(Math.max(0,start+(n+1)*1000/30-Date.now()))
  }
  await pump()
  const decoded=totals().map((v,i)=>v-before[i])
  console.log(JSON.stringify({input:[w,h],targetFps:30,elapsedMs:Date.now()-start,decoded,receivedSize:a.counts['v'+b.uid]?.size}))
  for(const c of clients){
   const pc=[...c.peers.values()][0].pc,stats=await pc.getStats()
   for(const r of stats.values())if(r.kind==='video'&&['outbound-rtp','inbound-rtp'].includes(r.type)){
    const {type,framesEncoded,framesSent,bytesSent,framesReceived,framesDecoded,bytesReceived,packetsLost}=r
    console.log(JSON.stringify({client:c.uid,ice:pc.iceConnectionState,codec:stats.get(r.codecId)?.mimeType,type,framesEncoded,framesSent,bytesSent,framesReceived,framesDecoded,bytesReceived,packetsLost}))
   }
  }
  assert(decoded.every(v=>v>0))
 }
}
(process.argv.includes('--duplex')?duplex():run()).then(()=>process.exit(0),err=>{console.error(err);process.exit(1)})
