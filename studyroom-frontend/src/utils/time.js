/**
 * 时间工具：统一时区口径，并优先使用服务端时间
 *
 * 为什么不能直接用 dayjs()：
 *   取消截止、时段是否已开始、预约日期 D0~D6 都由服务端判定，客户端时钟
 *   快/慢几分钟就会出现「本地能点、服务端 2002/2006」的错位。接口响应若带
 *   serverTime，这里记录「服务端时刻 + 本地收到时刻」，之后用本地流逝量推算，
 *   得到与服务器一致、且持续走动的当前时间。
 *
 * 数据来源：Pinia stores/system.js 在创建时通过 registerServerTimeSource
 * 注册读取器（反向依赖，避免 utils <-> store 循环引用）。
 */
import dayjs from 'dayjs'

/** 日期格式 YYYY-MM-DD */
export const DATE_FORMAT = 'YYYY-MM-DD'
/** 时刻格式 HH:mm */
export const TIME_FORMAT = 'HH:mm'
/** 服务端日期时间格式 YYYY-MM-DDTHH:mm:ss */
export const DATETIME_FORMAT = 'YYYY-MM-DDTHH:mm:ss'
/** 展示用日期时间格式 */
export const DISPLAY_DATETIME = 'YYYY-MM-DD HH:mm'

/** @type {null | (() => ({ serverTime?: string, serverTimeAt?: number } | null))} */
let serverTimeSource = null

/**
 * 注册服务端时间读取器（由 stores/system.js 调用）
 * @param {() => ({ serverTime?: string, serverTimeAt?: number } | null)} source
 */
export function registerServerTimeSource(source) {
  serverTimeSource = typeof source === 'function' ? source : null
}

/**
 * 读取服务端时间快照并推算到此刻
 * @returns {{ base: import('dayjs').Dayjs, at: number } | null}
 */
function readServerClock() {
  if (!serverTimeSource) return null
  try {
    const snapshot = serverTimeSource()
    if (!snapshot || !snapshot.serverTime || !snapshot.serverTimeAt) return null
    const base = dayjs(snapshot.serverTime)
    if (!base.isValid()) return null
    return { base, at: snapshot.serverTimeAt }
  } catch {
    return null
  }
}

/**
 * 当前时间：优先服务端时间（快照 + 本地流逝量），无快照时回落本机时钟
 * @returns {import('dayjs').Dayjs}
 */
export function now() {
  const clock = readServerClock()
  if (!clock) return dayjs()
  return dayjs(clock.base.valueOf() + Math.max(0, Date.now() - clock.at))
}

/**
 * 合并「日期 + 时刻」为 dayjs 对象
 * 用 T 拼接成 ISO 形式，避开部分浏览器对 "YYYY-MM-DD HH:mm" 的解析差异
 * @param {string} dateStr YYYY-MM-DD
 * @param {string} timeStr HH:mm
 * @returns {import('dayjs').Dayjs | null} 入参非法时返回 null
 */
export function combineDateTime(dateStr, timeStr) {
  if (!dateStr || !timeStr) return null
  const value = dayjs(`${dateStr}T${timeStr}`)
  return value.isValid() ? value : null
}

/**
 * 当前时间是否早于「日期 + 时段开始时刻」
 * 用于取消预约的可行性提示（最终以后端 CAS 结果为准）
 * @param {string} dateStr YYYY-MM-DD
 * @param {string} startTime HH:mm
 * @returns {boolean} 入参非法时返回 false（视为不可操作，与后端一致）
 */
export function isBeforeNow(dateStr, startTime) {
  const target = combineDateTime(dateStr, startTime)
  if (!target) return false
  return now().isBefore(target)
}

/**
 * 格式化日期时间
 * @param {string|number|Date|null|undefined} value 日期 / 日期时间 / 时间戳
 * @param {string} [format=DISPLAY_DATETIME] 输出格式
 * @param {string} [fallback='—'] 空值兜底
 * @returns {string}
 */
export function dateTimeFormat(value, format = DISPLAY_DATETIME, fallback = '—') {
  if (value === null || value === undefined || value === '') return fallback
  const d = dayjs(value)
  return d.isValid() ? d.format(format) : fallback
}

/**
 * 格式化日期（YYYY-MM-DD）
 * @param {string|number|Date|null|undefined} value
 * @param {string} [fallback='—']
 * @returns {string}
 */
export function dateFormat(value, fallback = '—') {
  return dateTimeFormat(value, DATE_FORMAT, fallback)
}

/**
 * 今天的日期串（以服务端时间为准）
 * @returns {string} YYYY-MM-DD
 */
export function today() {
  return now().format(DATE_FORMAT)
}

/**
 * 解构日期串为「月 / 日」，用于卡片角标
 * @param {string} dateStr YYYY-MM-DD
 * @returns {{ month: string, day: string }}
 */
export function monthDay(dateStr) {
  const d = dayjs(dateStr)
  if (!d.isValid()) return { month: '--', day: '--' }
  return { month: d.format('MM'), day: d.format('DD') }
}
