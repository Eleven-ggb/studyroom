import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME='C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT=9371, BASE='http://127.0.0.1:5173', OUT='D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir='D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-alldlg'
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
await goto(`${BASE}/admin/login`)
const auth=await (await fetch('http://127.0.0.1:8080/api/admin/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:'admin123456'})})).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)

const cases=[
  ['/admin/admins','新增管理员'],
  ['/admin/announcements','新建公告'],
  ['/admin/categories','新增分类'],
  ['/admin/banners','新增轮播图'],
  ['/admin/rooms','新增自习室'],
  ['/admin/news','新建资讯'],
  ['/admin/rooms/1/seats','批量生成'],
]
const results={}
for(const [path,label] of cases){
  await goto(`${BASE}${path}`)
  const clicked=await ev(`(()=>{const b=[...document.querySelectorAll('.admin-content button')].find(x=>x.textContent.includes(${JSON.stringify(label)}));if(b){b.click();return true}return false})()`)
  await sleep(900)
  results[path]= clicked ? await check() : 'button not found: '+label
  await ev(`(()=>{const ov=[...document.querySelectorAll('.el-overlay')].find(o=>o.getBoundingClientRect().width>0);if(ov){const d=document.querySelector('.el-dialog');const close=d&&d.querySelector('.el-dialog__headerbtn');close?close.click():ov.click()}})()`)
  await sleep(500)
}
console.log('== B 端弹窗全量 ==');console.log(JSON.stringify(results,null,2))

// 1024 宽度下是否还有横滚
await send('Emulation.setDeviceMetricsOverride',{width:1024,height:768,deviceScaleFactor:1,mobile:false});await sleep(700)
await goto(`${BASE}/admin/rooms`)
console.log('== 1024 布局 ==', JSON.stringify(await ev(`(()=>({docW:document.documentElement.scrollWidth,clientW:document.documentElement.clientWidth,hScroll:document.documentElement.scrollWidth>document.documentElement.clientWidth,contentScrollable:document.querySelector('.admin-content').scrollHeight>document.querySelector('.admin-content').clientHeight}))()`)))
await shot('b-1024-layout-check.png',1024,768)

// C 端 profile 弹窗
const cu=await (await fetch('http://127.0.0.1:8080/api/users/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'stu001',password:'pass123456'})})).json()
console.log('C 端登录', cu.code===0?'ok':JSON.stringify(cu).slice(0,120))
await send('Emulation.setDeviceMetricsOverride',{width:1440,height:900,deviceScaleFactor:1,mobile:false})
if(cu.code===0){
  await ev(`localStorage.setItem('c_access',${JSON.stringify(cu.data.accessToken)})`)
  await goto(`${BASE}/profile`)
  await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('编辑资料'));if(b){b.click();return true}return false})()`)
  await sleep(900)
  console.log('== C 端编辑资料弹窗 ==', JSON.stringify(await check()))
  await shot('c-profile-dialog-fix.png')
}
await send('Emulation.setDeviceMetricsOverride',{width:375,height:812,deviceScaleFactor:1,mobile:true});await sleep(800)
await goto(`${BASE}/`)
console.log('== C 端 375 ==', JSON.stringify(await ev(`(()=>({overflow:document.documentElement.scrollWidth>document.documentElement.clientWidth,canScroll:(()=>{const b=scrollY;window.scrollTo(0,300);const a=scrollY;window.scrollTo(0,0);return a>b})()}))()`)))
console.log('errors',JSON.stringify(logs))
ws.close();chrome.kill()
