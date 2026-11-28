/**
 * 预约展示规则：是否还能取消
 *
 * 口径与后端 C17 完全一致（ReservationServiceImpl#cancel）：
 *   「待使用」且 `当前时间 < 预约日 + 时段开始时刻` 才可取消，等于开考时刻也算过期。
 *
 * 时段开始时刻一律取自 C09 字典，不在前端写死：
 *   1=上午 08:00 / 2=下午 13:00 / 3=晚间 18:00 只是当前数据，字典改了这里自动跟随。
 */
import dayjs from 'dayjs'

/**
 * 从时段字典里取开始时刻
 * 字典项形如 { code: 2, name: '下午', startTime: '13:00', endTime: '17:00' }
 * @param {number|string} timeSlot 预约行的 timeSlot（1/2/3）
 * @param {Array<{code:number, startTime:string}>} timeSlots C09 字典
 * @returns {string} 'HH:mm'，取不到返回空串
 */
export function resolveSlotStart(timeSlot, timeSlots = []) {
  if (timeSlot === null || timeSlot === undefined) return ''
  const target = Number(timeSlot)
  if (!Number.isFinite(target)) return ''
  const slot = (timeSlots || []).find((item) => Number(item?.code) === target)
  return slot?.startTime || ''
}

/**
 * 计算某一行的取消可用性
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

  // 用 T 拼接成 ISO 形式，避开部分浏览器对 "YYYY-MM-DD HH:mm" 的解析差异
  const startAt = dayjs(`${row.reserveDate}T${startTime}`)
  if (!startAt.isValid()) return { ...base, reason: 'invalid-date' }

  const current = now === undefined || now === null || now === '' ? dayjs() : dayjs(now)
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
