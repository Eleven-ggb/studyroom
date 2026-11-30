import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe', PORT=9461, BASE='http://127.0.0.1:5173'
const OUT='D:/A-JavaLearn/studyRoom/.workbuddy/preview19'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-commgap'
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
const shot=async(f,h=800)=>{const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:1440,height:h,scale:1}});fs.writeFileSync(f,Buffer.from(r.data,'base64'))}
await send('Page.enable');await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument',{source:`try{localStorage.setItem('c_access','${login.data.accessToken}');localStorage.setItem('c_refresh','${login.data.refreshToken}')}catch(e){}`})
const errors=[]
ws.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')errors.push(m.params.args.map(a=>a.value||a.description).join(' '))})

const probe = `(()=>{
  const lb=document.querySelector('.listbox');
  const posts=[...document.querySelectorAll('.post')];
  const lbB=lb.getBoundingClientRect();
  const last=posts.length?posts[posts.length-1].getBoundingClientRect():null;
  const empty=document.querySelector('.el-empty');
  return {
    posts:posts.length,
    lbH:Math.round(lbB.height),
    lbScrollH:lb.scrollHeight,
    tailGap:last?Math.round(lbB.bottom-last.bottom):null,
    lastPadBottom:last?getComputedStyle(posts[posts.length-1]).paddingBottom:null,
    emptyPad:empty?getComputedStyle(empty).padding:null,
    emptyH:empty?Math.round(empty.getBoundingClientRect().height):null,
    docOv:Math.round(document.documentElement.scrollWidth-window.innerWidth)
  };
})()`

await send('Emulation.setDeviceMetricsOverride',{width:1440,height:1000,deviceScaleFactor:1,mobile:false})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(3000)
console.log('all', JSON.stringify(await ev(probe)))
await shot(`${OUT}/all-1440.png`)

for (const cat of ['经验分享','学习交流']) {
  await ev(`(()=>{const c=[...document.querySelectorAll('.chip')].find(e=>e.textContent.trim()==='${cat}');c.click()})()`)
  await sleep(2000)
  console.log(cat, JSON.stringify(await ev(probe)))
  await shot(`${OUT}/cat-${cat==='经验分享'?'exp':'study'}-1440.png`, 700)
}
// 空态
await ev(`(()=>{const i=document.querySelector('.toolbar .el-input__inner');const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(i,'zzzz');i.dispatchEvent(new Event('input',{bubbles:true}));})()`)
await sleep(300)
await ev(`[...document.querySelectorAll('.toolbar .el-button')].find(b=>b.textContent.includes('搜索')).click()`)
await sleep(2000)
console.log('empty', JSON.stringify(await ev(probe)))
await shot(`${OUT}/empty-1440.png`, 700)

await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true})
await send('Page.navigate',{url:`${BASE}/community`}); await sleep(2800)
await ev(`(()=>{const c=[...document.querySelectorAll('.chip')].find(e=>e.textContent.trim()==='经验分享');c.click()})()`)
await sleep(2000)
console.log('390', JSON.stringify(await ev(probe)))
const r=await send('Page.captureScreenshot',{format:'png',clip:{x:0,y:0,width:390,height:844,scale:1}})
fs.writeFileSync(`${OUT}/cat-exp-390.png`,Buffer.from(r.data,'base64'))
console.log('errors', errors.length, errors.slice(0,2))
ws.close();chrome.kill()
