import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9481, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview20'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-final'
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
const shot=async(f,w,h)=>{const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:w,height:h,scale:1}});fs.writeFileSync(f,Buffer.from(r.data,'base64'))}
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
const errors=[]
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')errors.push(m.params.args.map(a=>a.value||a.description).join(' '))})

const g=(sel,props)=>`(()=>{const e=document.querySelector('${sel}');if(!e)return null;const c=getComputedStyle(e);const b=e.getBoundingClientRect();return {${props.map(k=>k+':'+JSON.stringify(k)).join(',')}}})()`

const homeProbe = `(()=>{const st=s=>{const e=document.querySelector(s);if(!e)return null;const c=getComputedStyle(e);const b=e.getBoundingClientRect();return {fs:c.fontSize,fw:c.fontWeight,color:c.color,r:c.borderRadius,pad:c.padding,h:Math.round(b.height)}};
 return {gap:getComputedStyle(document.querySelector('.home')).gap, notice:st('.notice'), panel:st('.panel'), title:st('.panel__title'), row:st('.rank__row'), rankTitle:st('.rank__title'), meta:st('.rank__meta'), docOv:Math.round(document.documentElement.scrollWidth-innerWidth)}})()`

const postProbe = `(()=>{const st=s=>{const e=document.querySelector(s);if(!e)return null;const c=getComputedStyle(e);const b=e.getBoundingClientRect();return {fs:c.fontSize,fw:c.fontWeight,pad:c.padding,r:c.borderRadius,h:Math.round(b.height),w:Math.round(b.width)}};
 return {composePad:getComputedStyle(document.querySelector('.compose')).padding, editor:st('.editor'), title:st('.editor__title'), desc:st('.editor__desc'), label:st('.el-form-item__label'), input:st('.el-input__wrapper'), select:st('.el-select__wrapper'), textarea:st('.el-textarea__inner'), guide:st('.guide'), guideTitle:st('.guide__title'), guideLi:st('.guide__list li'), btn:st('.editor__actions .el-button'), docOv:Math.round(document.documentElement.scrollWidth-innerWidth)}})()`

const roomProbe = `(()=>{const st=s=>{const e=document.querySelector(s);if(!e)return null;const c=getComputedStyle(e);const b=e.getBoundingClientRect();return {fs:c.fontSize,fw:c.fontWeight,pad:c.padding,r:c.borderRadius,h:Math.round(b.height),w:Math.round(b.width)}};
 return {room:st('.room'), name:st('.room__name'), tag:st('.room__tag'), desc:st('.room__desc'), meta:st('.room__meta li'), booking:st('.booking'), btitle:st('.booking__title'), date:st('.date'), slot:st('.slot'), legend:st('.legend'), foot:st('.booking__foot'), submit:st('.booking__submit'), docOv:Math.round(document.documentElement.scrollWidth-innerWidth)}})()`

for (const [w,h] of [[1440,1000],[390,844]]) {
  await send('Emulation.setDeviceMetricsOverride',{width:w,height:h,deviceScaleFactor:1,mobile:w<=768})
  for (const [name,path,probe] of [['home','/',homeProbe],['create','/community/new',postProbe],['room','/rooms/25',roomProbe]]) {
    await send('Page.navigate',{url:`${BASE}${path}`}); await sleep(3000)
    console.log(w,name,JSON.stringify(await ev(probe)))
    await shot(`${OUT}/${name}-${w}.png`, w, Math.min(h,900))
  }
}

// Profile 预约表格
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})
await send('Page.navigate',{url:`${BASE}/profile`}); await sleep(2800)
await ev(`[...document.querySelectorAll('.side__item')].find(b=>b.textContent.includes('预约')).click()`)
await sleep(2200)
const tbl = await ev(`(()=>{const tb=document.querySelector('.rtable');const wrap=tb?.querySelector('.el-table__body-wrapper');const cells=[...tb.querySelectorAll('tbody tr')].slice(0,2).map(tr=>[...tr.querySelectorAll('td')].map(td=>{const c=td.querySelector('.cell');return {w:Math.round(td.getBoundingClientRect().width),sh:c.scrollHeight,ch:Math.round(c.getBoundingClientRect().height),txt:c.textContent.trim()}}));
 const heads=[...tb.querySelectorAll('th')].map(th=>th.textContent.trim()+':'+Math.round(th.getBoundingClientRect().width));
 return {wrapW:Math.round(wrap.clientWidth),wrapScroll:Math.round(wrap.scrollWidth),heads,cells}})()`)
console.log('table', JSON.stringify(tbl))
await shot(`${OUT}/profile-table-1440.png`,1440,900)
console.log('errors', errors.length, errors.slice(0,3))
ws.close();chrome.kill()
