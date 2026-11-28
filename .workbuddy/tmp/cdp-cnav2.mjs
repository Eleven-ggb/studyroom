import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9383
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-cnav2'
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
  await sleep(700)
}
const shot = async (name, w, h) => {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}
await send('Page.enable')
await send('Runtime.enable')

/* 宽度扫描：顶栏不换行、不横向溢出 */
const cu = await (
  await fetch('http://127.0.0.1:8080/api/users/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'stu001', password: 'pass123456' }),
  })
).json()

for (const w of [1440, 1280, 1200, 1100, 1024, 960, 900, 820, 769, 768, 600, 375]) {
  await send('Emulation.setDeviceMetricsOverride', { width: w, height: 900, deviceScaleFactor: 1, mobile: w < 769 })
  await goto(`${BASE}/news`)
  const r = await ev(`(()=>{const h=document.querySelector('.c-header__inner'),nav=document.querySelector('.c-nav'),items=[...document.querySelectorAll('.c-nav__item')];
    const nr=nav.getBoundingClientRect(), last=items.length?items[items.length-1].getBoundingClientRect():null;
    return {headerH:Math.round(h.getBoundingClientRect().height), navDisp:getComputedStyle(nav).display,
      navW:Math.round(nr.width), itemsW:last?Math.round(last.right-nr.left):0,
      overflowX:document.documentElement.scrollWidth-innerWidth,
      headerOverflow:h.scrollWidth-h.clientWidth,
      wrap: items.length? new Set(items.map(i=>Math.round(i.getBoundingClientRect().top))).size : 0,
      burger:getComputedStyle(document.querySelector('.c-burger')).display,
      login:getComputedStyle(document.querySelector('.c-login')).display}})()`)
  console.log(String(w).padStart(4), JSON.stringify(r))
}

/* 登录态：反馈中心表单 */
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await ev(`localStorage.setItem('c_access',${JSON.stringify(cu.data.accessToken)});localStorage.setItem('c_refresh',${JSON.stringify(cu.data.refreshToken)});`)
await goto(`${BASE}/feedback`)
console.log(
  '登录反馈页',
  JSON.stringify(
    await ev(`(()=>({textarea:!!document.querySelector('#fb-content'),contact:document.querySelector('#fb-contact')?.value||'',types:[...document.querySelectorAll('.seg .el-radio-button__inner')].map(x=>x.textContent.trim()),submitDisabled:document.querySelector('.form-card .el-button--primary')?.disabled,records:document.querySelectorAll('.rec').length}))()`),
  ),
)
await shot('c-nav-feedback-user.png', 1440, 900)

/* 抽屉激活态特写 */
await send('Emulation.setDeviceMetricsOverride', { width: 375, height: 812, deviceScaleFactor: 2, mobile: true })
await goto(`${BASE}/community`)
await ev(`document.querySelector('.c-burger').click()`)
await sleep(700)
await shot('c-nav-mobile-drawer2.png', 375, 812)
console.log(
  '抽屉激活',
  JSON.stringify(
    await ev(`(()=>{const a=document.querySelector('.c-drawer__item.is-active');const s=getComputedStyle(a);return{label:a.textContent.replace(/\\s+/g,' ').trim(),shadow:s.boxShadow,bg:s.backgroundColor,color:s.color}})()`),
  ),
)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
