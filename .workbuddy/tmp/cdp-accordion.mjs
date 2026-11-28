import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9353, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-acc'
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
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
await goto(`${BASE}/admin/dashboard`)
console.log('== 初始（看板不属于任何组）==', JSON.stringify(await ev(`[...document.querySelectorAll('.admin-menu .el-sub-menu.is-opened')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim())`)))

// 快速连点四组
await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].forEach(t=>t.click())`)
await sleep(1400)
console.log('== 连点四组后 ==', JSON.stringify(await ev(`[...document.querySelectorAll('.admin-menu .el-sub-menu.is-opened')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim())`)))

// 正常单击交替
await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(t=>t.textContent.includes('内容运营')).click()`)
await sleep(800)
console.log('== 单击内容运营 ==', JSON.stringify(await ev(`[...document.querySelectorAll('.admin-menu .el-sub-menu.is-opened')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim())`)))
await shot('b-admin-nav-accordion.png')

// 展开态的 dashboard 截图（全收起）
await goto(`${BASE}/admin/dashboard`)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:1260,y:790});await sleep(400)
await shot('b-admin-nav-expanded.png')

// 小视口测滚动条：1024x620 菜单必然溢出
await send('Emulation.setDeviceMetricsOverride',{width:1024,height:620,deviceScaleFactor:1,mobile:false});await sleep(900)
await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(t=>t.textContent.includes('内容运营')).click()`)
await sleep(900)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:120,y:300});await sleep(700)
console.log('== 滚动条 ==', JSON.stringify(await ev(`(()=>{const m=document.querySelector('.admin-menu');const cs=getComputedStyle(m);return{scrollH:m.scrollHeight,clientH:m.clientHeight,overflow:m.scrollHeight>m.clientHeight,barW:m.offsetWidth-m.clientWidth,thumbRule:[...document.styleSheets].length}})()`)))
await shot('b-admin-nav-scrollbar.png',1024,620)
console.log('== errors ==',JSON.stringify(logs))
ws.close();chrome.kill()
