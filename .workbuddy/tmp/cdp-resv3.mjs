import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9401
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-resv3'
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
  await sleep(1600)
}
const shot = async (name, w, h) => {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}
await send('Page.enable')
await send('Runtime.enable')

const cu = await (
  await fetch('http://127.0.0.1:8080/api/users/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'test', password: '123456' }),
  })
).json()

/* 桌面：表格操作列文案 */
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await goto(`${BASE}/login`)
await ev(`localStorage.setItem('c_access',${JSON.stringify(cu.data.accessToken)});localStorage.setItem('c_refresh',${JSON.stringify(cu.data.refreshToken)});`)
await goto(`${BASE}/profile?tab=reservation`)
await sleep(1000)
const table = await ev(`(()=>{
  const rows=Array.prototype.slice.call(document.querySelectorAll('.el-table__row'));
  return rows.map(function(tr){
    const cells=Array.prototype.slice.call(tr.querySelectorAll('td')).map(function(td){return td.innerText.replace(/\\s+/g,' ').trim()});
    const btn=tr.querySelector('.el-button');
    const hint=tr.querySelector('.cancel-hint');
    return {date:cells[2], slot:cells[3], status:cells[4], action: btn?btn.innerText.trim():(hint?hint.innerText.trim():'—')};
  });
})()`)
console.log('桌面表格', JSON.stringify(table))

/* 移动端：卡片脚部 */
await send('Emulation.setDeviceMetricsOverride', { width: 375, height: 812, deviceScaleFactor: 1, mobile: true })
await goto(`${BASE}/profile?tab=reservation`)
await sleep(1000)
console.log(
  '移动卡片',
  JSON.stringify(
    await ev(`(()=>Array.prototype.slice.call(document.querySelectorAll('.rcard')).map(function(c){
      const meta=c.querySelector('.rcard__meta').innerText.replace(/\\s+/g,' ').trim();
      const btn=c.querySelector('.el-button'); const hint=c.querySelector('.cancel-hint');
      return {meta:meta, action: btn?btn.innerText.trim():(hint?hint.innerText.trim():'—')};
    }))()`),
  ),
)
console.log('溢出', await ev('document.documentElement.scrollWidth-innerWidth'))
await shot('c-resv-mobile.png', 375, 812)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
