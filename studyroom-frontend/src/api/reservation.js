/**
 * C 端预约接口（C15~C17）
 * 路径相对 /api，见接口文档 4.3
 */
import request from './request'

/**
 * C15 提交预约（userId 取 token 的 uid）
 * @param {Object} payload
 * @param {number} payload.roomId 自习室 id
 * @param {number} payload.seatId 座位 id（来自座位图，不得用 seatNo）
 * @param {string} payload.reserveDate YYYY-MM-DD（D0~D6）
 * @param {number} payload.timeSlot 1/2/3
 * @param {Object} [options]
 * @param {boolean} [options.silent=false] 为 true 时不弹全局提示，由调用方按业务码自定义文案
 * @returns {Promise<{
 *   id:number, userId:number, roomId:number, roomName:string, seatId:number, seatNo:string,
 *   reserveDate:string, timeSlot:number, slotName:string, reserveStatus:number,
 *   reserveStatusName:string, createTime:string
 * }>}
 *   业务失败（优先级由高到低）：
 *   2004 已约同时段 / 2001 座位被占（需静默刷新座位图）/ 2003 自习室不可约 /
 *   2005 日期非法 / 2006 时段不可约
 */
export function createReservation(payload, options = {}) {
  return request.post('/reservations', payload, { silent: Boolean(options.silent) })
}

/**
 * C16 我的预约（分页，userId 强制取 token）
 * @param {Object} [params]
 * @param {number} [params.reserveStatus] 0/1/2/3/4（4=已签到）
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort]
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, userId:number, roomId:number, roomName:string, seatId:number, seatNo:string,
 *   reserveDate:string, timeSlot:number, slotName:string, reserveStatus:number,
 *   reserveStatusName:string, checkinTime:string|null, settleTime:string|null,
 *   createTime:string, timeSlotText:string
 * }> }>}
 */
export function getMyReservations(params) {
  return request.get('/reservations/my', { params })
}

/**
 * C17 取消预约（仅本人、仅待使用、且早于时段开始）
 * @param {number} id 预约 id
 * @returns {Promise<null>} 业务失败：2007 不存在或非本人 / 2002 不可取消
 */
export function cancelReservation(id) {
  return request.put(`/reservations/${id}/cancel`)
}

/**
 * C32 到馆签到（仅本人、仅待使用、窗口 `[startTime, startTime+30min]`）
 *
 * 成功返回**更新后的 ReservationVO**（`reserveStatus=4`、`checkinTime` 非空），
 * 可直接替换列表中该行；失败 `data` 为 null，按 code 提示即可。
 *
 * @param {number} id 预约 id
 * @param {object} [config] 透传给 axios 的配置；`{ silent: true }` 时由页面自定义 2008/2009 文案
 * @returns {Promise<object>} ReservationVO
 *   业务失败：2007 不存在或非本人 · 2010 状态不可签到 · 2008 未到 · 2009 已过签到时间
 */
export function checkInReservation(id, config) {
  return request.post(`/reservations/${id}/check-in`, null, config)
}
