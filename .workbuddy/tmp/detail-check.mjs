import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9451, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview18'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-detail'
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
const shot=async(f)=>{const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:1440,height:1000,scale:1}});fs.writeFileSync(f,Buffer.from(r.data,'base64'))}
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
const errors=[]
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')errors.push(m.params.args.map(a=>a.value||a.description).join(' '))})

const cases=[
  ['news','/news/10',`.reader__card`,`.reader__title`,`.reader__body p`],
  ['ann','/announcements/11',`.reader__card`,`.reader__title`,`.reader__body p`],
  ['post','/community/21',`.article`,`.article__title`,`.article__content p`],
  ['profile','/profile',`.cardbox`,`.content__head h1`,`.infolist dt`],
]
const probe = (card,title,body)=>`(()=>{
  const g=(s)=>{const e=document.querySelector(s);if(!e)return null;const c=getComputedStyle(e);const b=e.getBoundingClientRect();return {fs:c.fontSize,fw:c.fontWeight,color:c.color,r:c.borderRadius,pad:c.padding,h:Math.round(b.height),w:Math.round(b.width),lh:c.lineHeight,top:Math.round(b.top)}};
  const cardEl=document.querySelector('${card}');
  return {card:g('${card}'),title:g('${title}'),body:g('${body}'),
    gapToCard:cardEl?Math.round(cardEl.getBoundingClientRect().top - document.querySelector('${title}').getBoundingClientRect().bottom):null,
    docOv:Math.round(document.documentElement.scrollWidth-window.innerWidth)};
})()`

await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})
for (const [name,path,card,title,body] of cases) {
  await send('Page.navigate',{url:`${BASE}${path}`}); await sleep(2800)
  console.log(name, JSON.stringify(await ev(probe(card,title,body))))
  await shot(`${OUT}/${name}-1440.png`)
}
fs.mkdirSync(OUT,{recursive:true})
await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true})
for (const [name,path,card,title,body] of cases) {
  await send('Page.navigate',{url:`${BASE}${path}`}); await sleep(2600)
  console.log(name+'@390', JSON.stringify(await ev(probe(card,title,body))))
  const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:390,height:844,scale:1}})
  fs.writeFileSync(`${OUT}/${name}-390.png`,Buffer.from(r.data,'base64'))
}
console.log('consoleErrors', errors.length, errors.slice(0,3))
ws.close();chrome.kill()
