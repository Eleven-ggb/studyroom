/**
 * 预约展示规则：能否取消 / 能否签到 / 能否代核销
 *
 * 口径与后端严格一致（接口文档 V1.4）：
 *   取消 C17     「待使用」且 `当前时间 < 预约日 + 时段开始时刻`
 *   签到 C32     「待使用」且 `startTime ≤ 当前时间 ≤ startTime + 30 分钟`
 *   代核销 B52   「待使用」且 `startTime ≤ 当前时间 ≤ endTime`（不受 30 分钟窗口约束）
 *
 * 三者下界都是 startTime，只是上界不同（开始前 / 30 分钟 / 时段结束）——
 * 这也是「未到签到时间 2008」由两端共用、「已过签到时间 2009」按端分化的原因。
 *
 * 时段起止一律取自 C09 字典，不在前端写死：08:00 / 13:00 / 18:00 只是当前数据。
 */
import dayjs from 'dayjs'

/**
 * 用户自助签到的宽限期（分钟）
 *
 * PRD 1.3 把它定为业务常量「签到宽限期 30 分钟」，字典里没有、接口也不下发，
 * 因此只能在前端镜像一份。若产品调整，必须同时改后端
 * {@code ReserveTimeRules.CHECK_IN_GRACE_MINUTES} 与本文，否则会出现
 * 「按钮能点但后端返 2009」的错位。
 */
export const CHECK_IN_GRACE_MINUTES = 30

/**
 * 取时段字典项（含开始与结束时刻）
 * @param {number|string} timeSlot 预约行的 timeSlot（1/2/3）
 * @param {Array<{code:number, startTime:string, endTime:string}>} timeSlots C09 字典
 * @returns {{ code:number, name?:string, startTime:string, endTime:string } | null}
 */
export function resolveSlot(timeSlot, timeSlots = []) {
  if (timeSlot === null || timeSlot === undefined) return null
  const target = Number(timeSlot)
  if (!Number.isFinite(target)) return null
  return (timeSlots || []).find((item) => Number(item?.code) === target) || null
}

/**
 * 从时段字典里取开始时刻
 * @param {number|string} timeSlot
 * @param {Array<{code:number, startTime:string}>} [timeSlots] C09 字典
 * @returns {string} 'HH:mm'，取不到返回空串
 */
export function resolveSlotStart(timeSlot, timeSlots = []) {
  return resolveSlot(timeSlot, timeSlots)?.startTime || ''
}

/**
 * 从时段字典里取结束时刻
 * @param {number|string} timeSlot
 * @param {Array<{code:number, endTime:string}>} [timeSlots] C09 字典
 * @returns {string} 'HH:mm'，取不到返回空串
 */
export function resolveSlotEnd(timeSlot, timeSlots = []) {
  return resolveSlot(timeSlot, timeSlots)?.endTime || ''
}

/**
 * 把一行预约换算成时间轴：开始 / 签到截止 / 时段结束
 *
 * @param {object} row 预约行（reserveDate / timeSlot）
 * @param {Array} timeSlots C09 时段字典
 * @returns {{
 *   state: 'ok'|'dictionary-missing'|'invalid-date',
 *   startTime: string, endTime: string, deadlineText: string, endText: string,
 *   startAt: import('dayjs').Dayjs|null,
 *   deadlineAt: import('dayjs').Dayjs|null,
 *   endAt: import('dayjs').Dayjs|null
 * }}
 */
export function slotTimeline(row, timeSlots = []) {
  const empty = {
    state: 'dictionary-missing',
    startTime: '',
    endTime: '',
    deadlineText: '',
    endText: '',
    startAt: null,
    deadlineAt: null,
    endAt: null,
  }

  const slot = resolveSlot(row?.timeSlot, timeSlots)
  if (!slot?.startTime) return empty

  // 用 T 拼接成 ISO 形式，避开部分浏览器对 "YYYY-MM-DD HH:mm" 的解析差异
  const startAt = dayjs(`${row?.reserveDate}T${slot.startTime}`)
  if (!startAt.isValid()) return { ...empty, state: 'invalid-date', startTime: slot.startTime }

  const deadlineAt = startAt.add(CHECK_IN_GRACE_MINUTES, 'minute')
  // endTime 缺失时退回「开始 + 宽限期」，至少不会把 endAt 算成 null 后误判
  const endAt = slot.endTime ? dayjs(`${row?.reserveDate}T${slot.endTime}`) : null

  return {
    state: 'ok',
    startTime: slot.startTime,
    endTime: slot.endTime || '',
    deadlineText: deadlineAt.format('HH:mm'),
    endText: endAt?.isValid() ? endAt.format('HH:mm') : '',
    startAt,
    deadlineAt,
    endAt: endAt?.isValid() ? endAt : null,
  }
}

/**
 * 当前时间基准：由调用方传入服务端时间，缺省回落本机时钟
 * @param {string|number|Date|undefined|null} value
 * @returns {import('dayjs').Dayjs}
 */
function currentOf(value) {
  if (value === undefined || value === null || value === '') return dayjs()
  return dayjs(value)
}

/**
 * 计算某一行的取消可用性（C17）
 *
 * @param {object} row 预约行（reserveStatus / reserveDate / timeSlot）
 * @param {object} [options]
 * @param {Array} [options.timeSlots] C09 时段字典
 * @param {string|number|Date} [options.now] 基准「当前时间」，由调用方传入服务端时间
 * @returns {{
 *   cancelable: boolean,
 *   reason: 'ok'|'inactive'|'expired'|'dictionary-missing'|'invalid-date',
 *   startTime: string,
 *   startAt: import('dayjs').Dayjs|null
 * }}
 *   inactive           状态不是「待使用」
 *   expired            已到/已过时段开始时刻
 *   dictionary-missing 字典没加载，无法判断（不猜、不默认 08:00）
 *   invalid-date       日期或时刻拼不出合法时间
 */
export function cancelAvailability(row, options = {}) {
  const { timeSlots = [], now } = options
  const startTime = resolveSlotStart(row?.timeSlot, timeSlots)
  const base = { cancelable: false, reason: 'inactive', startTime, startAt: null }

  if (Number(row?.reserveStatus) !== 0) return base
  if (!startTime) return { ...base, reason: 'dictionary-missing' }

  const startAt = dayjs(`${row?.reserveDate}T${startTime}`)
  if (!startAt.isValid()) return { ...base, reason: 'invalid-date' }

  const current = currentOf(now)
  if (!current.isValid()) return { ...base, reason: 'invalid-date' }

  // 等于开始时刻即不可取消，与后端 now.isBefore(startAt) 取反一致
  const expired = !current.isBefore(startAt)
  return {
    cancelable: !expired,
    reason: expired ? 'expired' : 'ok',
    startTime,
    startAt,
  }
}

/**
 * 计算某一行的自助签到可用性（C32）
 *
 * 判定顺序与后端一致：**先状态、后时间**。已取消的预约在 12:00 若先判时间，
 * 会误显示「未到签到时间」，而实际后端返的是 2010（状态不可签到）。
 *
 * @param {object} row 预约行（reserveStatus / reserveDate / timeSlot）
 * @param {object} [options]
 * @param {Array} [options.timeSlots] C09 时段字典
 * @param {string|number|Date} [options.now] 基准「当前时间」，由调用方传入服务端时间
 * @returns {{
 *   state: 'inactive'|'not-started'|'open'|'expired'|'dictionary-missing'|'invalid-date',
 *   startTime: string, deadlineText: string,
 *   startAt: import('dayjs').Dayjs|null, deadlineAt: import('dayjs').Dayjs|null
 * }}
 *   inactive           状态不是「待使用」（含已签到、已取消等）
 *   not-started        `now < startTime`，后端返 2008
 *   open               `startTime ≤ now ≤ startTime+30min`，可签到
 *   expired            `now > startTime+30min`，后端返 2009
 */
export function checkInAvailability(row, options = {}) {
  const { timeSlots = [], now } = options
  const timeline = slotTimeline(row, timeSlots)
  const base = { state: 'inactive', startTime: timeline.startTime, deadlineText: timeline.deadlineText }

  if (Number(row?.reserveStatus) !== 0) return base
  if (timeline.state === 'dictionary-missing') return { ...base, state: 'dictionary-missing' }
  if (timeline.state === 'invalid-date') return { ...base, state: 'invalid-date' }

  const current = currentOf(now)
  if (!current.isValid()) return { ...base, state: 'invalid-date' }

  let state = 'open'
  if (current.isBefore(timeline.startAt)) state = 'not-started'
  else if (current.isAfter(timeline.deadlineAt)) state = 'expired'

  return {
    state,
    startTime: timeline.startTime,
    deadlineText: timeline.deadlineText,
    startAt: timeline.startAt,
    deadlineAt: timeline.deadlineAt,
  }
}

/**
 * 计算某一行的管理员代核销可用性（B52）
 *
 * 窗口是闭区间 `[startTime, endTime]`：**下界与 C32 相同，上界放宽到时段结束**。
 * 不允许提前代签 —— 「代为核实到场」在时段开始前不成立，提前写入会让
 * 未到场的用户变成「使用中」并把座位锁到 endTime，属于刷单/占座漏洞。
 *
 * @param {object} row 预约行（reserveStatus / reserveDate / timeSlot）
 * @param {object} [options]
 * @param {Array} [options.timeSlots] C09 时段字典
 * @param {string|number|Date} [options.now] 基准「当前时间」，由调用方传入服务端时间
 * @returns {{
 *   state: 'inactive'|'early'|'open'|'late'|'dictionary-missing'|'invalid-date'|'end-missing',
 *   startTime: string, endTime: string,
 *   startAt: import('dayjs').Dayjs|null, endAt: import('dayjs').Dayjs|null
 * }}
 *   early  `now < startTime`，后端返 2008（未到签到时间）
 *   late   `now > endTime`，后端返 2009（已过签到时间）
 *   open   `startTime ≤ now ≤ endTime`，可代核销
 */
export function forceCheckInAvailability(row, options = {}) {
  const { timeSlots = [], now } = options
  const timeline = slotTimeline(row, timeSlots)
  const base = { state: 'inactive', startTime: timeline.startTime, endTime: timeline.endTime }

  if (Number(row?.reserveStatus) !== 0) return base
  if (timeline.state === 'dictionary-missing') return { ...base, state: 'dictionary-missing' }
  if (timeline.state === 'invalid-date') return { ...base, state: 'invalid-date' }
  // 字典缺 endTime 时无法判定上界，宁可禁用按钮也不放行（放行会撞 2009）
  if (!timeline.endAt) return { ...base, state: 'end-missing' }

  const current = currentOf(now)
  if (!current.isValid()) return { ...base, state: 'invalid-date' }

  let state = 'open'
  if (current.isBefore(timeline.startAt)) state = 'early'
  else if (current.isAfter(timeline.endAt)) state = 'late'

  return {
    state,
    startTime: timeline.startTime,
    endTime: timeline.endTime,
    startAt: timeline.startAt,
    endAt: timeline.endAt,
  }
}
