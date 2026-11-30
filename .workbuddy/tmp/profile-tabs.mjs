import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9453, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview18'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-tabs'
fs.rmSync(dir,{recursive:true,force:true})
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
const shot=async(f,h=1000)=>{const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:1440,height:h,scale:1}});fs.writeFileSync(f,Buffer.from(r.data,'base64'))}
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})
await send('Page.navigate',{url:`${BASE}/profile`}); await sleep(3000)
const tabs = await ev(`[...document.querySelectorAll('.side__item')].map(b=>b.textContent.trim())`)
console.log('tabs', JSON.stringify(tabs))
for (let i=1;i<tabs.length;i++){
  await ev(`[...document.querySelectorAll('.side__item')][${i}].click()`)
  await sleep(1800)
  const info = await ev(`(()=>{const h=document.querySelector('.content__head h1');const c=document.querySelector('.cardbox,.fbox');const cs=c?getComputedStyle(c):null;return {tab:document.querySelector('.side__item.is-active')?.textContent.trim(),h1:h?.textContent.trim(),h1s:h?getComputedStyle(h).fontSize:null,cardR:cs?.borderRadius,cardPad:cs?.padding}})()`)
  console.log(i, JSON.stringify(info))
  await shot(`${OUT}/profile-tab${i}.png`, 900)
}
ws.close();chrome.kill()
