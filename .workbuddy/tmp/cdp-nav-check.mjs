import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9341
const BASE = 'http://127.0.0.1:5173'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'
const dir = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-nav'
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
  { stdio: 'ignore' }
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
const pending = new Map()
const logs = []
ws.addEventListener('message', (e) => {
  const m = JSON.parse(e.data)
  if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') {
    logs.push(m.params.args.map((a) => a.value ?? a.description).join(' '))
  }
  if (m.method === 'Runtime.exceptionThrown') logs.push('EXC ' + m.params.exceptionDetails.text)
  if (m.id && pending.has(m.id)) {
    const { resolve, reject } = pending.get(m.id)
    pending.delete(m.id)
    m.error ? reject(new Error(m.error.message)) : resolve(m.result)
  }
})
const send = (method, params = {}) => {
  const id = ++n
  return new Promise((resolve, reject) => {
    pending.set(id, { resolve, reject })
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
  await sleep(700)
}
const shot = async (name, w = 1440, h = 900) => {
  const { data } = await send('Page.captureScreenshot', {
    format: 'png',
    captureBeyondViewport: true,
    clip: { x: 0, y: 0, width: w, height: h, scale: 1 },
  })
  fs.writeFileSync(`${OUT}/${name}`, Buffer.from(data, 'base64'))
}

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })

await goto(`${BASE}/admin/login`)
const auth = await (
  await fetch('http://127.0.0.1:8080/api/admin/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'admin', password: 'admin123456' }),
  })
).json()
await ev(
  `localStorage.setItem('b_access',${JSON.stringify(auth.data.accessToken)});
   localStorage.setItem('b_admin',${JSON.stringify(JSON.stringify(auth.data))});
   localStorage.setItem('admin.sidebar.collapsed','0');`
)

/* ---------- 1. 结构 ---------- */
await goto(`${BASE}/admin/dashboard`)
const structure = await ev(`(() => {
  const q = (s) => [...document.querySelectorAll(s)];
  return {
    topItems: q('.admin-menu > .el-menu-item').map(e => e.textContent.trim()),
    groups: q('.admin-menu > .el-sub-menu').map(e => ({
      title: e.querySelector('.el-sub-menu__title').textContent.trim(),
      opened: e.classList.contains('is-opened'),
      active: e.classList.contains('is-active'),
      children: [...e.querySelectorAll('.el-menu-item')].map(c => c.textContent.trim()),
    })),
    hasGroupTitle: !!document.querySelector('.el-menu-item-group__title'),
  };
})()`)
console.log('== 结构 ==')
console.log(JSON.stringify(structure, null, 2))

/* ---------- 2. 手风琴 ---------- */
const clickSub = async (label) =>
  ev(`(() => {
    const t=[...document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')].find(e=>e.textContent.includes(${JSON.stringify(label)}));
    t.click(); return true;
  })()`)

await clickSub('内容运营')
await sleep(700)
const afterOpenContent = await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim()+':'+e.classList.contains('is-opened'))`)
console.log('== 点击「内容运营」==', JSON.stringify(afterOpenContent))

await clickSub('自习室')
await sleep(700)
const afterOpenRoom = await ev(`[...document.querySelectorAll('.admin-menu > .el-sub-menu')].map(e=>e.querySelector('.el-sub-menu__title').textContent.trim()+':'+e.classList.contains('is-opened'))`)
console.log('== 点击「自习室」（应只留自习室展开）==', JSON.stringify(afterOpenRoom))

/* ---------- 3. 二级激活样式 ---------- */
await goto(`${BASE}/admin/posts`)
const activeStyle = await ev(`(() => {
  const item = document.querySelector('.admin-menu .el-menu-item.is-active');
  if (!item) return null;
  const cs = getComputedStyle(item);
  const before = getComputedStyle(item, '::before');
  const r = item.getBoundingClientRect();
  const parent = item.closest('.el-sub-menu');
  const pt = parent?.querySelector('.el-sub-menu__title');
  const box = document.querySelector('.admin-menu').getBoundingClientRect();
  return {
    text: item.textContent.trim(),
    bg: cs.backgroundColor,
    color: cs.color,
    weight: cs.fontWeight,
    paddingLeft: cs.paddingLeft,
    radius: cs.borderRadius,
    rail: { w: before.width, bg: before.backgroundColor, left: before.left, h: before.height },
    itemLeft: Math.round(r.left), menuLeft: Math.round(box.left),
    railOffsetFromSidebar: Math.round(r.left - box.left - 8),
    parentTitle: pt?.textContent.trim(),
    parentColor: pt ? getComputedStyle(pt).color : null,
    parentBg: pt ? getComputedStyle(pt).backgroundColor : null,
    parentOpened: parent?.classList.contains('is-opened'),
  };
})()`)
console.log('== 二级激活项 ==')
console.log(JSON.stringify(activeStyle, null, 2))

/* ---------- 4. 滚动条 ---------- */
const scrollbar = await ev(`(() => {
  const m = document.querySelector('.admin-menu');
  return { scrollH: m.scrollHeight, clientH: m.clientHeight, overflow: m.scrollHeight > m.clientHeight };
})()`)
console.log('== 菜单滚动 ==', JSON.stringify(scrollbar))

/* ---------- 5. 折叠 ---------- */
await ev(`document.querySelector('.admin-toggle').click()`)
await sleep(900)
const collapsed = await ev(`(() => {
  const side = document.querySelector('.admin-side').getBoundingClientRect();
  const menu = document.querySelector('.admin-menu');
  const icon = document.querySelector('.admin-menu > .el-menu-item .admin-menu__icon').getBoundingClientRect();
  const subIcon = document.querySelector('.admin-sub-icon');
  const titles = [...document.querySelectorAll('.admin-menu .el-sub-menu__title')];
  return {
    sideW: Math.round(side.width),
    isCollapseClass: menu.classList.contains('el-menu--collapse'),
    topItemIconCenterGap: Math.round(icon.left + icon.width/2 - side.left - side.width/2),
    subTitleCount: titles.length,
    subTitleTextVisible: titles.map(t => {
      const s = t.querySelector('span');
      return s ? getComputedStyle(s).display : 'no-span';
    }),
    collapsedFlag: localStorage.getItem('admin.sidebar.collapsed'),
  };
})()`)
console.log('== 折叠态 ==', JSON.stringify(collapsed, null, 2))
await shot('b-admin-nav-collapsed.png')

/* ---------- 6. 折叠态 flyout ---------- */
await ev(`document.querySelectorAll('.admin-menu > .el-sub-menu > .el-sub-menu__title')[0].click()`)
await sleep(600)
const popup = await ev(`(() => {
  const p = document.querySelector('.el-popper.el-menu--popup-container');
  if (!p) return null;
  const cs = getComputedStyle(p);
  const items = [...p.querySelectorAll('.el-menu-item')];
  const act = p.querySelector('.el-menu-item.is-active');
  return {
    bg: cs.backgroundColor,
    radius: cs.borderRadius,
    shadow: cs.boxShadow.slice(0, 40),
    items: items.map(i => i.textContent.trim()),
    activeText: act?.textContent.trim() || null,
    activeBg: act ? getComputedStyle(act).backgroundColor : null,
    activeColor: act ? getComputedStyle(act).color : null,
  };
})()`)
console.log('== 折叠态 flyout ==', JSON.stringify(popup, null, 2))
await shot('b-admin-nav-flyout.png')

/* ---------- 7. 折叠 + 路由跳转后状态保持 ---------- */
await ev(`(() => {
  const p = [...document.querySelectorAll('.el-popper.el-menu--popup-container .el-menu-item')].find(e=>e.textContent.includes('预约管理'));
  p?.click();
})()`)
await sleep(1500)
const afterNav = await ev(`(() => ({
  path: location.pathname,
  sideW: Math.round(document.querySelector('.admin-side').getBoundingClientRect().width),
  collapsedFlag: localStorage.getItem('admin.sidebar.collapsed'),
  activeText: document.querySelector('.admin-menu .el-menu-item.is-active')?.textContent.trim() ?? null,
  crumb: [...document.querySelectorAll('.el-breadcrumb__inner')].map(e=>e.textContent.trim()),
}))()`)
console.log('== 路由切换后 ==', JSON.stringify(afterNav, null, 2))

/* ---------- 8. 展开后台的截图 ---------- */
await goto(`${BASE}/admin/posts`)
await ev(`if(localStorage.getItem('admin.sidebar.collapsed')==='1') document.querySelector('.admin-toggle').click()`)
await sleep(900)
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: 1200, y: 700 })
await sleep(300)
await shot('b-admin-nav-expanded.png')

console.log('== console errors ==', JSON.stringify(logs))
ws.close()
chrome.kill()
