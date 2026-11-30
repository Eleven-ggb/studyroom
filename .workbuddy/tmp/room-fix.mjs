import { spawn } from 'node:child_process'
import fs from 'node:fs'
const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9411
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/.workbuddy/preview13'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-roomfix'
fs.mkdirSync(OUT, { recursive: true })
fs.rmSync(dir, { recursive: true, force: true })
const chrome = spawn(CHROME, ['--headless=new', '--force-device-scale-factor=1', `--remote-debugging-port=${PORT}`, `--user-data-dir=${dir}`, '--no-first-run', '--window-size=1440,1000'], { stdio: 'ignore' })
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
for (let i = 0; i < 60; i++) { try { if ((await fetch(`http://127.0.0.1:${PORT}/json/version`)).ok) break } catch {} await sleep(250) }
const t = await (await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })).json()
const ws = new WebSocket(t.webSocketDebuggerUrl)
await new Promise((r, j) => { ws.addEventListener('open', r, { once: true }); ws.addEventListener('error', j, { once: true }) })
let n = 0
const p = new Map()
ws.addEventListener('message', (e) => { const m = JSON.parse(e.data); if (m.id && p.has(m.id)) { const { resolve, reject } = p.get(m.id); p.delete(m.id); m.error ? reject(new Error(m.error.message)) : resolve(m.result) } })
const send = (method, params = {}) => { const id = ++n; return new Promise((resolve, reject) => { p.set(id, { resolve, reject }); ws.send(JSON.stringify({ id, method, params })) }) }
const ev = async (x) => (await send('Runtime.evaluate', { expression: x, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => { await send('Page.navigate', { url }); await sleep(2600) }
await send('Page.enable')
await send('Runtime.enable')

const probe = `(() => {
  const grid = document.querySelector('.grid')
  const card = document.querySelector('.roomcard')
  const cover = document.querySelector('.roomcard__cover')
  const body = document.querySelector('.roomcard__body')
  const filter = document.querySelector('.filter')
  const cs = (el) => el ? getComputedStyle(el) : null
  const g = cs(grid), c = cs(card), cv = cs(cover), b = cs(body), f = cs(filter)
  return {
    count: document.querySelectorAll('.roomcard').length,
    gridCols: g ? g.gridTemplateColumns.split(' ').length : 0,
    gridColsVal: g ? g.gridTemplateColumns : null,
    gap: g ? g.gap : null,
    cardW: card ? Math.round(card.getBoundingClientRect().width) : 0,
    cardH: card ? Math.round(card.getBoundingClientRect().height) : 0,
    cardDir: c ? c.flexDirection : null,
    coverW: cover ? Math.round(cover.getBoundingClientRect().width) : 0,
    coverH: cover ? Math.round(cover.getBoundingClientRect().height) : 0,
    bodyPad: b ? b.padding : null,
    bodyGap: b ? b.gap : null,
    bodyDir: b ? b.flexDirection : null,
    filterDir: f ? f.flexDirection : null,
    filterOverflow: filter ? Math.round(filter.scrollWidth - filter.clientWidth) : 0,
    docOverflow: Math.round(document.documentElement.scrollWidth - window.innerWidth),
    btnH: (() => { const el = document.querySelector('.roomcard__book'); return el ? Math.round(el.getBoundingClientRect().height) : 0 })(),
  }
})()`

const sizes = [
  { w: 1440, h: 1100, name: '1440' },
  { w: 1024, h: 1000, name: '1024' },
  { w: 768, h: 1000, name: '768' },
  { w: 390, h: 844, name: '390' },
]

const report = {}
for (const s of sizes) {
  await send('Emulation.setDeviceMetricsOverride', { width: s.w, height: s.h, deviceScaleFactor: 1, mobile: s.w <= 768 })
  await goto(`${BASE}/rooms`)
  await sleep(1200)
  report[s.name] = await ev(probe)
  const shot = await send('Page.captureScreenshot', { format: 'png', clip: { x: 0, y: 0, width: s.w, height: s.h, scale: 1 } })
  fs.writeFileSync(`${OUT}/rooms-${s.name}.png`, Buffer.from(shot.data, 'base64'))
}
console.log(JSON.stringify(report, null, 2))
ws.close()
chrome.kill()
