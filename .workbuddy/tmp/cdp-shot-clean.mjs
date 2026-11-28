import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9338, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-clean'
const OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<80;i++){await sleep(150);if(await ev('document.readyState==="complete"').catch(()=>false))return}}
const shot=async(name,w=1440,h=900)=>{const{data}=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{x:0,y:0,width:w,height:h,scale:1}});fs.writeFileSync(`${OUT}/${name}`,Buffer.from(data,'base64'))}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','1');`)
await goto(`${BASE}/admin/dashboard`);await sleep(2000)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:1400,y:860});await sleep(600)
await shot('b-admin-collapsed-1440.png')
await send('Emulation.setDeviceMetricsOverride',{width:1024,height:768,deviceScaleFactor:1,mobile:false});await sleep(700)
await ev(`document.querySelector('.admin-toggle').click()`);await sleep(700)
await ev(`document.querySelector('.admin-menu').scrollTop = 160`);await sleep(300)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:900,y:700});await sleep(400)
await shot('b-admin-1024-sidebar-scroll.png',1024,768)
console.log('ok')
ws.close();chrome.kill()
