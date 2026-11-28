import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9389, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs', dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-shot375'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=375,812'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map()
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
await send('Page.enable');await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride',{width:375,height:812,deviceScaleFactor:1,mobile:true})
await send('Page.navigate',{url:`${BASE}/feedback`});await sleep(2500)
console.log(JSON.stringify(await ev(`(()=>({iw:innerWidth,sw:document.documentElement.scrollWidth,card:Math.round(document.querySelector('.form-card').getBoundingClientRect().width),grid:getComputedStyle(document.querySelector('.fb__grid')).gridTemplateColumns}))()`)))
const {data}=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:375,height:812,scale:1}})
fs.writeFileSync(`${OUT}/c-nav-feedback-mobile2.png`,Buffer.from(data,'base64'))
ws.close();chrome.kill()
