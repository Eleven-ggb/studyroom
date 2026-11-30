import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9431, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview16'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-seg2'
fs.mkdirSync(OUT,{recursive:true}); fs.rmSync(dir,{recursive:true,force:true})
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

const probe = `(()=>{
  const g=document.querySelector('.toolbar__sort');
  const gs=getComputedStyle(g);
  const inners=[...g.querySelectorAll('.el-radio-button')].map(l=>{
    const i=l.querySelector('.el-radio-button__inner');const cs=getComputedStyle(i);
    return {t:i.textContent.trim(),active:l.classList.contains('is-active'),bg:cs.backgroundColor,color:cs.color,fw:cs.fontWeight,h:Math.round(i.getBoundingClientRect().height),r:cs.borderRadius,bl:cs.borderLeftWidth,sh:cs.boxShadow.slice(0,42)};
  });
  const btn=[...document.querySelectorAll('.toolbar .el-button')].map(b=>({t:b.textContent.trim(),bg:getComputedStyle(b).backgroundColor}));
  const tb=document.querySelector('.toolbar');
  return {track:{bg:gs.backgroundColor,h:Math.round(g.getBoundingClientRect().height),r:gs.borderRadius,pad:gs.padding},inners,btn,toolbarH:Math.round(tb.getBoundingClientRect().height),tbOverflow:tb.scrollWidth-tb.clientWidth};
})()`

await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:2,mobile:false})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(3000)
console.log('1440', JSON.stringify(await ev(probe)))
const box = await ev(`(()=>{const b=document.querySelector('.toolbar__sort').getBoundingClientRect();return {x:Math.round(b.x)-10,y:Math.round(b.y)-10,w:Math.round(b.width)+20,h:Math.round(b.height)+20}})()`)
const zoom=await send('Page.captureScreenshot',{format:'png',clip:box})
fs.writeFileSync(`${OUT}/seg-zoom.png`,Buffer.from(zoom.data,'base64'))
let s=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:1440,height:760,scale:1}})
fs.writeFileSync(`${OUT}/community-1440.png`,Buffer.from(s.data,'base64'))

// 切到「最新」，确认选中态跟随
await ev(`[...document.querySelectorAll('.toolbar__sort .el-radio-button')][1].click()`)
await sleep(1800)
console.log('afterClick', JSON.stringify(await ev(probe)))
const box2 = await ev(`(()=>{const b=document.querySelector('.toolbar__sort').getBoundingClientRect();return {x:Math.round(b.x)-10,y:Math.round(b.y)-10,w:Math.round(b.width)+20,h:Math.round(b.height)+20}})()`)
const z2=await send('Page.captureScreenshot',{format:'png',clip:box2})
fs.writeFileSync(`${OUT}/seg-zoom-latest.png`,Buffer.from(z2.data,'base64'))

await send('Emulation.setDeviceMetricsOverride',{width:390,height:900,deviceScaleFactor:2,mobile:true})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(3000)
console.log('390', JSON.stringify(await ev(probe)))
s=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:390,height:820,scale:1}})
fs.writeFileSync(`${OUT}/community-390.png`,Buffer.from(s.data,'base64'))
console.log('docOverflow', await ev(`document.documentElement.scrollWidth-window.innerWidth`))
ws.close();chrome.kill()
