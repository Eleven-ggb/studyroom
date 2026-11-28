import { spawn } from 'node:child_process'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9335, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-probe'
const fs=await import('node:fs'); fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl); await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await send('Page.navigate',{url:`${BASE}/admin/login`});await sleep(1200)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
await send('Page.navigate',{url:`${BASE}/admin/dashboard`});await sleep(1800)
await ev(`document.querySelector('.admin-toggle').click()`);await sleep(500)
console.log(await ev(`(() => {
 const item=document.querySelector('.admin-menu .el-menu-item');
 const html=item.outerHTML;
 const trigger=item.querySelector('.el-menu-tooltip__trigger');
 const r=(el)=>{const b=el.getBoundingClientRect();return {l:Math.round(b.left),w:Math.round(b.width),h:Math.round(b.height)}};
 return JSON.stringify({html:html.slice(0,600), item:r(item), trigger:trigger?r(trigger):null, itemPad:getComputedStyle(item).paddingLeft, triggerPad:trigger?getComputedStyle(trigger).paddingLeft:null, triggerDisplay:trigger?getComputedStyle(trigger).display:null, triggerJustify:trigger?getComputedStyle(trigger).justifyContent:null},null,2)
})()`))
ws.close();chrome.kill()
