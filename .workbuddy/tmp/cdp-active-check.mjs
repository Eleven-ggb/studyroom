import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9349, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-act'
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
const goto=async url=>{await send('Page.navigate',{url});for(let i=0;i<90;i++){await sleep(150);if(await ev('document.readyState==="complete"').catch(()=>false))break}await sleep(800)}
const shot=async(name,w=1440,h=900)=>{const{data}=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{x:0,y:0,width:w,height:h,scale:1}});fs.writeFileSync(`${OUT}/${name}`,Buffer.from(data,'base64'))}
await send('Page.enable');await send('Runtime.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)

await goto(`${BASE}/admin/posts`)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:1200,y:760});await sleep(400)
console.log('== 展开态导轨 ==', JSON.stringify(await ev(`(()=>{
  const item=document.querySelector('.admin-menu .el-menu-item.is-active');
  const r=item.getBoundingClientRect(); const rail=getComputedStyle(item,'::before');
  const box=document.querySelector('.admin-menu').getBoundingClientRect();
  return {text:item.textContent.trim(), itemLeft:Math.round(r.left), menuLeft:Math.round(box.left), railLeft:rail.left, railW:rail.width, railH:rail.height, bg:getComputedStyle(item).backgroundColor};
})()`)))
await shot('b-admin-nav-expanded.png')

await ev(`document.querySelector('.admin-toggle').click()`);await sleep(900)
const box=await ev(`(()=>{const el=[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(e=>e.textContent.includes('内容运营'));const r=el.getBoundingClientRect();return {x:Math.round(r.left+r.width/2),y:Math.round(r.top+r.height/2)}})()`)
await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:box.x,y:box.y});await sleep(1000)
console.log('== flyout 可见项 ==', JSON.stringify(await ev(`(()=>{
  const pops=[...document.querySelectorAll('.el-menu--popup')];
  const vis=pops.filter(p=>p.getBoundingClientRect().width>0&&p.getBoundingClientRect().height>0);
  return vis.map(p=>{
    const act=p.querySelector('.el-menu-item.is-active');
    return {items:[...p.querySelectorAll('.el-menu-item')].map(i=>i.textContent.trim()),
      activeText:act?.textContent.trim()??null,
      activeBg:act?getComputedStyle(act).backgroundColor:null,
      activeColor:act?getComputedStyle(act).color:null,
      activeWeight:act?getComputedStyle(act).fontWeight:null};
  });
})()`),null,2))
await shot('b-admin-nav-flyout.png')

// C 端回归
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
await goto(`${BASE}/`)
console.log('== C 端 1440 ==', JSON.stringify(await ev(`(()=>({scrollW:document.documentElement.scrollWidth,clientW:document.documentElement.clientWidth,overflow:document.documentElement.scrollWidth>document.documentElement.clientWidth,navBg:getComputedStyle(document.querySelector('.c-nav')||document.body).backgroundColor}))()`)))
await shot('c-home-nav-check-1440.png')
await send('Emulation.setDeviceMetricsOverride',{width:375,height:812,deviceScaleFactor:1,mobile:true});await sleep(800)
console.log('== C 端 375 ==', JSON.stringify(await ev(`(()=>({scrollW:document.documentElement.scrollWidth,clientW:document.documentElement.clientWidth,overflow:document.documentElement.scrollWidth>document.documentElement.clientWidth}))()`)))
console.log('== errors ==',JSON.stringify(logs))
ws.close();chrome.kill()
