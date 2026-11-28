import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9385
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-cnav3'
fs.rmSync(dir, { recursive: true, force: true })
const chrome = spawn(
  CHROME,
  ['--headless=new', '--force-device-scale-factor=1', `--remote-debugging-port=${PORT}`, `--user-data-dir=${dir}`, '--no-first-run', '--window-size=1440,900'],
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
  await sleep(800)
}
const shot = async (name, w, h) => {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}
await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

/* 详情页父级高亮截图：自习室详情 */
await goto(`${BASE}/`)
await ev(`localStorage.clear()`)
await goto(`${BASE}/rooms/1`)
await sleep(600)
console.log(
  '自习室详情',
  JSON.stringify(
    await ev(`(()=>{const a=document.querySelector('.c-nav__item.is-active');const s=getComputedStyle(a),b=getComputedStyle(a,'::after');return{label:a.textContent.trim(),color:s.color,underline:b.transform,width:b.width}})()`),
  ),
)
await shot('c-nav-detail-rooms.png', 1440, 560)

/* 切菜单：点击「交流论坛」后下划线迁移 */
await ev(`(()=>{const a=[...document.querySelectorAll('.c-nav__item')].find(x=>x.textContent.trim()==='交流论坛');a.click()})()`)
await sleep(1200)
console.log(
  '点击后',
  JSON.stringify(
    await ev(`(()=>({path:location.pathname,actives:[...document.querySelectorAll('.c-nav__item.is-active')].map(x=>x.textContent.trim())}))()`),
  ),
)

/* 抽屉最终态 */
await send('Emulation.setDeviceMetricsOverride', { width: 375, height: 812, deviceScaleFactor: 2, mobile: true })
await goto(`${BASE}/community/1`)
await ev(`document.querySelector('.c-burger').click()`)
await sleep(700)
await shot('c-nav-mobile-drawer3.png', 375, 812)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
