import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9491, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview20'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-last'
fs.rmSync(dir,{recursive:true,force:true})
const login = await (await fetch('http://127.0.0.1:8080/api/users/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'uifit01',password:'123456'})})).json()
const chrome=spawn(CHROME,['--headless=new','--force-device-scale-factor=1',`--remote-debugging-port=${PORT}`,`--user-data-dir=${dir}`,'--no-first-run','--window-size=430,900'],{stdio:'ignore'})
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
for (const [name,path,w,h] of [['home','/',390,844],['create','/community/new',390,844],['home','/',1440,1000],['create','/community/new',1440,1000]]) {
  await send('Emulation.setDeviceMetricsOverride',{width:w,height:h,deviceScaleFactor:1,mobile:w<=768})
  await send('Page.navigate',{url:`${BASE}${path}`}); await sleep(2800)
  const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:w,height:Math.min(h,900),scale:1}})
  fs.writeFileSync(`${OUT}/${name}-${w}b.png`,Buffer.from(r.data,'base64'))
  console.log(name,w,JSON.stringify(await ev(`({ov:Math.round(document.documentElement.scrollWidth-innerWidth),slideH:Math.round((document.querySelector('.slide')||{getBoundingClientRect:()=>({height:0})}).getBoundingClientRect().height),cbtn:(()=>{const b=document.querySelector('.slide__cta');if(!b)return null;const r=b.getBoundingClientRect();const s=document.querySelector('.slide').getBoundingClientRect();return {bottom:Math.round(r.bottom),slideBottom:Math.round(s.bottom)}})()})`)))
}
ws.close();chrome.kill()
