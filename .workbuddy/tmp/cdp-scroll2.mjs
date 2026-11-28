import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9369, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-scroll2'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1024,480'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();const logs=[]
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')logs.push(m.params.args.map(a=>a.value??a.description).join(' '));if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<90;i++){await sleep(150);if(await ev('document.readyState==="complete"').catch(()=>false))break}await sleep(900)}
const shot=async(name,w=1024,h=620)=>{const{data}=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{x:0,y:0,width:w,height:h,scale:1}});fs.writeFileSync(`${OUT}/${name}`,Buffer.from(data,'base64'))}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1024,height:480,deviceScaleFactor:1,mobile:false})

// C 端即时滚动
await goto(`${BASE}/news`)
console.log('== C 端资讯 ==', JSON.stringify(await ev(`(()=>{document.documentElement.style.scrollBehavior='auto';const before=scrollY;window.scrollTo(0,600);const after=scrollY;window.scrollTo(0,0);return{scrollH:document.documentElement.scrollHeight,innerH:window.innerHeight,canScroll:after>before,after}})()`)))

// B 端矮视口内滚
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
await goto(`${BASE}/admin/posts`)
const before=await ev(`(()=>{const c=document.querySelector('.admin-content');return{overflowY:getComputedStyle(c).overflowY,scrollH:c.scrollHeight,clientH:c.clientHeight,docScrollH:document.documentElement.scrollHeight,innerH:window.innerHeight}})()`)
await ev(`document.querySelector('.admin-content').scrollTop=300`)
await sleep(800)
const after=await ev(`(()=>{const c=document.querySelector('.admin-content');const h=document.querySelector('.admin-header').getBoundingClientRect();const s=document.querySelector('.admin-side').getBoundingClientRect();return{contentScrollTop:Math.round(c.scrollTop),windowScrollY:scrollY,headerTop:Math.round(h.top),headerH:Math.round(h.height),sideTop:Math.round(s.top),docScrollH:document.documentElement.scrollHeight}})()`)
console.log('== B 内容区前 ==',JSON.stringify(before))
console.log('== B 滚动后 ==',JSON.stringify(after))
await shot('b-scroll-content-1024x620.png')
console.log('errors',JSON.stringify(logs))
ws.close();chrome.kill()
