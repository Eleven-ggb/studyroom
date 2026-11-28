import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9345, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-pop'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<90;i++){await sleep(150);if(await ev('document.readyState==="complete"').catch(()=>false))break}await sleep(700)}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','1');`)
await goto(`${BASE}/admin/reservations`);await sleep(800)
const box=await ev(`(()=>{const els=[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')];const el=els.find(e=>e.textContent.includes('自习室'));const r=el.getBoundingClientRect();return {x:Math.round(r.left+r.width/2),y:Math.round(r.top+r.height/2)}})()`)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:box.x,y:box.y})
await sleep(900)
console.log(await ev(`(()=>{
  const pop=document.querySelector('.el-menu--popup');
  if(!pop) return 'no popup';
  const chain=[];let el=pop;for(let i=0;i<4&&el;i++){chain.push({tag:el.tagName,cls:el.className,pad:getComputedStyle(el).padding,radius:getComputedStyle(el).borderRadius,shadow:getComputedStyle(el).boxShadow.slice(0,30)});el=el.parentElement}
  return JSON.stringify({chain, popHTML: pop.parentElement.outerHTML.slice(0,400)},null,2)
})()`))
ws.close();chrome.kill()
