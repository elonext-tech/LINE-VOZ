import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';

const code = readFileSync(new URL('../index.html', import.meta.url), 'utf8')
  .split('<script type="module">')[1].split('</script>')[0];
function setup() {
  const state = {session:'room', epoch:1, screen:null, stopped:0, requests:0};
  const stream = {getTracks:()=>[{stop:()=>state.stopped++}]};
  const capture = async()=>stream;
  const handlers = {};
  Object.assign(state, {
    navigator:{mediaDevices:{getUserMedia:capture,getDisplayMedia:capture}},
    auth:{currentUser:{getIdToken:async()=>'test'}},
    setTimeout, clearTimeout, AbortSignal, $:()=>({value:"1080"}), bind:(name,fn)=>handlers[name]=fn,
    fetch:async()=>{state.requests++;return new Response('Forbidden',{status:403})}
  });
  const section = (a,b)=>code.slice(code.indexOf(a),code.indexOf(b,code.indexOf(a)));
  vm.runInNewContext(section('let operations=', 'function bind(')
    +section('async function openMic(', 'function talk(')
    +section("bind('share',","bind('record',"),state);
  return {state,handlers};
}
test('descarta microfone autorizado após saída',async()=>{
  const {state}=setup();
  const pending=state.openMic(state.epoch);
  state.epoch++;
  assert.equal(await pending,false);
  assert.equal(state.stopped,1);
});
test('descarta captura da sala anterior sem enviar solicitação',async()=>{
  const {state,handlers}=setup();
  const pending=handlers.share();
  state.session='new';
  await pending;
  assert.equal(state.stopped,1);
  assert.equal(state.requests,0);
});
test('preserva status HTTP mesmo sem JSON',async()=>{
  const {state}=setup();
  await assert.rejects(state.api('heartbeat'),{status:403});
});
test('navegador sem captura oferece APK e não solicita transmissão',async()=>{
  const {state,handlers}=setup();
  delete state.navigator.mediaDevices.getDisplayMedia;
  await assert.rejects(handlers.share(),/APK/);
  assert.equal(state.requests,0);
  assert.equal(state.screen,null);
});
test('retoma a observação após expirar sem criar um cartão falso',()=>{
  const frames=[],timers=[],shown=[];
  class Probe {
    requestVideoFrameCallback(fn){frames.push(fn)}
    async play(){}
  }
  const state={
    peers:new Map(),auth:{currentUser:{uid:'z'}},$:()=>null,
    RTCPeerConnection:class {}, MediaStream:class {}, HTMLVideoElement:Probe,
    document:{createElement:()=>new Probe()},
    setTimeout:fn=>timers.push(fn),clearTimeout:()=>{},media:id=>shown.push(id)
  };
  vm.runInNewContext(code.slice(code.indexOf('function peer(uid)'),code.indexOf('const muted=')),state);
  const p=state.peer('a'),track={kind:'video',readyState:'live',muted:true};
  p.pc.ontrack({track});
  assert.equal(frames.length,0);
  track.muted=false;
  track.onunmute();
  timers[0]();
  track.onunmute();
  frames[0]();
  assert.deepEqual(shown,[]);
  frames[1]();
  assert.deepEqual(shown,['va']);
});
