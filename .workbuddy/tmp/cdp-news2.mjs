import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9393
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-news2'
fs.rmSync(dir, { recursive: true, force: true })
const chrome = spawn(
  CHROME,
  ['--headless=new', '--force-device-scale-factor=1', `--remote-debugging-port=${PORT}`, `--user-data-dir=${dir}`, '--no-first-run', '--window-size=1440,1000'],
  { stdio: 'ignore' },
)
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
for (let i = 0; i < 60; i++) {
  try {
    if ((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok) break
  } catch {}
  await sleep(250)
}
const t = await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })).json()
const ws = new WebSocket(t.webSocketDebuggerUrl)
await new Promise((r, j) => {
  ws.addEventListener('open', r, { once: true })
  ws.addEventListener('error', j, { once: true })
})
let n = 0
const p = new Map()
const logs = []
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error')
    logs.push(m.params.args.map((a) => a.value ?? a.description).join(' '))
  if (m.id && p.has(m.id)) {
    const { resolve, reject } = p.get(m.id)
    p.delete(m.id)
    m.error ? reject(new Error(m.error.message)) : resolve(m.result)
  }
})
const send = (method, params = {}) => {
  const id = ++n
  return new Promise((resolve, reject) => {
    p.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
const ev = async (x) => (await send('Runtime.evaluate', { expression: x, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => {
  await send('Page.navigate', { url })
  for (let i = 0; i < 90; i++) {
    await sleep(150)
    if (await ev('document.readyState==="complete"').catch(() => false)) break
  }
  await sleep(900)
}
const shot = async (name, w, h) => {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}
await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1000, deviceScaleFactor: 1, mobile: false })
await goto(`${BASE}/news`)

/* 1. object-fit：注入带 scope 属性的真实比例图片 */
console.log(
  '图片',
  JSON.stringify(
    await ev(`(()=>{const li=document.querySelector('.item'), th=li.querySelector('.item__thumb');
      const scope=li.getAttributeNames().find(a=>a.startsWith('data-v'));
      th.innerHTML='';
      const img=document.createElement('img');img.className='item__img';if(scope)img.setAttribute(scope,'');
      img.src='data:image/svg+xml;utf8,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="600" height="400"><rect width="600" height="400" fill="#0ea5e9"/><circle cx="300" cy="200" r="90" fill="#fff"/></svg>');
      th.appendChild(img);
      return new Promise(r=>{img.onload=()=>{const s=img.getBoundingClientRect(),cs=getComputedStyle(img);
        r({box:Math.round(s.width)+'x'+Math.round(s.height),fit:cs.objectFit,natural:img.naturalWidth+'x'+img.naturalHeight,radius:getComputedStyle(th).borderRadius})};img.onerror=()=>r({err:true})})})()`),
  ),
)

/* 2. 超长标题 / 摘要：是否严格两行、行高不变 */
console.log(
  '长文',
  JSON.stringify(
    await ev(`(()=>{const r=document.querySelectorAll('.item')[1],ti=r.querySelector('.item__title'),ex=r.querySelector('.item__excerpt');
      ti.textContent='【超长标题自测】当标题特别特别长的时候，是否会被严格压缩在两行以内，而不是把整行卡片撑高到破坏列表节奏？'.repeat(3);
      ex.textContent='这是很长的摘要内容，用来验证两行截断是否生效。'.repeat(20);
      const s=r.getBoundingClientRect(),ts=ti.getBoundingClientRect(),es=ex.getBoundingClientRect();
      return {rowH:Math.round(s.height),titleH:Math.round(ts.height),excerptH:Math.round(es.height),lineH:getComputedStyle(ti).lineHeight,metaStill:!!r.querySelector('.item__meta')}})()`),
  ),
)
await shot('c-news-list-longtext.png', 1440, 1000)

/* 3. 中等宽度 */
for (const w of [1280, 1024, 900]) {
  await send('Emulation.setDeviceMetricsOverride', { width: w, height: 1000, deviceScaleFactor: 1, mobile: false })
  await goto(`${BASE}/news`)
  console.log(
    `宽 ${w}`,
    JSON.stringify(
      await ev(`(()=>{const r=document.querySelector('.item'),th=r.querySelector('.item__thumb');return{rowH:Math.round(r.getBoundingClientRect().height),thumb:Math.round(th.getBoundingClientRect().width)+'x'+Math.round(th.getBoundingClientRect().height),gap:Math.round(th.getBoundingClientRect().left-r.querySelector('.item__body').getBoundingClientRect().right),overflow:document.documentElement.scrollWidth-innerWidth}})()`),
    ),
  )
}
await shot('c-news-list-1024.png', 1024, 1000)

/* 4. 最后一行无分隔线 */
console.log(
  '末行',
  JSON.stringify(
    await ev(`(()=>{const rows=[...document.querySelectorAll('.item')],l=rows[rows.length-1];const cs=getComputedStyle(l);return{style:cs.borderBottomStyle,width:cs.borderBottomWidth,prev:getComputedStyle(rows[0]).borderBottomStyle}})()`),
  ),
)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
