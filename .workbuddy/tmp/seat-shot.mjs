import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9497, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview20'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-seat'
fs.rmSync(dir,{recursive:true,force:true})
const login = await (await fetch('http://127.0.0.1:8080/api/users/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'uifit01',password:'123456'})})).json()
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,1200'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map()
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
for (const [w,h] of [[1440,1200],[390,844]]) {
  await send('Emulation.setDeviceMetricsOverride',{width:w,height:h,deviceScaleFactor:1,mobile:w<=768})
  await send('Page.navigate',{url:`${BASE}/rooms/25`}); await sleep(3000)
  // 点「明天」
  await ev(`(()=>{const d=[...document.querySelectorAll('.date')][1];d.click()})()`)
  await sleep(2600)
  // 选一个可选座位
  await ev(`(()=>{const s=[...document.querySelectorAll('.seat:not(.is-reserved)')][0];if(s)s.click()})()`)
  await sleep(800)
  const info=await ev(`(()=>{const seat=document.querySelector('.seat');const cs=seat?getComputedStyle(seat):null;const sel=document.querySelector('.seat.is-selected');return {seats:document.querySelectorAll('.seat').length,seatH:seat?Math.round(seat.getBoundingClientRect().height):0,seatR:cs?.borderRadius,seatFs:cs?.fontSize,landmark:document.querySelector('.seatmap__landmark')?getComputedStyle(document.querySelector('.seatmap__landmark')).backgroundColor:null,selected:!!sel,summary:document.querySelector('.booking__when')?.textContent.trim(),ov:Math.round(document.documentElement.scrollWidth-innerWidth)}})()`)
  console.log(w, JSON.stringify(info))
  const r=await send('Page.captureScreenshot',{format:'png'})
  fs.writeFileSync(`${OUT}/room-seat2-${w}.png`,Buffer.from(r.data,'base64'))
}
ws.close();chrome.kill()
