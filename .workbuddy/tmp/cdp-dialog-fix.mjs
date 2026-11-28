import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9365
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-dlgfix'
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
const goto = async (url) => { await send('Page.navigate', { url }); for (let i = 0; i < 90; i++) { await sleep(150); if (await ev('document.readyState==="complete"').catch(() => false)) break } await sleep(900) }
const shot = async (name, w = 1440, h = 900) => { const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } }); fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64')) }

const overlayInfo = () => ev(`(() => {
  const ov = document.querySelector('.el-overlay');
  if (!ov) return null;
  const r = ov.getBoundingClientRect();
  const root = document.querySelector('.admin-content > *');
  return {
    parent: ov.parentElement.tagName + '.' + (ov.parentElement.className || '').toString().slice(0, 40),
    rect: { x: Math.round(r.x), y: Math.round(r.y), w: Math.round(r.width), h: Math.round(r.height) },
    viewport: { w: innerWidth, h: innerHeight },
    fullScreen: Math.round(r.width) === innerWidth && Math.round(r.height) === innerHeight && r.x === 0 && r.y === 0,
    zIndex: getComputedStyle(ov).zIndex,
    pageRootTransform: root ? getComputedStyle(root).transform : null,
  };
})()`)

await send('Page.enable'); await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await goto(`${BASE}/admin/login`)
const auth = await (await fetch('http://127.0.0.1:8080/api/admin/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username: 'admin', password: 'admin123456' }) })).json()
await ev(`localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});localStorage.setItem('admin.sidebar.collapsed','0');`)

/* ---------- 1. 自习室「新增自习室」 ---------- */
await goto(`${BASE}/admin/rooms`)
await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('新增自习室'));b&&b.click();return !!b})()`)
await sleep(1000)
console.log('== 新增自习室 dialog ==', JSON.stringify(await overlayInfo(), null, 2))
await shot('b-fix-room-dialog.png')

/* ---------- 2. 滚动容器是否独立 ---------- */
console.log('== 滚动容器 ==', JSON.stringify(await ev(`(() => {
  const c = document.querySelector('.admin-content');
  return {
    windowScrollY: window.scrollY,
    docScrollable: document.documentElement.scrollHeight > innerHeight,
    contentScrollable: c.scrollHeight > c.clientHeight,
    contentH: c.clientHeight, contentScrollH: c.scrollHeight,
    bodyOverflow: getComputedStyle(document.body).overflowY,
  };
})()`), null, 2))

/* ---------- 3. 关闭后滚动到底，再开一次（验证滚动后不偏移） ---------- */
await ev(`document.querySelector('.el-overlay')?.click()`)
await sleep(600)
await ev(`document.querySelector('.admin-content').scrollTop = 300`)
await sleep(400)
await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('新增自习室'));b&&b.click()})()`)
await sleep(900)
console.log('== 滚动 300 后开弹窗 ==', JSON.stringify(await overlayInfo(), null, 2))
await ev(`document.querySelector('.el-overlay')?.click()`)
await sleep(500)

/* ---------- 4. MessageBox（删除确认） ---------- */
await goto(`${BASE}/admin/banners`)
await ev(`document.querySelector('.admin-content').scrollTop = 200`)
await sleep(400)
await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('删除'));b&&b.click()})()`)
await sleep(900)
console.log('== 删除确认 MessageBox ==', JSON.stringify(await overlayInfo(), null, 2))
await shot('b-fix-messagebox.png')
await ev(`(()=>{const b=[...document.querySelectorAll('.el-message-box__btns button')].find(x=>x.textContent.includes('取消'));b&&b.click()})()`)
await sleep(500)

/* ---------- 5. 其他页面抽查（资讯、座位管理弹窗） ---------- */
await goto(`${BASE}/admin/news`)
await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('新建资讯'));b&&b.click()})()`)
await sleep(900)
console.log('== 资讯弹窗 ==', JSON.stringify(await overlayInfo(), null, 2))
await ev(`document.querySelector('.el-overlay')?.click()`)
await sleep(500)

await goto(`${BASE}/admin/rooms/1/seats`)
await ev(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('批量生成'));b&&b.click()})()`)
await sleep(900)
console.log('== 座位批量生成弹窗 ==', JSON.stringify(await overlayInfo(), null, 2))
await shot('b-fix-seats-dialog.png')
await ev(`document.querySelector('.el-overlay')?.click()`)
await sleep(400)

/* ---------- 6. C 端回归 ---------- */
await goto(`${BASE}/`)
console.log('== C 端 ==', JSON.stringify(await ev(`(() => ({
  docScrollable: document.documentElement.scrollHeight > innerHeight,
  bodyH: Math.round(document.body.getBoundingClientRect().height),
  overflowX: document.documentElement.scrollWidth > document.documentElement.clientWidth,
  canScroll: (() => { window.scrollTo(0, 400); const y = window.scrollY; window.scrollTo(0, 0); return y > 0 })(),
}))()`), null, 2))
await shot('c-home-fix-check-1440.png')

/* ---------- 7. C 端 profile 弹窗 ---------- */
await goto(`${BASE}/login`)
await ev(`localStorage.setItem('c_access','invalid')`)

console.log('== errors ==', JSON.stringify(logs))
ws.close(); chrome.kill()
