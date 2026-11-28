/**
 * 细节验收：侧栏几何 / 激活导轨 / hover / 折叠居中 / 菜单滚动条
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9334
const BASE = 'http://127.0.0.1:5173'
const USER_DIR = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-ui2'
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
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.id && pending.has(m.id)) {
    const { resolve, reject } = pending.get(m.id)
    pending.delete(m.id)
    m.error ? reject(new Error(m.error.message)) : resolve(m.result)
  }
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
  for (let i = 0; i < 60; i += 1) {
    await sleep(150)
    if (await evaluate('document.readyState === "complete"').catch(() => false)) return
  }
}
const shot = async (name, clip) => {
  const { data } = await send('Page.captureScreenshot', {
    format: 'png',
    captureBeyondViewport: false,
    ...(clip ? { clip: { ...clip, scale: clip.scale || 2 } } : {}),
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
await evaluate(`localStorage.setItem('b_access', ${JSON.stringify(auth.data.accessToken)});
  localStorage.setItem('b_admin', ${JSON.stringify(JSON.stringify(auth.data))});
  localStorage.setItem('admin.sidebar.collapsed','0');`)

await goto(`${BASE}/admin/dashboard`)
await sleep(1800)

const detailScript = `(() => {
  const side = document.querySelector('.admin-side');
  const mark = document.querySelector('.admin-side__mark');
  const active = document.querySelector('.admin-menu .el-menu-item.is-active');
  const items = [...document.querySelectorAll('.admin-menu .el-menu-item')];
  const menu = document.querySelector('.admin-menu');
  const before = active ? getComputedStyle(active, '::before') : null;
  const sideRect = side.getBoundingClientRect();
  const markRect = mark.getBoundingClientRect();
  const activeRect = active.getBoundingClientRect();
  return {
    side: { w: Math.round(sideRect.width), bg: getComputedStyle(side).backgroundColor },
    mark: { left: Math.round(markRect.left - sideRect.left), w: Math.round(markRect.width), centerGap: Math.round((markRect.left - sideRect.left) - (sideRect.width - markRect.width) / 2) },
    active: { left: Math.round(activeRect.left - sideRect.left), w: Math.round(activeRect.width), bg: getComputedStyle(active).backgroundColor, color: getComputedStyle(active).color, weight: getComputedStyle(active).fontWeight },
    rail: before ? { width: before.width, height: before.height, bg: before.backgroundColor, left: before.left, content: before.content } : null,
    groupTitle: (() => { const t = document.querySelector('.admin-menu .el-menu-item-group__title'); return t ? getComputedStyle(t).display + '/' + t.textContent.trim() : null; })(),
    menuScroll: { scrollH: menu.scrollHeight, clientH: menu.clientHeight, bar: menu.offsetWidth - menu.clientWidth },
    itemCount: items.length,
    itemRects: items.slice(0, 3).map((el) => ({ text: el.textContent.trim(), left: Math.round(el.getBoundingClientRect().left - sideRect.left), w: Math.round(el.getBoundingClientRect().width) })),
  };
})()`

const expanded = await evaluate(detailScript)

/* hover 第二个菜单项，验证浅灰底 + 主色字 */
const second = await evaluate(`(() => { const el = [...document.querySelectorAll('.admin-menu .el-menu-item')][1]; const r = el.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; })()`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: second.x, y: second.y })
await sleep(300)
const hover = await evaluate(`(() => { const el = [...document.querySelectorAll('.admin-menu .el-menu-item')][1]; const cs = getComputedStyle(el); return { bg: cs.backgroundColor, color: cs.color }; })()`)
await shot('b-admin-sidebar-hover.png', { x: 0, y: 0, width: 240, height: 760 })

/* 折叠后：标记与图标是否居中、导轨位置 */
await evaluate(`document.querySelector('.admin-toggle').click()`)
await sleep(500)
const collapsed = await evaluate(detailScript)
const collapsedItems = await evaluate(`(() => {
  const side = document.querySelector('.admin-side').getBoundingClientRect();
  return [...document.querySelectorAll('.admin-menu .el-menu-item')].slice(0,3).map(el => {
    const r = el.getBoundingClientRect();
    const icon = el.querySelector('.el-icon').getBoundingClientRect();
    return { left: Math.round(r.left - side.left), w: Math.round(r.width), iconCenterGap: Math.round((icon.left + icon.width/2 - side.left) - side.width/2) };
  });
})()`)
await shot('b-admin-sidebar-collapsed.png', { x: 0, y: 0, width: 64, height: 760 })

/* 1024×768：菜单需要滚动时滚动条宽度 */
await evaluate(`document.querySelector('.admin-toggle').click()`)
await sleep(500)
await send('Emulation.setDeviceMetricsOverride', { width: 1024, height: 768, deviceScaleFactor: 1, mobile: false })
await sleep(600)
const at1024 = await evaluate(`(() => {
  const menu = document.querySelector('.admin-menu');
  const doc = document.documentElement;
  return {
    menuScrollH: menu.scrollHeight, menuClientH: menu.clientHeight,
    bar: menu.offsetWidth - menu.clientWidth,
    scrollbarCss: getComputedStyle(menu).scrollbarWidth,
    pageOverflowX: doc.scrollWidth - doc.clientWidth,
    pageClientW: doc.clientWidth,
  };
})()`)
await shot('b-admin-menu-scroll-1024.png', { x: 0, y: 0, width: 260, height: 768 })

console.log(JSON.stringify({ expanded, hover, collapsed, collapsedItems, at1024 }, null, 2))
ws.close()
chrome.kill()
