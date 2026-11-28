/**
 * UI 验收：B 端侧栏折叠 / 滚动条 / 卡片样式
 * 用 CDP 驱动 headless Chrome，逐项量取几何与样式，最后出两张对比图。
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const PORT = 9333
const BASE = 'http://127.0.0.1:5173'
const USER_DIR = 'D:/A-JavaLearn/studyRoom/.workbuddy/tmp/chrome-ui'
const OUT = 'D:/A-JavaLearn/studyRoom/studyroom-frontend/docs'

fs.rmSync(USER_DIR, { recursive: true, force: true })

const chrome = spawn(
  CHROME,
  [
    '--headless=new',
    `--remote-debugging-port=${PORT}`,
    `--user-data-dir=${USER_DIR}`,
    '--no-first-run',
    '--no-default-browser-check',
    '--window-size=1440,900',
  ],
  { stdio: 'ignore' },
)

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function waitChrome() {
  for (let i = 0; i < 60; i += 1) {
    try {
      const res = await fetch(`http://127.0.0.1:${PORT}/json/version`)
      if (res.ok) return
    } catch {
      /* retry */
    }
    await sleep(250)
  }
  throw new Error('Chrome 未启动')
}

await waitChrome()

const target = await (
  await fetch(`http://127.0.0.1:${PORT}/json/new?about:blank`, { method: 'PUT' })
).json()

const ws = new WebSocket(target.webSocketDebuggerUrl)
await new Promise((resolve, reject) => {
  ws.addEventListener('open', resolve, { once: true })
  ws.addEventListener('error', reject, { once: true })
})

let seq = 0
const pending = new Map()
const consoleErrors = []

ws.addEventListener('message', (event) => {
  const msg = JSON.parse(event.data)
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(msg.error.message))
    else resolve(msg.result)
    return
  }
  if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
    consoleErrors.push(msg.params.args.map((a) => a.value || a.description || a.type).join(' '))
  }
  if (msg.method === 'Runtime.exceptionThrown') {
    consoleErrors.push(msg.params.exceptionDetails?.text || 'exception')
  }
})

function send(method, params = {}) {
  seq += 1
  const id = seq
  return new Promise((resolve, reject) => {
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
}

async function evaluate(expression) {
  const { result } = await send('Runtime.evaluate', {
    expression,
    returnByValue: true,
    awaitPromise: true,
  })
  return result.value
}

async function goto(url) {
  await send('Page.navigate', { url })
  for (let i = 0; i < 80; i += 1) {
    await sleep(150)
    const ready = await evaluate('document.readyState === "complete"').catch(() => false)
    if (ready) return
  }
}

async function shot(name) {
  const { data } = await send('Page.captureScreenshot', { format: 'png' })
  const file = `${OUT}/${name}`
  fs.writeFileSync(file, Buffer.from(data, 'base64'))
  return file
}

async function metrics(label) {
  return evaluate(`(() => {
    const side = document.querySelector('.admin-side');
    const menu = document.querySelector('.admin-menu');
    const main = document.querySelector('.admin-main');
    const header = document.querySelector('.admin-header');
    const doc = document.documentElement;
    const chart = document.querySelector('.chart--line canvas');
    const active = document.querySelector('.admin-menu .el-menu-item.is-active');
    const cs = (el) => (el ? getComputedStyle(el) : null);
    return {
      label: ${JSON.stringify(label)},
      sideWidth: side ? Math.round(side.getBoundingClientRect().width) : null,
      mainWidth: main ? Math.round(main.getBoundingClientRect().width) : null,
      headerHeight: header ? Math.round(header.getBoundingClientRect().height) : null,
      menuScrollHeight: menu ? menu.scrollHeight : null,
      menuClientHeight: menu ? menu.clientHeight : null,
      menuScrollbarWidth: menu ? menu.offsetWidth - menu.clientWidth : null,
      sidebarBg: side ? cs(side).backgroundColor : null,
      sidebarBorder: side ? cs(side).borderRightWidth + ' ' + cs(side).borderRightColor : null,
      collapsedClass: !!document.querySelector('.admin-menu.el-menu--collapse'),
      horizontalOverflow: doc.scrollWidth - doc.clientWidth,
      chartCanvasWidth: chart ? Math.round(chart.getBoundingClientRect().width) : null,
      activeBg: active ? cs(active).backgroundColor : null,
      activeColor: active ? cs(active).color : null,
      activeWeight: active ? cs(active).fontWeight : null,
      activeRail: active ? cs(active, '::before').width + ' / ' + cs(active, '::before').backgroundColor : null,
      headerBg: header ? cs(header).backgroundColor : null,
      headerBorder: header ? cs(header).borderBottomWidth + ' ' + cs(header).borderBottomColor : null,
      persisted: localStorage.getItem('admin.sidebar.collapsed'),
    };
  })()`)
}

await send('Page.enable')
await send('Runtime.enable')
await send('Emulation.setDeviceMetricsOverride', {
  width: 1440,
  height: 900,
  deviceScaleFactor: 1,
  mobile: false,
})

/* 1. 先把 B 端令牌写进 localStorage（等价正常登录后的状态） */
await goto(`${BASE}/admin/login`)
const auth = await (
  await fetch('http://127.0.0.1:8080/api/admin/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'admin', password: 'admin123456' }),
  })
).json()

await evaluate(
  `localStorage.setItem('b_access', ${JSON.stringify(auth.data.accessToken)});
   localStorage.setItem('b_admin', ${JSON.stringify(JSON.stringify(auth.data))});
   localStorage.setItem('admin.sidebar.collapsed', '0');`,
)

/* 2. 展开态：1440×900 */
await goto(`${BASE}/admin/dashboard`)
await sleep(2200)
const expanded = await metrics('expanded-1440x900')
const shotExpanded = await shot('b-admin-dashboard-1440.png')

/* 3. 折叠：量宽度变化 + 图表重排 + 持久化 */
await evaluate(`document.querySelector('.admin-toggle').click()`)
await sleep(600)
const collapsed = await metrics('collapsed-1440x900')
const shotCollapsed = await shot('b-admin-collapsed-1440.png')

/* 4. 刷新后是否记住折叠 */
await goto(`${BASE}/admin/dashboard`)
await sleep(1500)
const afterReload = await metrics('after-reload-1440x900')

/* 5. 再展开，检查 1024 最小宽度下是否有横向溢出 */
await evaluate(`document.querySelector('.admin-toggle').click()`)
await sleep(500)
await send('Emulation.setDeviceMetricsOverride', {
  width: 1024,
  height: 768,
  deviceScaleFactor: 1,
  mobile: false,
})
await sleep(500)
const at1024 = await metrics('expanded-1024x768')

await send('Emulation.setDeviceMetricsOverride', {
  width: 1440,
  height: 900,
  deviceScaleFactor: 1,
  mobile: false,
})
await sleep(300)
await shotExpanded

const result = { expanded, collapsed, afterReload, at1024, consoleErrors, shots: [shotExpanded, shotCollapsed] }
console.log(JSON.stringify(result, null, 2))

ws.close()
chrome.kill()
