/**
 * 最终 QA：高清截图 + tooltip + 卡片 hover 阴影 + 多页面回归
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9337
const BASE = 'http://127.0.0.1:5173'
const USER_DIR = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-qa'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'

fs.rmSync(USER_DIR, { recursive: true, force: true })
const chrome = spawn(CHROME, [
  '--headless=new',
  '--force-device-scale-factor=1',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=${USER_DIR}`,
  '--no-first-run',
  '--window-size=1440,900',
], { stdio: 'ignore' })

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
for (let i = 0; i < 60; i += 1) {
  try {
    if ((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok) break
  } catch { /* retry */ }
  await sleep(250)
}

const target = await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })).json()
const ws = new WebSocket(target.webSocketDebuggerUrl)
await new Promise((res, rej) => {
  ws.addEventListener('open', res, { once: true })
  ws.addEventListener('error', rej, { once: true })
})

let seq = 0
const pending = new Map()
const errors = []
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.id && pending.has(m.id)) {
    const { resolve, reject } = pending.get(m.id)
    pending.delete(m.id)
    m.error ? reject(new Error(m.error.message)) : resolve(m.result)
    return
  }
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') {
    errors.push(m.params.args.map((a) => a.value || a.description || a.type).join(' '))
  }
})
const send = (method, params = {}) => {
  const id = ++seq
  return new Promise((resolve, reject) => {
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
const ev = async (expression) => (await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => {
  await send('Page.navigate', { url })
  for (let i = 0; i < 80; i += 1) {
    await sleep(150)
    if (await ev('document.readyState === "complete"').catch(() => false)) return
  }
}
const shot = async (name, w = 1440, h = 900) => {
  const { data } = await send('Page.captureScreenshot', {
    format: 'png',
    captureBeyondViewport: true,
    clip: { x: 0, y: 0, width: w, height: h, scale: 1 },
  })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
  return name
}

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

await goto(`${BASE}/admin/login`)
const auth = await (await fetch('http://127.0.0.1:8080/api/admin/login', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ username: 'admin', password: 'admin123456' }),
})).json()
await ev(`localStorage.setItem('b_access', ${JSON.stringify(auth.data.accessToken)});
  localStorage.setItem('b_admin', ${JSON.stringify(JSON.stringify(auth.data))});
  localStorage.setItem('admin.sidebar.collapsed','0');`)

await goto(`${BASE}/admin/dashboard`)
await sleep(2000)

/* 顶栏垂直居中：看折叠按钮、面包屑、用户区的中心线 */
const header = await ev(`(() => {
  const h = document.querySelector('.admin-header').getBoundingClientRect();
  const mid = h.top + h.height / 2;
  const pick = (sel) => { const r = document.querySelector(sel).getBoundingClientRect(); return Math.round(r.top + r.height / 2 - mid); };
  return { toggle: pick('.admin-toggle'), crumb: pick('.admin-header__crumb'), user: pick('.admin-header__user'), date: pick('.admin-header__date') };
})()`)

/* 卡片 hover：阴影是否加深 */
const card = await ev(`(() => { const r = document.querySelector('.stat').getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2, before: getComputedStyle(document.querySelector('.stat')).boxShadow }; })()`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: card.x, y: card.y })
await sleep(450)
const cardHover = await ev(`getComputedStyle(document.querySelector('.stat')).boxShadow`)

await shot('b-admin-dashboard-1440.png')

/* 折叠 + tooltip（只匹配可见的深色 tooltip） */
await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(550)
const icon = await ev(`(() => { const r = document.querySelector('.admin-menu .el-menu-item').getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; })()`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: icon.x, y: icon.y })
await sleep(700)
const tooltip = await ev(`(() => {
  const list = [...document.querySelectorAll('.el-popper')].filter((el) => el.offsetParent !== null || getComputedStyle(el).display !== 'none');
  return list.map((el) => ({ text: el.textContent.trim(), cls: el.className })).filter((x) => x.text);
})()`)
await shot('b-admin-collapsed-1440.png')

/* 列表页回归：浅色侧栏 + 表格卡片 */
await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(400)
await goto(`${BASE}/admin/rooms`)
await sleep(1200)
await shot('b-admin-rooms-1440.png')
const rooms = await ev(`(() => ({
  sideW: Math.round(document.querySelector('.admin-side').getBoundingClientRect().width),
  rows: document.querySelectorAll('.el-table__row').length,
  overflowX: document.documentElement.scrollWidth - document.documentElement.clientWidth,
  filterShadow: getComputedStyle(document.querySelector('.filter')).boxShadow,
}))()`)

/* C 端导航未受影响 */
await goto(`${BASE}/`)
await sleep(1200)
await shot('c-home-after-restyle-1440.png', 1440, 820)

console.log(JSON.stringify({ header, cardShadow: { before: card.before, hover: cardHover }, tooltip, rooms, errors }, null, 2))
ws.close()
chrome.kill()
