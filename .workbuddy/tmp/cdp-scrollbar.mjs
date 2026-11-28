import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9355, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-sb'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1024,620','--disable-features=OverlayScrollbar,OverlayScrollbars','--disable-features=OverlayScrollbar,OverlayScrollbars'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<90;i++){await sleep(150);if(await ev('document.readyState==="complete"').catch(()=>false))break}await sleep(900)}
const clip=async(name,x,y,w,h,scale=6)=>{const{data}=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{x,y,width:w,height:h,scale}});fs.writeFileSync(`${OUT}/${name}`,Buffer.from(data,'base64'))}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1024,height:620,deviceScaleFactor:1,mobile:false})
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
await goto(`${BASE}/admin/dashboard`)
await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(t=>t.textContent.includes('内容运营')).click()`)
await sleep(900)
// 鼠标移到内容区，菜单不在 hover
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:900,y:300});await sleep(600)
await clip('sb-idle.png',186,110,20,300,8)
// 鼠标进入菜单
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:120,y:300});await sleep(800)
await clip('sb-hover.png',186,110,20,300,8)
console.log(JSON.stringify(await ev(`(()=>{const m=document.querySelector('.admin-menu');const r=m.getBoundingClientRect();return{menuRight:Math.round(r.right),menuW:Math.round(r.width),barW:m.offsetWidth-m.clientWidth,scrollTop:m.scrollTop,scrollH:m.scrollHeight,clientH:m.clientHeight}})()`)))
ws.close();chrome.kill()
