/**
 * UI 验收（最终版）：折叠动效 / 自适应 / 滚动条 / tooltip / 控制台错误
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9336
const BASE = 'http://127.0.0.1:5173'
const USER_DIR = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-final'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'

fs.rmSync(USER_DIR, { recursive: true, force: true })
const chrome = spawn(CHROME, [
  '--headless=new',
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
const consoleErrors = []
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.id && pending.has(m.id)) {
    const { resolve, reject } = pending.get(m.id)
    pending.delete(m.id)
    m.error ? reject(new Error(m.error.message)) : resolve(m.result)
    return
  }
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') {
    consoleErrors.push(m.params.args.map((a) => a.value || a.description || a.type).join(' '))
  }
  if (m.method === 'Runtime.exceptionThrown') consoleErrors.push(m.params.exceptionDetails?.text || 'exception')
})
const send = (method, params = {}) => {
  const id = ++seq
  return new Promise((resolve, reject) => {
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
const evaluate = async (expression) => (await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => {
  await send('Page.navigate', { url })
  for (let i = 0; i < 80; i += 1) {
    await sleep(150)
    if (await evaluate('document.readyState === "complete"').catch(() => false)) return
  }
}
const shot = async (name) => {
  const { data } = await send('Page.captureScreenshot', {
    format: 'png',
    captureBeyondViewport: true,
    clip: { x: 0, y: 0, width: 1440, height: 900, scale: 1 },
  })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}

const metrics = (label) => evaluate(`(() => {
  const side = document.querySelector('.admin-side');
  const menu = document.querySelector('.admin-menu');
  const main = document.querySelector('.admin-main');
  const header = document.querySelector('.admin-header');
  const chart = document.querySelector('.chart--line canvas');
  const doc = document.documentElement;
  return {
    label: ${JSON.stringify(label)},
    sideWidth: Math.round(side.getBoundingClientRect().width),
    mainWidth: Math.round(main.getBoundingClientRect().width),
    headerHeight: Math.round(header.getBoundingClientRect().height),
    menuBar: menu.offsetWidth - menu.clientWidth,
    menuScrollH: menu.scrollHeight,
    menuClientH: menu.clientHeight,
    overflowX: doc.scrollWidth - doc.clientWidth,
    chartW: chart ? Math.round(chart.getBoundingClientRect().width) : null,
    collapsed: document.querySelector('.admin-menu').classList.contains('el-menu--collapse'),
    persisted: localStorage.getItem('admin.sidebar.collapsed'),
  };
})()`)

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

await goto(`${BASE}/admin/login`)
const auth = await (await fetch('http://127.0.0.1:8080/api/admin/login', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ username: 'admin', password: 'admin123456' }),
})).json()
await evaluate(`localStorage.setItem('b_access', ${JSON.stringify(auth.data.accessToken)});
  localStorage.setItem('b_admin', ${JSON.stringify(JSON.stringify(auth.data))});
  localStorage.setItem('admin.sidebar.collapsed','0');`)

await goto(`${BASE}/admin/dashboard`)
await sleep(2000)
const expanded = await metrics('expanded')
await shot('b-admin-dashboard-1440.png')

/* 折叠：点击后 120ms 取一次宽度，验证是平滑过渡而不是瞬切 */
const transition = await evaluate(`(async () => {
  const side = document.querySelector('.admin-side');
  const start = side.getBoundingClientRect().width;
  document.querySelector('.admin-toggle').click();
  await new Promise(r => setTimeout(r, 120));
  const mid = side.getBoundingClientRect().width;
  await new Promise(r => setTimeout(r, 500));
  const end = side.getBoundingClientRect().width;
  return { start: Math.round(start), mid: Math.round(mid), end: Math.round(end) };
})()`)
const collapsed = await metrics('collapsed')
await shot('b-admin-collapsed-1440.png')

/* 折叠态 hover 第一个图标，验证 tooltip 文案 */
const icon = await evaluate(`(() => { const el = document.querySelector('.admin-menu .el-menu-item'); const r = el.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; })()`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: icon.x, y: icon.y })
await sleep(600)
const tooltip = await evaluate(`(() => { const popper = document.querySelector('.el-popper'); return popper ? popper.textContent.trim() : null; })()`)

/* 刷新后保持折叠 */
await goto(`${BASE}/admin/dashboard`)
await sleep(1200)
const afterReload = await metrics('after-reload')

/* 1024 最小宽度 */
await send('Emulation.setDeviceMetricsOverride', { width: 1024, height: 768, deviceScaleFactor: 1, mobile: false })
await sleep(500)
const at1024Collapsed = await metrics('1024-collapsed')
await evaluate(`document.querySelector('.admin-toggle').click()`)
await sleep(600)
const at1024Expanded = await metrics('1024-expanded')

console.log(JSON.stringify({ expanded, transition, collapsed, tooltip, afterReload, at1024Collapsed, at1024Expanded, consoleErrors }, null, 2))
ws.close()
chrome.kill()
