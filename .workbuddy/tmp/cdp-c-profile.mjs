import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9373, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-cprof'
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
const check=()=>ev(`(()=>{const ov=[...document.querySelectorAll('.el-overlay')].find(o=>o.getBoundingClientRect().width>0);if(!ov)return null;const r=ov.getBoundingClientRect();return{full:Math.round(r.width)===innerWidth&&Math.round(r.height)===innerHeight&&r.x===0&&r.y===0,w:Math.round(r.width),h:Math.round(r.height),vw:innerWidth,vh:innerHeight,parent:ov.parentElement.tagName}})()`)
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})

// C 端
const cu=await (await fetch('http://127.0.0.1:8080/api/users/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'stu001',password:'pass123456'})})).json()
const token=cu?.data?.accessToken
console.log('token ok', !!token)
await goto(`${BASE}/login`)
await ev(`localStorage.setItem('c_access',${JSON.stringify(token)})`)
await goto(`${BASE}/profile`)
await sleep(600)
const clicked=await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('编辑资料'));if(b){b.click();return true}return false})()`)
await sleep(1000)
console.log('clicked', clicked, '== C 端编辑资料弹窗 ==', JSON.stringify(await check()))
await shot('c-profile-dialog-fix.png')
await ev(`(()=>{const d=document.querySelector('.el-dialog__headerbtn');d&&d.click()})()`)
await sleep(500)

// B 端分类页
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)
await goto(`${BASE}/admin/categories`)
await ev(`(()=>{const b=[...document.querySelectorAll('.admin-content button')].find(x=>x.textContent.trim().startsWith('新增'));if(b){b.click();return true}return false})()`)
await sleep(900)
console.log('== 分类弹窗 ==', JSON.stringify(await check()))
await shot('b-fix-categories-dialog.png')
console.log('errors',JSON.stringify(logs))
ws.close();chrome.kill()
