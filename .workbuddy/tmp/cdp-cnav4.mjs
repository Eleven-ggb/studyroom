import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9387
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-cnav4'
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
  await sleep(800)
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
    body: JSON.stringify({ username: 'stu001', password: 'pass123456' }),
  })
).json()

/* 移动端反馈页：无横向溢出 */
for (const w of [375, 768]) {
  await send('Emulation.setDeviceMetricsOverride', { width: w, height: 812, deviceScaleFactor: 2, mobile: true })
  await goto(`${BASE}/feedback`)
  console.log(
    `反馈页 ${w}`,
    JSON.stringify(
      await ev(`(()=>({overflow:document.documentElement.scrollWidth-innerWidth,
        cols:getComputedStyle(document.querySelector('.fb__grid')).gridTemplateColumns,
        cardW:Math.round(document.querySelector('.form-card').getBoundingClientRect().width)}))()`),
    ),
  )
}
await shot('c-nav-feedback-mobile.png', 375, 812)

/* 提交链路：C29 */
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await ev(`localStorage.setItem('c_access',${JSON.stringify(cu.data.accessToken)});localStorage.setItem('c_refresh',${JSON.stringify(cu.data.refreshToken)});`)
await goto(`${BASE}/feedback`)
await ev(`(()=>{const ta=document.querySelector('#fb-content');ta.value='导航重构自测：反馈中心提交链路验证';ta.dispatchEvent(new Event('input',{bubbles:true}));return true})()`)
await sleep(400)
console.log('填写后按钮禁用=', await ev(`document.querySelector('.form-card .el-button--primary').disabled`))
await ev(`document.querySelector('.form-card .el-button--primary').click()`)
await sleep(1800)
console.log(
  '提交后',
  JSON.stringify(
    await ev(`(()=>({toast:[...document.querySelectorAll('.el-message')].map(m=>m.textContent.trim()),count:document.querySelectorAll('.rec').length,
      first:document.querySelector('.rec__content')?.textContent.trim()||'',status:document.querySelector('.rec .el-tag')?.textContent.trim()||'',textarea:document.querySelector('#fb-content').value}))()`),
  ),
)
await shot('c-nav-feedback-submitted.png', 1440, 900)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
