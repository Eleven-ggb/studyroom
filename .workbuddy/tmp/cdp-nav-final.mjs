import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9347
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-final'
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
const goto = async (url) => { await send('Page.navigate', { url }); for (let i = 0; i < 90; i++) { await sleep(150); if (await ev('document.readyState==="complete"').catch(() => false)) break } await sleep(800) }
const shot = async (name, w = 1440, h = 900) => { const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } }); fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64')) }

await send('Page.enable'); await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await goto(`${BASE}/admin/login`)
const auth = await (await fetch('http://127.0.0.1:8080/api/admin/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username: 'admin', password: 'admin123456' }) })).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)

/* ---------- 展开态 ---------- */
await goto(`${BASE}/admin/posts`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: 1200, y: 760 })
await sleep(400)
await shot('b-admin-nav-expanded.png')

const metrics = await ev(`(() => {
  const side = document.querySelector('.admin-side');
  const sideBox = side.getBoundingClientRect();
  const sub = document.querySelector('.admin-menu .el-sub-menu.is-active');
  const title = sub.querySelector('.el-sub-menu__title');
  const item = document.querySelector('.admin-menu .el-menu-item.is-active');
  const icon = item.querySelector('.admin-menu__icon');
  const cs = getComputedStyle(item);
  const rail = getComputedStyle(item, '::before');
  const menu = document.querySelector('.admin-menu');
  return {
    sidebarW: Math.round(sideBox.width),
    borderRight: getComputedStyle(side).borderRight,
    titleFont: getComputedStyle(title).fontSize,
    titleColor: getComputedStyle(title).color,
    titleBg: getComputedStyle(title).backgroundColor,
    itemFont: cs.fontSize,
    itemBg: cs.backgroundColor,
    itemColor: cs.color,
    itemWeight: cs.fontWeight,
    itemPadLeft: cs.paddingLeft,
    railW: rail.width, railH: rail.height, railLeft: rail.left, railColor: rail.backgroundColor,
    railToSidebarEdge: Math.round(item.getBoundingClientRect().left - sideBox.left - 8),
    iconColor: getComputedStyle(icon).color,
    arrowVisible: (() => { const a = title.querySelector('.el-sub-menu__icon-arrow'); return a ? getComputedStyle(a).display !== 'none' : null })(),
    menuOverflow: menu.scrollHeight > menu.clientHeight,
    menuScrollbarW: menu.offsetWidth - menu.clientWidth,
  };
})()`)
console.log('== 展开态度量 ==')
console.log(JSON.stringify(metrics, null, 2))

/* ---------- 手风琴（点击另一个组） ---------- */
const clickSub = (label) => ev(`(()=>{const el=[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(e=>e.textContent.includes(${JSON.stringify(label)}));el.click();return true})()`)
await clickSub('系统信息管理')
await sleep(700)
console.log('== 点系统信息管理后 ==', JSON.stringify(await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim()+':'+e.classList.contains('is-opened'))`)))
await shot('b-admin-nav-accordion.png')

/* ---------- 折叠态 ---------- */
await clickSub('内容运营')
await sleep(500)
await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(1000)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: 1200, y: 760 })
await sleep(300)
await shot('b-admin-nav-collapsed.png')

const col = await ev(`(() => {
  const side = document.querySelector('.admin-side').getBoundingClientRect();
  const items = [...document.querySelectorAll('.admin-menu > .el-menu-item, .admin-menu > .el-sub-menu > .el-sub-menu__title')];
  const gaps = items.map(e => { const r = e.getBoundingClientRect(); return Math.round(r.left + r.width / 2 - side.left - side.width / 2) });
  const sub = document.querySelector('.admin-menu .el-sub-menu.is-active > .el-sub-menu__title');
  const cs = sub ? getComputedStyle(sub) : null;
  const rail = sub ? getComputedStyle(sub, '::before') : null;
  return {
    sideW: Math.round(side.width),
    iconCenterGaps: gaps,
    subActiveBg: cs?.backgroundColor ?? null,
    subActiveColor: cs?.color ?? null,
    subRail: rail ? { w: rail.width, h: rail.height, left: rail.left, bg: rail.backgroundColor } : null,
  };
})()`)
console.log('== 折叠态度量 ==')
console.log(JSON.stringify(col, null, 2))

/* ---------- flyout（hover 内容运营） ---------- */
const box = await ev(`(()=>{const el=[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(e=>e.textContent.includes('内容运营'));const r=el.getBoundingClientRect();return {x:Math.round(r.left+r.width/2),y:Math.round(r.top+r.height/2)}})()`)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: box.x, y: box.y })
await sleep(900)
console.log('== flyout 样式 ==', JSON.stringify(await ev(`(() => {
  const pop = document.querySelector('.el-menu--popup');
  if (!pop) return null;
  const wrap = pop.parentElement;
  const popper = wrap.closest('.el-popper');
  const act = pop.querySelector('.el-menu-item.is-active');
  const first = pop.querySelector('.el-menu-item');
  return {
    wrapPad: getComputedStyle(wrap).padding,
    popPad: getComputedStyle(pop).padding,
    popRadius: getComputedStyle(pop).borderRadius,
    popShadow: getComputedStyle(pop).boxShadow,
    popperRadius: popper ? getComputedStyle(popper).borderRadius : null,
    popperShadow: popper ? getComputedStyle(popper).boxShadow.slice(0, 44) : null,
    items: [...pop.querySelectorAll('.el-menu-item')].map(i => i.textContent.trim()),
    activeText: act?.textContent.trim() ?? null,
    activeBg: act ? getComputedStyle(act).backgroundColor : null,
    activeColor: act ? getComputedStyle(act).color : null,
    itemH: first ? getComputedStyle(first).height : null,
    itemRadius: first ? getComputedStyle(first).borderRadius : null,
  };
})()`), null, 2))
await shot('b-admin-nav-flyout.png')

/* ---------- 1024 最小宽度 ---------- */
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: 900, y: 700 })
await send('Emulation.setDeviceMetricsOverride', { width: 1024, height: 768, deviceScaleFactor: 1, mobile: false })
await sleep(1000)
await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(900)
console.log('== 1024 展开 ==', JSON.stringify(await ev(`(() => {
  const r = document.documentElement;
  const m = document.querySelector('.admin-menu');
  return {
    sideW: Math.round(document.querySelector('.admin-side').getBoundingClientRect().width),
    docScrollW: r.scrollWidth, clientW: r.clientWidth, hOverflow: r.scrollWidth > r.clientWidth,
    menuOverflow: m.scrollHeight > m.clientHeight,
    menuScrollbar: m.offsetWidth - m.clientWidth,
  };
})()`)))
await shot('b-admin-nav-1024.png', 1024, 768)

console.log('== errors ==', JSON.stringify(logs))
ws.close(); chrome.kill()
