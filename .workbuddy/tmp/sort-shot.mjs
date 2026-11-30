import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9433, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview16'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-seg3'
fs.mkdirSync(OUT,{recursive:true}); fs.rmSync(dir,{recursive:true,force:true})
const login = await (await fetch('http://127.0.0.1:8080/api/users/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'uifit01',password:'123456'})})).json()
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,1000'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map()
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const shot=async(path,clip)=>{const a=clip?{format:'png',clip}:{format:'png'};const r=await send('Page.captureScreenshot',a);fs.writeFileSync(path,Buffer.from(r.data,'base64'))}
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:2,mobile:false})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(3200)
await shot(`${OUT}/community-1440.png`,{x:0,y:0,width:1440,height:780,scale:1})
const box = await ev(`(()=>{const b=document.querySelector('.toolbar__sort').getBoundingClientRect();return {x:Math.round(b.x)-8,y:Math.round(b.y)-8,width:Math.round(b.width)+16,height:Math.round(b.height)+16,scale:1}})()`)
console.log('box',JSON.stringify(box))
try{ await shot(`${OUT}/seg-zoom.png`,box); console.log('zoom ok') }catch(e){ console.log('zoom fail',e.message) }
await ev(`[...document.querySelectorAll('.toolbar__sort .el-radio-button')][1].click()`); await sleep(1800)
await shot(`${OUT}/community-latest.png`,{x:0,y:0,width:1440,height:780,scale:1})
await send('Emulation.setDeviceMetricsOverride',{width:390,height:900,deviceScaleFactor:2,mobile:true})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(3200)
await shot(`${OUT}/community-390.png`,{x:0,y:0,width:390,height:860,scale:1})
console.log('390 overflow',await ev(`document.documentElement.scrollWidth-window.innerWidth`),'track',await ev(`(()=>{const g=document.querySelector('.toolbar__sort');const b=g.getBoundingClientRect();return [Math.round(b.width),Math.round(b.height),getComputedStyle(g).backgroundColor]})()`))
ws.close();chrome.kill()
