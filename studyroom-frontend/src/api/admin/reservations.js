/**
 * B 端预约管理（B26~B27）
 * 路径相对 /api，见接口文档 5.5
 */
import request from '../request'

/**
 * B26 预约列表（分页，可查全部用户）
 * @param {Object} [params]
 * @param {number} [params.userId]
 * @param {string} [params.username] 用户名筛选
 * @param {string} [params.roomName] 自习室名筛选
 * @param {number} [params.timeSlot] 1/2/3
 * @param {string} [params.reserveDate] YYYY-MM-DD
 * @param {number} [params.reserveStatus] 0/1/2/3
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort]
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, userId:number, username:string, roomId:number, roomName:string,
 *   seatId:number, seatNo:string, reserveDate:string, timeSlot:number, slotName:string,
 *   reserveStatus:number, reserveStatusName:string, settleTime:string|null,
 *   createTime:string, timeSlotText:string
 * }> }>}
 */
export function getReservations(params) {
  return request.get('/admin/reservations', { params })
}

/**
 * B27 强制取消预约（CAS 不带 userId，写审计 forceCancelReservation）
 * @param {number} id 预约 id
 * @param {object} [config] 透传给 axios 的配置；传 { silent: true } 可由页面自行提示 2002
 * @returns {Promise<null>} 业务失败：2002 该预约不可取消
 */
export function forceCancelReservation(id, config) {
  return request.put(`/admin/reservations/${id}/cancel`, null, config)
}
