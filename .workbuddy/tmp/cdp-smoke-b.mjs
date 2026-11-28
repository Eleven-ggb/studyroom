import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9377, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-smoke'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();let errs=[]
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')errs.push(m.params.args.map(a=>a.value??a.description).join(' ').slice(0,120));if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<80;i++){await sleep(120);if(await ev('document.readyState==="complete"').catch(()=>false))break}await sleep(700)}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
const routes=['/admin/dashboard','/admin/rooms','/admin/reservations','/admin/posts','/admin/comments','/admin/news','/admin/announcements','/admin/banners','/admin/categories','/admin/users','/admin/feedbacks','/admin/admins','/admin/audit-logs','/admin/rooms/1/seats','/admin/change-password']
const rows=[]
for(const r of routes){
  errs=[]
  await goto(`${BASE}${r}`)
  const info=await ev(`(()=>{const c=document.querySelector('.admin-content');const first=c&&c.firstElementChild;return{path:location.pathname,crumb:(document.querySelectorAll('.el-breadcrumb__inner')[1]||{}).textContent||'',h:first?Math.round(first.getBoundingClientRect().height):0,hScroll:document.documentElement.scrollWidth>document.documentElement.clientWidth,contentOverflowY:getComputedStyle(c).overflowY,docH:document.documentElement.scrollHeight}})()`)
  rows.push({...info,errors:errs.length})
}
console.log(JSON.stringify(rows,null,1))
ws.close();chrome.kill()
