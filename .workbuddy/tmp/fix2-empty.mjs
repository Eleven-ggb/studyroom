import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9425, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-empty'
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map()
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
await send('Page.enable');await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await send('Page.navigate',{url:`${BASE}/announcements`}); await sleep(2600)
await ev(`(()=>{const i=document.querySelector('.toolbar__input input');const setter=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;setter.call(i,'zzzz');i.dispatchEvent(new Event('input',{bubbles:true}));return true})()`)
await sleep(300)
await ev(`[...document.querySelectorAll('.toolbar .el-button')].find(b=>b.textContent.includes('搜索')).click()`)
await sleep(2000)
const r = await ev(`(()=>{const e=document.querySelector('.el-empty');const lb=document.querySelector('.listbox');if(!e) return {empty:false};const cs=getComputedStyle(e);return {empty:true,pad:cs.padding,emptyH:Math.round(e.getBoundingClientRect().height),listboxH:Math.round(lb.getBoundingClientRect().height)}})()`)
const s=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:1440,height:620,scale:1}})
fs.writeFileSync('D:/A-JavaLearn/studyRoom/.workbuddy/preview15/announce-empty.png',Buffer.from(s.data,'base64'))
console.log(JSON.stringify(r))
ws.close();chrome.kill()
