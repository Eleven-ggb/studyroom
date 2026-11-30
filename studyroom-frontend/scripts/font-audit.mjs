/**
 * 字号审计 / 批量放大脚本（一次性工具，不参与构建）
 *
 * 用法：
 *   node scripts/font-audit.mjs           只统计，不改文件
 *   node scripts/font-audit.mjs --write   按映射表改写 <style> 块内的 font-size
 *
 * 为什么需要它：全站 400 余处 font-size 是硬编码 px，改 CSS 变量只影响
 * body 与 Element 组件，页面 scoped 样式不会跟着变，必须逐处抬档。
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { globSync } from 'node:fs'
import path from 'node:path'

const WRITE = process.argv.includes('--write')

/** 旧 px → 新 px。原则：微字抬到 12 下限，辅助抬到 14，正文抬到 15，标题跳到 21 */
const MAP = new Map([
  [9, 11],
  [10, 12],
  [10.5, 12],
  [11, 12],
  [11.5, 12],
  [12, 14], // 默认：辅助说明文字抬到 --font-size-sm
  [13, 14],
  [14, 15],
  [15, 16],
  [16, 17],
  [17, 18],
  [18, 21],
  [20, 22],
  [21, 22],
  [22, 24],
  [24, 26],
  [26, 28],
  [28, 30],
  [30, 32],
  [32, 36],
  [34, 38],
  [36, 40],
  [38, 42],
  [44, 48],
])

/**
 * 微信息例外：选择器名带这些词时，12/13 不往上抬到 14，
 * 否则 UID、时间戳、计数会和正文一样大，表格失去层级。
 */
const MICRO = /(uid|sub|meta|hint|count|badge|note|unit|tip|caption|mono|chip|dot|ver|date|time|tag)/i

/**
 * 图标尺寸豁免：el-icon / svg / 伪元素上的 font-size 是「图形尺寸」，
 * 不是文字层级。跟着文字抬档会让图标顶出侧栏行高、按钮里图标比字还大。
 */
const SKIP = /(icon|svg|::before|::after)/i

const files = globSync('src/**/*.vue').map((f) => f.replace(/\\/g, '/'))
let total = 0
const stat = new Map()
const changed = []

for (const file of files) {
  const origin = readFileSync(file, 'utf8')
  const lines = origin.split('\n')
  let inStyle = false
  let selector = ''
  let hits = 0

  const out = lines.map((line) => {
    if (/<style/.test(line)) inStyle = true
    if (/<\/style>/.test(line)) inStyle = false
    if (!inStyle) return line

    // 记录当前选择器（含 `{` 的行，且不是属性行）
    if (line.includes('{') && !/font-size/.test(line) && !/^\s*[\w-]+\s*:/.test(line)) {
      selector = line.trim()
    }

    // 图标 / 伪元素的字号是图形尺寸，不参与文字抬档
    if (SKIP.test(selector)) return line

    const m = line.match(/font-size:\s*([\d.]+)px/)
    if (!m) return line

    const from = Number(m[1])
    let to = MAP.get(from)
    if (to == null) return line

    // 微信息：12/13 不再上抬，保持紧凑
    if (MICRO.test(selector) && (from === 12 || from === 13)) to = Math.min(to, 13)

    if (to === from) return line
    hits += 1
    stat.set(`${from}→${to}`, (stat.get(`${from}→${to}`) || 0) + 1)
    return line.replace(`font-size: ${m[1]}px`, `font-size: ${to}px`)
  })

  if (hits) {
    total += hits
    changed.push(`${path.basename(file)}  ${hits}`)
    if (WRITE) writeFileSync(file, out.join('\n'), 'utf8')
  }
}

console.log(WRITE ? '=== 已改写 ===' : '=== 试算（未写盘）===')
console.log('命中文件', changed.length, '| 命中处数', total)
console.log('\n各档位：')
for (const [k, v] of [...stat.entries()].sort()) console.log(`  ${k}  x${v}`)
console.log('\n按文件：')
for (const c of changed.sort()) console.log('  ' + c)
