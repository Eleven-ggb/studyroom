import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9391
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-news'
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
const metrics = await ev(`(()=>{
  const rows=[...document.querySelectorAll('.item')];
  return rows.map(r=>{
    const s=r.getBoundingClientRect(), b=r.querySelector('.item__body').getBoundingClientRect(),
          th=r.querySelector('.item__thumb').getBoundingClientRect(), mt=r.querySelector('.item__meta').getBoundingClientRect(),
          ti=r.querySelector('.item__title'), ex=r.querySelector('.item__excerpt');
    const cs=getComputedStyle(ti), es=ex?getComputedStyle(ex):null;
    return {h:Math.round(s.height), bodyH:Math.round(b.height), thumb:Math.round(th.width)+'x'+Math.round(th.height),
      gap:Math.round(th.left-b.right), metaBottomDelta:Math.round(th.bottom-mt.bottom),
      title:cs.fontSize+'/'+cs.fontWeight+'/'+cs.color+'/clamp='+cs.webkitLineClamp,
      excerpt:es?es.fontSize+'/'+es.color+'/clamp='+es.webkitLineClamp:'-',
      metaFont:getComputedStyle(r.querySelector('.item__meta')).fontSize,
      metaColor:getComputedStyle(r.querySelector('.item__meta')).color,
      divider:getComputedStyle(r).borderBottomColor,
      ph:r.querySelector('.item__ph')?getComputedStyle(r.querySelector('.item__ph')).fontSize:'-',
      overflow:Math.round(th.scrollWidth-th.clientWidth)+'/'+Math.round(th.scrollHeight-th.clientHeight)}
  })})()`)
console.log('行数', metrics.length)
metrics.forEach((m, i) => console.log(i + 1, JSON.stringify(m)))
console.log('行高一致', new Set(metrics.map((m) => m.h)).size === 1, '横向溢出', await ev('document.documentElement.scrollWidth-innerWidth'))

/* 用 600×400 的图验证 object-fit：塞进第一个占位块 */
await ev(`(()=>{const th=document.querySelector('.item__thumb');th.innerHTML='';
  const img=document.createElement('img');img.className='item__img';
  img.src='data:image/svg+xml;utf8,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="600" height="400"><rect width="600" height="400" fill="#0ea5e9"/><text x="300" y="210" font-size="48" fill="white" text-anchor="middle">600x400</text></svg>');
  th.appendChild(img);return new Promise(r=>{img.onload=()=>r(true);img.onerror=()=>r(false)})})()`)
await sleep(400)
console.log(
  '图片适配',
  JSON.stringify(
    await ev(`(()=>{const img=document.querySelector('.item__img'),s=img.getBoundingClientRect(),cs=getComputedStyle(img);return{box:Math.round(s.width)+'x'+Math.round(s.height),fit:cs.objectFit,natural:img.naturalWidth+'x'+img.naturalHeight,thumbOverflow:getComputedStyle(img.closest('.item__thumb')).overflow,radius:getComputedStyle(img.closest('.item__thumb')).borderRadius}})()`),
  ),
)
await shot('c-news-list-1440.png', 1440, 1000)

/* 交互 */
await ev(`document.querySelector('.item').click()`)
await sleep(1000)
console.log('点击跳转', await ev('location.pathname'))

/* 移动端 */
await send('Emulation.setDeviceMetricsOverride', { width: 375, height: 812, deviceScaleFactor: 1, mobile: true })
await goto(`${BASE}/news`)
console.log(
  '375',
  JSON.stringify(
    await ev(`(()=>{const r=document.querySelector('.item'),th=document.querySelector('.item__thumb');return{thumb:getComputedStyle(th).display,rowH:Math.round(r.getBoundingClientRect().height),overflow:document.documentElement.scrollWidth-innerWidth,title:getComputedStyle(document.querySelector('.item__title')).fontSize}})()`),
  ),
)
await shot('c-news-list-375.png', 375, 812)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
