import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9443, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview17'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-empty2'
fs.rmSync(dir,{recursive:true,force:true})
const login = await (await fetch('http://127.0.0.1:8080/api/users/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'uifit01',password:'123456'})})).json()
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=1440,900'],{stdio:'ignore'})
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
for(let i=0;i<60;i++){try{if((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok)break}catch{}await sleep(250)}
const t=await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`,{method:'PUT'})).json()
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.addEventListener('open',r,{once:true});ws.addEventListener('error',j,{once:true})})
let n=0;const p=new Map()
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id&&p.has(m.id)){const{resolve,reject}=p.get(m.id);p.delete(m.id);m.error?reject(new Error(m.error.message)):resolve(m.result)}})
const send=(method,params={})=>{const id=++n;return new Promise((resolve,reject)=>{p.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}))})}
const ev=async x=>(await send('Runtime.evaluate',{expression:x,returnByValue:true,awaitPromise:true})).result.value
const shot=async(f,clip)=>{const r=await send('Page.captureScreenshot',{format:'png',clip});fs.writeFileSync(f,Buffer.from(r.data,'base64'))}
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:2,mobile:false})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(3200)
const set = await ev(`(()=>{const i=document.querySelector('.toolbar .el-input__inner');if(!i)return 'no input';const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(i,'zzzz');i.dispatchEvent(new Event('input',{bubbles:true}));return i.value})()`)
console.log('set:',set)
await sleep(300)
await ev(`[...document.querySelectorAll('.toolbar .el-button')].find(b=>b.textContent.includes('搜索')).click()`)
await sleep(2200)
console.log('empty', JSON.stringify(await ev(`(()=>{const e=document.querySelector('.el-empty');if(!e)return{empty:false,rows:document.querySelectorAll('.post').length};return{empty:true,desc:e.querySelector('.el-empty__description')?.textContent.trim(),btns:[...e.querySelectorAll('.el-button')].map(b=>({t:b.textContent.trim(),bg:getComputedStyle(b).backgroundColor,color:getComputedStyle(b).color}))}})()`)))
await shot(`${OUT}/empty-filtered.png`,{x:0,y:0,width:1440,height:700,scale:1})
// 点清空筛选，确认回到全量
await ev(`(()=>{const b=[...document.querySelectorAll('.el-empty .el-button')][0];if(b)b.click()})()`)
await sleep(2000)
console.log('afterReset', JSON.stringify(await ev(`({rows:document.querySelectorAll('.post').length,title:document.querySelector('.toolbar .el-input__inner').value,activeChip:document.querySelector('.chip.is-active')?.textContent.trim()})`)))
ws.close();chrome.kill()
