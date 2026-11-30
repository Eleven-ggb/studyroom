import { spawn } from 'node:child_process'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9415, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-roomsmall'
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=430,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map()
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
await send('Page.enable');await send('Runtime.enable')
for (const w of [320, 360, 430, 600, 900, 1180]) {
  await send('Emulation.setDeviceMetricsOverride',{width:w,height:900,deviceScaleFactor:1,mobile:w<=768})
  await send('Page.navigate',{url:`${BASE}/rooms`}); await sleep(2200)
  const r = await ev(`(()=>{const g=document.querySelector('.grid');const c=document.querySelector('.roomcard');const cv=document.querySelector('.roomcard__cover');const f=document.querySelector('.filter');return {cols:getComputedStyle(g).gridTemplateColumns.split(' ').length,cardW:Math.round(c.getBoundingClientRect().width),cardH:Math.round(c.getBoundingClientRect().height),coverH:Math.round(cv.getBoundingClientRect().height),docOv:Math.round(document.documentElement.scrollWidth-window.innerWidth),filterOv:Math.round(f.scrollWidth-f.clientWidth),nameClipped:(()=>{const el=document.querySelector('.roomcard__name');return el.scrollWidth>el.clientWidth+1})()}})()`)
  console.log(w, JSON.stringify(r))
}
ws.close();chrome.kill()
