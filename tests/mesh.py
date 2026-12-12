"""Local integration test. Real Chromium WebRTC, synthetic media and in-memory API."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import time, itertools, sys
ui='--ui' in sys.argv
html = Path('index.html').read_text()
head, js = html.split('<script type="module">')
fixture = """
const uid=location.pathname.slice(1);
const auth={currentUser:{uid,displayName:'Jogador '+uid,email:uid+'@example.org',getIdToken:async()=>uid}};
function onAuthStateChanged(a,cb){cb(a.currentUser)}
window.fetch=async(url,init)=>{
 const r=await window.room(uid,JSON.parse(init.body));
 return new Response(JSON.stringify(r),{status:r.error?403:200});
};
navigator.mediaDevices.getDisplayMedia=async(player=uid)=>{
 if(typeof player==='object')player=uid;
 const canvas=document.createElement('canvas');
 canvas.width=160;canvas.height=90;
 const c=canvas.getContext('2d');
 setInterval(()=>{c.fillStyle='hsl('+player*40+' 90% 50%)';c.fillRect(0,0,160,90);c.fillStyle='white';c.fillText(player+' '+Date.now(),10,40)},200);
 return canvas.captureStream(5);
};

window.micState=()=>mic?.getAudioTracks()[0]?.enabled;
window.tiles=async n=>{
 for(let i=1;i<=n;i++)if(i!=uid&&!document.getElementById('v'+i)){
  const stream=await navigator.mediaDevices.getDisplayMedia(i);
  peers.set(String(i),{name:playerName({nome:i+'@example.org',displayName:'Jogador '+i})});
  try {media('v'+i,'video',stream)} finally {peers.delete(String(i))}
 }
};
window.inspect=async()=>Promise.all([...peers.values()].map(async p=>{
 const stats=[...(await p.pc.getStats()).values()].filter(s=>s.type==='inbound-rtp');
 return [p.uid,stats.find(x=>x.kind==='video')?.framesDecoded||0,stats.find(x=>x.kind==='audio')?.totalSamplesReceived||0];
}));
"""
page_html=head+'<script type="module">'+fixture+js[js.index('const $='):]
page_html=page_html.replace("[{urls:'stun:stun.l.google.com:19302'}]", '[]')
users,signals={},{}
seq=itertools.count()
def api(uid,d):
    a=d['action']

    if a=='ownerStatus':return dict(isOwner=uid=='1')
    if a=='listPlayers':return dict(players=[],members=list(users.values()))
    if a=='joinRoom':
        if d['password']!='1234':return dict(error='PIN incorreto')
        users[uid]=dict(uid=uid,nome=uid,sharing=False)
        return dict(session=uid,endsAtMs=int(time.time()*1000)+600000)
    if a in ('requestShare','stopShare'):users[uid]['sharing']=a=='requestShare'
    if a=='signal':
        k=str(next(seq))
        signals.setdefault(d['to'],{})[k]={'id':k,'from':uid,'type':d['type'],'data':d['data']}
    if a=='roomState':return dict(members=[users[uid]] if ui else list(users.values()),signals=list(signals.get(uid,{}).values()))
    if a=='ackSignals':
        for k in d['ids']:signals[uid].pop(k,None)
    if a=='leaveRoom':users.pop(uid,None)
    return {}
with sync_playwright() as pw:
    b=pw.chromium.launch(executable_path='/usr/bin/chromium',args=['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--disable-background-timer-throttling','--disable-renderer-backgrounding','--disable-backgrounding-occluded-windows','--autoplay-policy=no-user-gesture-required'])
    ctx=b.new_context(reduced_motion='reduce')
    ctx.route('**/*',lambda r:r.fulfill(content_type='text/html',body=page_html) if r.request.url.startswith('http://localhost/') else r.abort())
    ctx.expose_function('room',api)
    pages=[]
    errors=[]
    for i in range(1,9):
        p=ctx.new_page()
        pages.append(p)
        p.on('pageerror',lambda e:errors.append(str(e)))
        p.set_default_timeout(9000)
        p.goto('http://localhost/'+str(i))
        if i==1:
            p.click('#adminToggle')
            assert p.is_visible('#admin')
            p.click('#adminToggle')
            p.fill('#password','1111')
            p.press('#password','Backspace')
            assert p.input_value('#password')=='111'
            p.press('#password','1')
            p.click('#join')
            p.wait_for_function("document.querySelector('#password').value==='' && !document.querySelector('#password').disabled")
        p.fill('#password','1234')
        p.click('#join')
        p.wait_for_selector('#room')
        if i==1:
            p.click('#adminToggle')
            assert p.is_visible('#admin')
            p.click('#adminToggle')
            p.wait_for_function('micState()===true')
            p.click('#mic')
            assert not p.evaluate('micState()')
            p.click('#mic')
            p.click('#more')
            p.check('#ptt')
            p.evaluate('document.activeElement.blur()')
            p.keyboard.down('Space')
            assert p.evaluate('micState()')
            p.keyboard.up('Space')
            assert not p.evaluate('micState()')
            p.uncheck('#ptt')
            p.click('#more')
            print('PIN retry, ADM, mute, PTT OK')
        else:assert not p.is_visible('#adminToggle')
        p.click('#share')
        p.wait_for_selector('#local')
        if ui:
            p.evaluate('tiles('+str(i)+')')
            p.wait_for_function("n=>document.querySelectorAll('.tile').length===n && [...document.querySelectorAll('.tile video')].every(v=>v.videoWidth && v.readyState>=2)",arg=i)
            assert p.inner_text('#liveCount')==f'{i}/8 transmitindo'
            assert len(set(p.locator('.tile').evaluate_all("els=>els.map(e=>e.dataset.uid)")))==i
            assert sorted(p.locator('.tile button span').all_text_contents())==[f'Jogador {j}' for j in range(1,i+1)]
            if i==1:
                p.click('.tile button')
                p.wait_for_function('document.fullscreenElement?.id==="local"')
                p.evaluate('document.exitFullscreen()')
                p.click('#local')
                assert not p.locator('.tile.chosen').count()
            if i==6:
                p.set_viewport_size(dict(width=390,height=844))
                assert p.evaluate("getComputedStyle(document.querySelector('#media')).gridTemplateColumns.split(' ').length")==2
                p.locator('#media').screenshot(path='/tmp/grade.png')
                p.set_viewport_size(dict(width=1280,height=720))
                assert p.evaluate("getComputedStyle(document.querySelector('#media')).gridTemplateColumns.split(' ').length")==3
        if i%2:continue
        if ui:
            for q in pages:q.evaluate('tiles('+str(i)+')')
            print('UI tiles',i)
        else:
            print("RTC",i)
        for _ in range(50):
            if ui:break
            stats=[q.evaluate('inspect()') for q in pages]

            if all(len(row)==i-1 and all(v>1 and a>0 for u,v,a in row) for row in stats):break
            p.wait_for_timeout(1000)
        else:raise AssertionError((stats,errors,[q.inner_text('#status') for q in pages]))
        if not ui: print(i,'participants',i*(i-1),'streams, minimum frames and audio samples',min(v for row in stats for _,v,a in row),min(a for row in stats for _,v,a in row))
        for j,q in enumerate(pages):
            q.click('#v'+str((j+1)%i+1))
        for j,q in enumerate(pages):
            assert q.locator('video.selected').get_attribute('id')=='v'+str((j+1)%i+1)
            assert q.locator('video:visible').count()==i
            q.click('video.selected')
        if i==2:
            p.click('#v1')
            p.mouse.move(160,220)
            p.click('#focus')
            p.wait_for_function('!!document.fullscreenElement')
            p.evaluate('document.exitFullscreen()')
            p.mouse.move(165,210)
            p.click('#record')
            p.wait_for_timeout(1800)
            p.evaluate("document.querySelector('#record').scrollIntoView()")
            with p.expect_download() as dl:p.click('#record')
            dl.value.save_as('/tmp/linevoz.webm')
            p.click('#v1')
            print('fullscreen and recording OK')
    p.click('#share')
    if ui:
        assert p.locator('#local').count()==0
        assert p.locator('video').count()==7
        assert pages[0].locator('video').count()==8
        print('local stop, other tiles intact')
    else:
        pages[0].wait_for_selector('#v8',state='detached',timeout=20000)
        assert pages[0].locator('video').count()==7
    assert not errors,errors
    print('stop one OK')
    b.close()
