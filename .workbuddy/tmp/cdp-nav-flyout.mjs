import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9343
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-nav2'
fs.rmSync(dir, { recursive: true, force: true })

const chrome = spawn(
  CHROME,
  ['--headless=new', '--force-device-scale-factor=1', `--remote-debugging-port=${PORT}`, `--user-data-dir=${dir}`, '--no-first-run', '--window-size=1440,900'],
  { stdio: 'ignore' }
)
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
for (let i = 0; i < 60; i++) {
  try { if ((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok) break } catch {}
  await sleep(250)
}
const t = await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })).json()
const ws = new WebSocket(t.webSocketDebuggerUrl)
await new Promise((r, j) => { ws.addEventListener('open', r, { once: true }); ws.addEventListener('error', j, { once: true }) })
let n = 0
const pending = new Map()
const logs = []
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') logs.push(m.params.args.map((a) => a.value ?? a.description).join(' '))
  if (m.id && pending.has(m.id)) { const { resolve, reject } = pending.get(m.id); pending.delete(m.id); m.error ? reject(new Error(m.error.message)) : resolve(m.result) }
})
const send = (method, params = {}) => { const id = ++n; return new Promise((resolve, reject) => { pending.set(id, { resolve, reject }); ws.send(JSON.stringify({ id, method, params })) }) }
const ev = async (x) => (await send('Runtime.evaluate', { expression: x, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => { await send('Page.navigate', { url }); for (let i = 0; i < 90; i++) { await sleep(150); if (await ev('document.readyState==="complete"').catch(() => false)) break } await sleep(700) }
const shot = async (name) => { const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: 1440, height: 900, scale: 1 } }); fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64')) }

await send('Page.enable'); await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await goto(`${BASE}/admin/login`)
const auth = await (await fetch('http://127.0.0.1:8080/api/admin/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username: 'admin', password: 'admin123456' }) })).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)

await goto(`${BASE}/admin/posts`)
await sleep(900)

// 展开态先看高亮归属，再折叠
console.log('== 展开态高亮 ==', JSON.stringify(await ev(`(() => {
  const q = s => [...document.querySelectorAll(s)];
  return {
    items: q('.admin-menu .el-menu-item.is-active').map(e => e.textContent.trim()),
    subs: q('.admin-menu .el-sub-menu.is-active').map(e => e.querySelector('.el-sub-menu__title').textContent.trim()),
    opened: q('.admin-menu .el-sub-menu.is-opened').map(e => e.querySelector('.el-sub-menu__title').textContent.trim()),
  };
})()`)))

await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(900)
console.log('== 折叠后高亮 ==', JSON.stringify(await ev(`(() => {
  const q = s => [...document.querySelectorAll(s)];
  return {
    items: q('.admin-menu .el-menu-item.is-active').map(e => e.textContent.trim()),
    subs: q('.admin-menu .el-sub-menu.is-active').map(e => e.querySelector('.el-sub-menu__title').textContent.trim()),
    hiddenInline: q('.admin-menu .el-menu--inline').map(e => getComputedStyle(e).display),
  };
})()`)))

await shot('b-admin-nav-collapsed.png')

// hover 第一个 sub-menu 图标触发 flyout
const box = await ev(`(() => {
  const el = document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')[0];
  const r = el.getBoundingClientRect();
  return { x: Math.round(r.left + r.width / 2), y: Math.round(r.top + r.height / 2) };
})()`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: box.x, y: box.y })
await sleep(900)
const popup = await ev(`(() => {
  const all = [...document.querySelectorAll('.el-popper')].filter(p => p.offsetParent !== null || getComputedStyle(p).visibility === 'visible');
  const p = all.find(p => p.querySelector('.el-menu--popup'));
  if (!p) return { found: false, poppers: all.map(x => x.className) };
  const cs = getComputedStyle(p);
  const pop = p.querySelector('.el-menu--popup');
  const act = p.querySelector('.el-menu-item.is-active');
  const first = p.querySelector('.el-menu-item');
  return {
    found: true,
    cls: p.className,
    bg: cs.backgroundColor, radius: cs.borderRadius, padding: cs.padding, border: cs.borderTopWidth + ' ' + cs.borderTopColor,
    shadow: cs.boxShadow.slice(0, 46),
    popBg: getComputedStyle(pop).backgroundColor,
    items: [...p.querySelectorAll('.el-menu-item')].map(i => i.textContent.trim()),
    activeText: act?.textContent.trim() ?? null,
    activeBg: act ? getComputedStyle(act).backgroundColor : null,
    firstPadLeft: first ? getComputedStyle(first).paddingLeft : null,
  };
})()`)
console.log('== flyout ==', JSON.stringify(popup, null, 2))
await shot('b-admin-nav-flyout.png')

// 折叠态下点 flyout 内条目 -> 跳转并保持折叠
await ev(`(() => { const p=[...document.querySelectorAll('.el-menu--popup .el-menu-item')].find(e=>e.textContent.includes('预约管理')); p && p.click(); })()`)
await sleep(1600)
console.log('== 跳转后 ==', JSON.stringify(await ev(`(() => ({
  path: location.pathname,
  sideW: Math.round(document.querySelector('.admin-side').getBoundingClientRect().width),
  flag: localStorage.getItem('admin.sidebar.collapsed'),
  activeText: [...document.querySelectorAll('.admin-menu .el-menu-item.is-active')].map(e=>e.textContent.trim()),
  crumb: [...document.querySelectorAll('.el-breadcrumb__inner')].map(e=>e.textContent.trim()),
}))()`), null, 2))

// 展开后应自动展开当前分组
await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(1000)
console.log('== 展开回位 ==', JSON.stringify(await ev(`(() => ({
  sideW: Math.round(document.querySelector('.admin-side').getBoundingClientRect().width),
  opened: [...document.querySelectorAll('.admin-menu .el-sub-menu.is-opened')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim()),
  active: [...document.querySelectorAll('.admin-menu .el-menu-item.is-active')].map(e=>e.textContent.trim()),
}))()`), null, 2))
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: 1300, y: 740 })
await sleep(300)
await shot('b-admin-nav-expanded.png')

console.log('== errors ==', JSON.stringify(logs))
ws.close(); chrome.kill()
