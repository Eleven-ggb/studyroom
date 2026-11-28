import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9381
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-cnav'
fs.rmSync(dir, { recursive: true, force: true })

const chrome = spawn(
  CHROME,
  [
    '--headless=new',
    '--force-device-scale-factor=1',
    `--remote-debugging-port=${PORT}`,
    `--user-data-dir=${dir}`,
    '--no-first-run',
    '--window-size=1440,900',
  ],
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
  if (m.method === 'Runtime.exceptionThrown')
    logs.push('EXC: ' + (m.params.exceptionDetails?.exception?.description || ''))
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
const ev = async (x) =>
  (await send('Runtime.evaluate', { expression: x, returnByValue: true, awaitPromise: true })).result.value
const goto = async (url) => {
  await send('Page.navigate', { url })
  for (let i = 0; i < 90; i++) {
    await sleep(150)
    if (await ev('document.readyState==="complete"').catch(() => false)) break
  }
  await sleep(800)
}
const shot = async (name, w = 1440, h = 900) => {
  const { data } = await send('Page.captureScreenshot', {
    format: 'png',
    captureBeyondViewport: true,
    clip: { x: 0, y: 0, width: w, height: h, scale: 1 },
  })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}
const navState = () =>
  ev(`(()=>[...document.querySelectorAll('.c-nav__item')].map(a=>{
    const s=getComputedStyle(a), b=getComputedStyle(a,'::after');
    return {t:a.textContent.trim(), active:a.classList.contains('is-active'), color:s.color, weight:s.fontWeight, bg:s.backgroundColor, underline:b.transform, uh:b.height}
  }))()`)

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

/* ---------- 1. 未登录：六个菜单 + 高亮 ---------- */
await goto(`${BASE}/`)
await ev(`localStorage.clear()`)
await goto(`${BASE}/`)

const pages = [
  ['/', '首页'],
  ['/rooms', '自习室'],
  ['/news', '自习室资讯'],
  ['/community', '交流论坛'],
  ['/feedback', '反馈中心'],
  ['/announcements', '公告信息'],
]
for (const [path, expect] of pages) {
  await goto(`${BASE}${path}`)
  const list = await navState()
  const actives = list.filter((i) => i.active).map((i) => i.t)
  const target = list.find((i) => i.t === expect)
  console.log(
    `菜单 ${path.padEnd(14)} 期望=${expect} 实际=[${actives.join(',')}] 命中=${actives.length === 1 && actives[0] === expect} 色=${target?.color} 粗=${target?.weight} 底=${target?.underline} 色块=${target?.bg}`,
  )
}

/* ---------- 2. 子页面父级高亮 ---------- */
const details = [
  ['/rooms/1', '自习室'],
  ['/news/1', '自习室资讯'],
  ['/community/1', '交流论坛'],
  ['/posts/1', '交流论坛'],
  ['/announcements/1', '公告信息'],
  ['/home', '首页'],
]
for (const [path, expect] of details) {
  await goto(`${BASE}${path}`)
  const list = await navState()
  const actives = list.filter((i) => i.active).map((i) => i.t)
  console.log(`详情 ${path.padEnd(18)} 期望=${expect} 实际=[${actives.join(',')}] 命中=${actives.length === 1 && actives[0] === expect}`)
}

/* ---------- 3. 未登录右侧 ---------- */
await goto(`${BASE}/feedback`)
console.log(
  '未登录右侧',
  JSON.stringify(
    await ev(`(()=>{const b=document.querySelector('.c-login');return b?{text:b.textContent.trim(),color:getComputedStyle(b).color,visible:b.offsetWidth>0}:null})()`),
  ),
)
await shot('c-nav-feedback-guest.png')

/* ---------- 4. 登录态：头像 + 下拉 + 退出 ---------- */
const cu = await (
  await fetch('http://127.0.0.1:8080/api/users/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'stu001', password: 'pass123456' }),
  })
).json()
await ev(
  `localStorage.setItem('c_access',${JSON.stringify(cu.data.accessToken)});localStorage.setItem('c_refresh',${JSON.stringify(cu.data.refreshToken)});`,
)
await goto(`${BASE}/`)
await sleep(700)
console.log(
  '已登录右侧',
  JSON.stringify(
    await ev(
      `(()=>{const u=document.querySelector('.c-user');return u?{name:u.querySelector('.c-user__name')?.textContent.trim(),avatar:!!u.querySelector('.c-user__avatar'),loginBtn:!!document.querySelector('.c-login')}:null})()`,
    ),
  ),
)
await shot('c-nav-home-user.png')

await ev(`document.querySelector('.c-user').click()`)
await sleep(600)
console.log(
  '下拉项',
  JSON.stringify(await ev(`[...document.querySelectorAll('.el-dropdown-menu__item')].map(x=>x.textContent.trim())`)),
)
await shot('c-nav-user-menu.png')
await ev(`document.body.click()`)
await sleep(300)

// 退出登录：C04
await goto(`${BASE}/feedback`)
await ev(`document.querySelector('.c-user').click()`)
await sleep(500)
const reqs = []
await send('Network.enable')
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.method === 'Network.requestWillBeSent') reqs.push(m.params.request.url)
})
await ev(`(()=>{const it=[...document.querySelectorAll('.el-dropdown-menu__item')].find(x=>x.textContent.includes('退出登录'));it.click();return true})()`)
await sleep(1600)
console.log(
  '退出后',
  JSON.stringify(
    await ev(
      `({url:location.pathname,token:localStorage.getItem('c_access')||'',loginBtn:!!document.querySelector('.c-login')})`,
    ),
  ),
)
console.log('C04 请求', reqs.filter((u) => u.includes('/users/logout')).join(' | ') || '未捕获')

/* ---------- 5. 移动端 ---------- */
await send('Emulation.setDeviceMetricsOverride', { width: 375, height: 812, deviceScaleFactor: 2, mobile: true })
await goto(`${BASE}/news`)
console.log(
  '375 顶栏',
  JSON.stringify(
    await ev(`(()=>{const nav=document.querySelector('.c-nav'),bg=document.querySelector('.c-burger'),lg=document.querySelector('.c-login');
      return {nav:getComputedStyle(nav).display,burger:getComputedStyle(bg).display,login:lg?getComputedStyle(lg).display:'-',overflowX:document.documentElement.scrollWidth>innerWidth}})()`),
  ),
)
await shot('c-nav-mobile-header.png', 375, 812)

await ev(`document.querySelector('.c-burger').click()`)
await sleep(700)
console.log(
  '移动抽屉',
  JSON.stringify(
    await ev(`(()=>{const items=[...document.querySelectorAll('.c-drawer__item')];
      return {count:items.length,labels:items.map(i=>i.querySelector('.c-drawer__label').textContent.trim()),active:items.filter(i=>i.classList.contains('is-active')).map(i=>i.querySelector('.c-drawer__label').textContent.trim()),w:Math.round(document.querySelector('.el-drawer').getBoundingClientRect().width)}})()`),
  ),
)
await shot('c-nav-mobile-drawer.png', 375, 812)

console.log('控制台错误', JSON.stringify(logs))
ws.close()
chrome.kill()
