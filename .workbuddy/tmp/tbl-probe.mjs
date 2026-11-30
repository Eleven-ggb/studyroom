import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9471, BASE='http://127.0.0.1:5173'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-tbl'
fs.rmSync(dir,{recursive:true,force:true})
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
await send('Page.navigate',{url:`${BASE}/profile`}); await sleep(2800)
await ev(`[...document.querySelectorAll('.side__item')].find(b=>b.textContent.includes('预约')).click()`)
await sleep(2200)
const r = await ev(`(()=>{
  const tb=document.querySelector('.rtable');
  const wrap=tb?.querySelector('.el-table__body-wrapper');
  const table=tb?.querySelector('table');
  const heads=[...tb.querySelectorAll('th')].map(th=>({t:th.textContent.trim(),w:Math.round(th.getBoundingClientRect().width)}));
  const cells=[...tb.querySelectorAll('tbody tr')].slice(0,1).map(tr=>[...tr.querySelectorAll('td')].map(td=>{const c=td.querySelector('.cell');return {w:Math.round(td.getBoundingClientRect().width), cw:Math.round(c.getBoundingClientRect().width), sh:c.scrollHeight, ch:c.getBoundingClientRect().height, txt:c.textContent.trim()}}));
  return {tableW:Math.round(table?.getBoundingClientRect().width||0), wrapW:Math.round(wrap?.clientWidth||0), wrapScroll:Math.round(wrap?.scrollWidth||0), heads, cells, cardW:Math.round(document.querySelector('.cardbox').getBoundingClientRect().width), contentW:Math.round(document.querySelector('.content').getBoundingClientRect().width)};
})()`)
console.log(JSON.stringify(r,null,1))
ws.close();chrome.kill()
