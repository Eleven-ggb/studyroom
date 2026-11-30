import { spawn } from 'node:child_process'
const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9413
const BASE = 'http://127.0.0.1:5173'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-roomfix2'
const chrome = spawn(CHROME, ['--headless=new', '--force-device-scale-factor=1', `--remote-debugging-port=${PORT}`, `--user-data-dir=${dir}`, '--no-first-run', '--window-size=1440,1000'], { stdio: 'ignore' })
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
  if (m.method === 'Runtime.consoleAPICalled' && ['error', 'warning'].includes(m.params.type)) logs.push(m.params.args.map((a) => a.value || a.description).join(' '))
  if (m.id && p.has(m.id)) { const { resolve, reject } = p.get(m.id); p.delete(m.id); m.error ? reject(new Error(m.error.message)) : resolve(m.result) }
})
const send = (method, params = {}) => { const id = ++n; return new Promise((resolve, reject) => { p.set(id, { resolve, reject }); ws.send(JSON.stringify({ id, method, params })) }) }
const ev = async (x) => (await send('Runtime.evaluate', { expression: x, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => { await send('Page.navigate', { url }); await sleep(2600) }
await send('Page.enable')
await send('Runtime.enable')

const dump = `(() => {
  const card = document.querySelector('.roomcard')
  const body = card.querySelector('.roomcard__body')
  const kids = [...body.children].map(k => { const r = k.getBoundingClientRect(); return { cls: k.className, top: Math.round(r.top), h: Math.round(r.height) } })
  const b = body.getBoundingClientRect()
  return { bodyTop: Math.round(b.top), bodyH: Math.round(b.height), kids, sum: kids.reduce((a,k)=>a+k.h,0) }
})()`

for (const w of [1440, 1024, 390]) {
  await send('Emulation.setDeviceMetricsOverride', { width: w, height: 1000, deviceScaleFactor: 1, mobile: w <= 768 })
  await goto(`${BASE}/rooms`)
  console.log(w, JSON.stringify(await ev(dump)))
}
console.log('console issues:', logs.length ? logs.slice(0, 5) : 'none')
ws.close()
chrome.kill()
