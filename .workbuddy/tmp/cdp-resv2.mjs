import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9399
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-resv2'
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
  await sleep(1500)
}
const shot = async (name, w = 1440, h = 900) => {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width: w, height: h, scale: 1 } })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}
const rowsState = () =>
  ev(`(()=>[...document.querySelectorAll('.el-table__row')].map(tr=>{
    const cells=[...tr.querySelectorAll('td')].map(td=>td.innerText.replace(/\\s+/g,' ').trim());
    const btn=tr.querySelector('.el-button'), hint=tr.querySelector('.cancel-hint');
    return {date:cells[2], slot:cells[3], status:cells[4], action:btn?btn.innerText.trim():(hint?hint.innerText.trim():'—')}})())`)

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

const cu = await (
  await fetch('http://127.0.0.1:8080/api/users/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'test', password: '123456' }),
  })
).json()
await goto(`${BASE}/login`)
await ev(`localStorage.setItem('c_access',${JSON.stringify(cu.data.accessToken)});localStorage.setItem('c_refresh',${JSON.stringify(cu.data.refreshToken)});`)
await goto(`${BASE}/profile?tab=reservation`)
await sleep(1200)

/* 0. 服务端时钟是否真的生效（Date 头兜底） */
console.log(
  '服务端时钟',
  JSON.stringify(
    await ev(`(()=>{const s=document.querySelector('#app').__vue_app__.config.globalProperties.$pinia.state.value.system;
      return {serverTime:s.serverTime, driftMs:s.serverTimeAt?Date.now()-s.serverTimeAt:0, local:new Date().toString().slice(0,24)}})()`),
  ),
)

/* 1. 纯逻辑矩阵：注入不同的「当前时间」 */
console.log(
  '逻辑矩阵',
  JSON.stringify(
    await ev(`(async()=>{const m=await import('/src/utils/reservation.js');
      const slots=[{code:1,startTime:'08:00'},{code:2,startTime:'13:00'},{code:3,startTime:'18:00'}];
      const row=(slot,status=0)=>({reserveDate:'2026-11-28',timeSlot:slot,reserveStatus:status});
      const times=['2026-11-28T08:00:00','2026-11-28T11:00:00','2026-11-28T12:59:00','2026-11-28T13:00:00','2026-11-28T15:00:00','2026-11-28T17:59:00','2026-11-28T18:00:00','2026-11-28T23:00:00'];
      const out={};
      for(const t of times){out[t]=[2,3].map(sl=>m.cancelAvailability(row(sl),{timeSlots:slots,now:t}).cancelable?'可取消':'不可取消')}
      out['字典缺失']=m.cancelAvailability(row(2),{timeSlots:[],now:'2026-11-28T11:00:00'}).reason;
      out['已取消']=m.cancelAvailability(row(2,2),{timeSlots:slots,now:'2026-11-28T11:00:00'}).reason;
      return out})()`),
  ),
)

/* 2. 真实当前时间下的渲染 */
console.log('当前行', JSON.stringify(await rowsState()))
await shot('c-resv-now.png')

/* 3. 把服务端时钟注入 11:00，等一个 30s tick 让它重算 */
await ev(`(()=>{const s=document.querySelector('#app').__vue_app__.config.globalProperties.$pinia.state.value.system;
  s.serverTime='2026-11-28T11:00:00'; s.serverTimeAt=Date.now(); return true})()`)
await sleep(31000)
console.log('模拟 11:00', JSON.stringify(await rowsState()))
await shot('c-resv-1100.png')

/* 4. 再注入 15:00 */
await ev(`(()=>{const s=document.querySelector('#app').__vue_app__.config.globalProperties.$pinia.state.value.system;
  s.serverTime='2026-11-28T15:00:00'; s.serverTimeAt=Date.now(); return true})()`)
await sleep(31000)
console.log('模拟 15:00', JSON.stringify(await rowsState()))
await shot('c-resv-1500.png')

/* 5. 悬停提示文案 */
console.log(
  '提示',
  JSON.stringify(
    await ev(`(()=>{const hint=document.querySelector('.cancel-hint');return hint?{text:hint.innerText.trim(),title:hint.getAttribute('aria-describedby')||''}:null})()`),
  ),
)
console.log('错误', JSON.stringify(logs))
ws.close()
chrome.kill()
