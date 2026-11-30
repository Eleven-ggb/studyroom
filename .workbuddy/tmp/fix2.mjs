import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9423, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview15'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-fix2'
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
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})

for (const [name, path] of [['community','/community'],['announce','/announcements'],['news','/news']]) {
  await send('Page.navigate',{url:`${BASE}${path}`}); await sleep(2800)
  const info = await ev(`(()=>{const b=[...document.querySelectorAll('.toolbar .el-button')].map(el=>({t:el.textContent.trim(),bg:getComputedStyle(el).backgroundColor,color:getComputedStyle(el).color}));const lb=document.querySelector('.listbox');const items=document.querySelectorAll('.item,.post').length;return {buttons:b,listboxH:lb?Math.round(lb.getBoundingClientRect().height):0,items}})()`)
  const s=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:1440,height:1000,scale:1}})
  fs.writeFileSync(`${OUT}/${name}.png`,Buffer.from(s.data,'base64'))
  console.log(name, JSON.stringify(info))
}
ws.close();chrome.kill()
