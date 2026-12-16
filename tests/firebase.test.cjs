// Isolate all storage operations. No credentials or live Firestore access.
const {test}=require('node:test')
const assert=require('node:assert/strict')
const vm=require('node:vm')
const fs=require('node:fs')
const data=new Map()
function doc(path){
 return {path,id:path.split("/").pop(),get:async()=>({exists:data.has(path),ref:doc(path),data:()=>data.get(path)}),
  collection:name=>collection(path+'/'+name)}
}
function collection(path){
 return {
  doc:(id='fixture')=>doc(path+'/'+id),
  add:async value=>data.set(path+'/entry',value),
  get:async()=>{
   const docs=[...data.keys()].filter(k=>k.startsWith(path+'/')).map(doc)
   return {docs,size:docs.length}
  }
 }
}
const db={doc,collection,runTransaction:fn=>fn({
 get:ref=>ref.get(),
 set:(ref,value,opts)=>data.set(ref.path,opts?.merge?{...data.get(ref.path),...value}:value),
 delete:ref=>data.delete(ref.path),
 update:(ref,value)=>{
  const old=data.get(ref.path)
  if(value.sharers)value.sharers=value.sharers(old.sharers)
  Object.assign(old,value)
 }
})}
const {Timestamp,FieldValue}=require("firebase-admin/firestore")
const admin={initializeApp(){},firestore:Object.assign(()=>db,{FieldValue:{
 serverTimestamp:()=>FieldValue.serverTimestamp(),
 increment:n=>FieldValue.increment(n),
 arrayUnion:id=>list=>[...new Set([...list,id])],
 arrayRemove:id=>list=>list.filter(x=>x!==id)
}})}
const f={}
vm.runInNewContext(fs.readFileSync('firebase/functions/index.js','utf8'),{
 require:name=>{
  if(name==='firebase-admin/app')return {initializeApp:admin.initializeApp}
  if(name==='firebase-admin/firestore')return {Timestamp,getFirestore:admin.firestore,FieldValue:admin.firestore.FieldValue}
  return require(name)
 },exports:f,process:{env:{}},Buffer
})
const auth=uid=>({auth:{uid,token:{email:uid+'@example.org',email_verified:true,firebase:{sign_in_provider:'google.com'}}},data:{}})
const future={toMillis:()=>Date.now()+60000}
data.set('config/owner',{uid:'owner'})
data.set('sessions/test',{active:true,endsAt:future,sharers:[]})
test('nega todas as operações anônimas',async()=>{
 assert.equal(Object.keys(f).length,11)
 for(const fn of Object.values(f))await assert.rejects(fn.run({data:{}}),{code:'unauthenticated'})
})
test('nega alterações administrativas a um jogador',async()=>{
 for(const name of ['setRoomPassword','authorizePlayer','kick','closeRoom','revokeAllSessions','bootstrapOwner'])
  await assert.rejects(f[name].run(auth('x')),{code:'permission-denied'})
})
test('oito compartilhamentos e parada isolada',async()=>{
 for(let i=1;i<=8;i++){
  const id=String(i)
  data.set('access/'+id,{sid:'test',expiresAt:future})
  data.set('allowed/'+id+'@example.org',{canShare:true})
  data.set('sessions/test/members/'+id,{})
  await f.requestShare.run(auth(id))
 }
 await f.requestShare.run(auth('1'))
 assert.equal(data.get('sessions/test').sharers.length,8)
 await f.stopShare.run(auth('2'))
 assert.equal(data.get('sessions/test/members/2').sharing,false)
 assert.equal(data.get('sessions/test/members/3').sharing,true)
 assert.equal(data.get('sessions/test').sharers.length,7)
 data.get('access/2').expiresAt={toMillis:()=>0}
 await assert.rejects(f.requestShare.run(auth('2')),{code:'permission-denied'})
})
test('PIN errado, nova tentativa e bloqueio após cinco erros',async()=>{
 const crypto=require('node:crypto')
 const salt='fixture'
 data.set('roomSecrets/main',{salt,hash:crypto.scryptSync('4321',salt,64).toString('hex')})
 data.set('allowed/p@example.org',{blocked:false})
 const attempt=()=>f.joinRoom.run({...auth('p'),data:{password:'1234'}})
 for(let n=1;n<=5;n++)await assert.rejects(attempt(),{code:'permission-denied'})
 await assert.rejects(attempt(),{code:'resource-exhausted'})
})
test('PIN correto cria sessão com prazos do SDK e restringe o compartilhamento',async()=>{
 const salt='test-only'
 const hash=require('node:crypto').scryptSync('5648',salt,64).toString('hex')
 data.set('roomSecrets/main',{salt,hash,v:3})
 data.set('allowed/member@example.org',{blocked:false,canShare:false})
 data.set('rooms/main',{maxMinutes:20,maxParticipants:6})
 const before=Date.now()
 const result=await f.joinRoom.run({...auth('member'),data:{password:'5648'}})
 assert.equal(result.isOwner,false)
 assert.equal(result.canShare,false)
 assert.equal(result.maxParticipants,6)
 assert.equal(data.get('rooms/main').activeSessionId,result.sid)
 assert.equal(data.get('sessions/'+result.sid).active,true)
 assert.equal(data.get('access/member').expiresAt.toMillis(),result.endsAtMs)
 assert.ok(result.endsAtMs>=before+1200000 && result.endsAtMs<=Date.now()+1200000)
 assert.ok(data.get('sessions/'+result.sid+'/members/member').joinedAt)
 assert.equal(data.get('logs/entry').tipo,'entrou')
})
