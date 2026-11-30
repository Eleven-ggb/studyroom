import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9417
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/.workbuddy/preview14'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-unify'
fs.mkdirSync(OUT, { recursive: true })
fs.rmSync(dir, { recursive: true, force: true })

const login = await (await fetch('http://127.0.0.1:8080/api/users/login', {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ username: 'uifit01', password: '123456' }),
})).json()
const token = login.data.accessToken
const refresh = login.data.refreshToken

const chrome = spawn(CHROME, ['--headless=new', '--force-device-scale-factor=1', `--remote-debugging-port=${PORT}`, `--user-data-dir=${dir}`, '--no-first-run', '--window-size=1440,1100'], { stdio: 'ignore' })
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
for (let i = 0; i < 60; i++) { try { if ((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok) break } catch {} await sleep(250) }
const t = await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })).json()
const ws = new WebSocket(t.webSocketDebuggerUrl)
await new Promise((r, j) => { ws.addEventListener('open', r, { once: true }); ws.addEventListener('error', j, { once: true }) })
let n = 0
const p = new Map()
const logs = []
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.method === 'Runtime.consoleAPICalled' && ['error'].includes(m.params.type)) logs.push(m.params.args.map((a) => a.value || a.description).join(' '))
  if (m.id && p.has(m.id)) { const { resolve, reject } = p.get(m.id); p.delete(m.id); m.error ? reject(new Error(m.error.message)) : resolve(m.result) }
})
const send = (method, params = {}) => { const id = ++n; return new Promise((resolve, reject) => { p.set(id, { resolve, reject }); ws.send(JSON.stringify({ id, method, params })) }) }
const ev = async (x) => (await send('Runtime.evaluate', { expression: x, returnByValue: true, awaitPromise: true })).result.value
await send('Page.enable'); await send('Runtime.enable')
await send('Page.addScriptToEvaluateOnNewDocument', {
  source: `try{localStorage.setItem('c_access','${token}');localStorage.setItem('c_refresh','${refresh}')}catch(e){}`,
})

async function go(path, w, h) {
  await send('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: 1, mobile: w <= 768 })
  await send('Page.navigate', { url: `${BASE}${path}` })
  await sleep(2800)
}
async function shot(name, w, h) {
  const s = await send('Page.captureScreenshot', { format: 'png', clip: { x: 0, y: 0, width: w, height: h, scale: 1 } })
  fs.writeFileSync(`${OUT}/${name}.png`, Buffer.from(s.data, 'base64'))
}

const annCss = `(() => {
  const q = (s) => document.querySelector(s)
  const cs = (s) => { const el = q(s); return el ? getComputedStyle(el) : null }
  const box = (s) => { const el = q(s); if (!el) return null; const r = el.getBoundingClientRect(); return { w: Math.round(r.width), h: Math.round(r.height), top: Math.round(r.top) } }
  const t = cs('.c-page-title'), sub = cs('.c-page-sub'), tb = cs('.toolbar'), it = cs('.item'), ti = cs('.item__title'), ex = cs('.item__excerpt'), dt = cs('.item__date')
  return {
    title: t && [t.fontSize, t.fontWeight, t.color],
    sub: sub && [sub.fontSize, sub.color, getComputedStyle(q('.c-page-sub')).marginTop],
    toolbarPad: tb && tb.padding,
    itemPad: it && it.padding,
    itemGap: it && it.gap,
    itemBorder: it && it.borderBottomColor,
    itemTitle: ti && [ti.fontSize, ti.fontWeight, ti.color],
    excerpt: ex && [ex.fontSize, ex.lineHeight, ex.color],
    date: dt && [dt.width, dt.height, dt.borderRadius],
    docOv: Math.round(document.documentElement.scrollWidth - window.innerWidth),
  }
})()`

const fbCss = `(() => {
  const q = (s) => document.querySelector(s)
  const cs = (s) => { const el = q(s); return el ? getComputedStyle(el) : null }
  const fc = cs('.form-card'), h2 = cs('.form-card__head h2'), lbl = cs('.field__label')
  const inp = q('.el-input__wrapper'), seg = q('.el-radio-button__inner'), btn = q('.form-card__foot .el-button')
  const rec = cs('.rec')
  return {
    formPad: fc && fc.padding,
    cardTitle: h2 && [h2.fontSize, h2.fontWeight],
    label: lbl && [lbl.fontSize, lbl.fontWeight, lbl.marginBottom],
    inputH: inp ? Math.round(inp.getBoundingClientRect().height) : 0,
    segH: seg ? Math.round(seg.getBoundingClientRect().height) : 0,
    segRadius: seg ? [getComputedStyle(seg).borderRadius, getComputedStyle(document.querySelector('.el-radio-button:last-child .el-radio-button__inner')).borderRadius] : null,
    btnH: btn ? Math.round(btn.getBoundingClientRect().height) : 0,
    fieldGap: (() => { const f = document.querySelectorAll('.field'); if (f.length < 2) return null; return Math.round(f[1].getBoundingClientRect().top - f[0].getBoundingClientRect().bottom) })(),
    recPad: rec && rec.padding,
    gridCols: cs('.fb__grid') && cs('.fb__grid').gridTemplateColumns,
    docOv: Math.round(document.documentElement.scrollWidth - window.innerWidth),
    loggedIn: !!document.querySelector('.form-card .field'),
    recCount: document.querySelectorAll('.rec').length,
  }
})()`

for (const [name, path, w, h] of [
  ['ann-1440', '/announcements', 1440, 1100],
  ['ann-390', '/announcements', 390, 844],
  ['fb-1440', '/feedback', 1440, 1100],
  ['fb-390', '/feedback', 390, 844],
]) {
  await go(path, w, h)
  const data = await ev(path === '/feedback' ? fbCss : annCss)
  await shot(name, w, h)
  console.log(name, JSON.stringify(data))
}
console.log('console errors:', logs.length ? logs.slice(0, 4) : 'none')
ws.close(); chrome.kill()
