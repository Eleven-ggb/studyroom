/**
 * C 端自习室与座位图接口（C12~C14）
 * 路径相对 /api，见接口文档 4.3
 */
import request from './request'

/**
 * C12 自习室列表（分页）
 * @param {Object} [params]
 * @param {string} [params.name] 名称模糊搜索
 * @param {number} [params.categoryId] 分类筛选
 * @param {number} [params.page] 默认 1
 * @param {number} [params.pageSize] 默认 10，最大 100
 * @param {string} [params.sort] 默认 createTime
 * @param {'asc'|'desc'} [params.order] 默认 desc
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, name:string, categoryId:number, categoryName:string, location:string,
 *   coverImage:string, openTime:string, closeTime:string, totalSeats:number,
 *   roomStatus:number, createTime:string, isNew:boolean
 * }> }>}
 */
export function getRooms(params) {
  return request.get('/rooms', { params })
}

/**
 * C13 自习室详情（已关闭仍可查看；已软删返回 2003）
 * @param {number} roomId 自习室 id
 * @returns {Promise<{ id:number, name:string, categoryId:number, categoryName:string, location:string,
 *   coverImage:string, openTime:string, closeTime:string, description:string, totalSeats:number,
 *   roomStatus:number, createTime:string, isNew:boolean }>}
 */
export function getRoomDetail(roomId) {
  return request.get(`/rooms/${roomId}`)
}

/**
 * C14 座位图（非分页，P0 核心）
 * @param {number} roomId 自习室 id
 * @param {{ reserveDate:string, timeSlot:number }} params
 *   reserveDate：YYYY-MM-DD；timeSlot：1/2/3
 * @returns {Promise<{
 *   roomId:number, roomName:string, reserveDate:string, timeSlot:number,
 *   slotName:string, startTime:string, endTime:string,
 *   seats:Array<{ id:number, seatNo:string, row:number, col:number, landmark:number,
 *     seatVisualStatus:'available'|'reserved' }>
 * }>}
 *   业务失败：2003 不存在 / 2005 日期非法 / 2006 时段不可约
 */
export function getSeatMap(roomId, params) {
  return request.get(`/rooms/${roomId}/seats`, { params })
}
