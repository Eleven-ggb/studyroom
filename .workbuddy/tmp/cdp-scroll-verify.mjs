import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9367, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-scroll'
fs.rmSync(dir,{recursive:true,force:true})
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map();const logs=[]
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')logs.push(m.params.args.map(a=>a.value??a.description).join(' '));if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<90;i++){await sleep(150);if(await ev('document.readyState==="complete"').catch(()=>false))break}await sleep(900)}
const shot=async(name,w=1440,h=900)=>{const{data}=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{x:0,y:0,width:w,height:h,scale:1}});fs.writeFileSync(`${OUT}/${name}`,Buffer.from(data,'base64'))}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})

// C 端长页
await goto(`${BASE}/news`)
console.log('== C 端资讯列表滚动 ==', JSON.stringify(await ev(`(()=>{const before=window.scrollY;window.scrollTo(0,500);const after=window.scrollY;const r={scrollH:document.documentElement.scrollHeight,innerH:innerHeight,canScroll:after>before,after};window.scrollTo(0,0);return r})()`)))
await shot('c-news-scroll-check.png')

// B 端内容区滚动
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
await goto(`${BASE}/admin/posts`)
const before=await ev(`(()=>{const c=document.querySelector('.admin-content');const h=document.querySelector('.admin-header').getBoundingClientRect();const s=document.querySelector('.admin-side').getBoundingClientRect();return{contentScrollH:c.scrollHeight,contentH:c.clientHeight,headerTop:Math.round(h.top),sideTop:Math.round(s.top)}})()`)
await ev(`document.querySelector('.admin-content').scrollTop = 400`)
await sleep(600)
const after=await ev(`(()=>{const c=document.querySelector('.admin-content');const h=document.querySelector('.admin-header').getBoundingClientRect();const s=document.querySelector('.admin-side').getBoundingClientRect();return{contentScrollTop:c.scrollTop,windowScrollY:window.scrollY,headerTop:Math.round(h.top),sideTop:Math.round(s.top)}})()`)
console.log('== B 端滚动前 ==', JSON.stringify(before))
console.log('== B 端滚动后 ==', JSON.stringify(after))
await shot('b-scroll-content-1440.png')

// 1024 下弹窗
await send('Emulation.setDeviceMetricsOverride',{width:1024,height:768,deviceScaleFactor:1,mobile:false});await sleep(800)
await goto(`${BASE}/admin/rooms`)
await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('新增自习室'));b&&b.click()})()`)
await sleep(900)
console.log('== 1024 弹窗 ==', JSON.stringify(await ev(`(()=>{const ov=[...document.querySelectorAll('.el-overlay')].find(o=>o.getBoundingClientRect().width>0);const r=ov.getBoundingClientRect();return{w:Math.round(r.width),h:Math.round(r.height),x:Math.round(r.x),y:Math.round(r.y),vw:innerWidth,vh:innerHeight}})()`)))
await shot('b-fix-room-dialog-1024.png',1024,768)
console.log('errors',JSON.stringify(logs))
ws.close();chrome.kill()
