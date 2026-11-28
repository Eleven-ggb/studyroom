/**
 * B 端自习室管理（B17~B20）
 * 路径相对 /api，见接口文档 5.4
 */
import request from '../request'

/**
 * B17 自习室列表（分页，含 isDeleted=0 过滤）
 * @param {Object} [params]
 * @param {string} [params.name] 名称模糊
 * @param {number} [params.categoryId]
 * @param {0|1} [params.roomStatus]
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort]
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, name:string, categoryId:number, categoryName:string, location:string,
 *   coverImage:string, openTime:string, closeTime:string, description:string,
 *   totalSeats:number, roomStatus:number, createTime:string
 * }> }>}
 */
export function getRooms(params) {
  return request.get('/admin/rooms', { params })
}

/**
 * B18 新增自习室（写审计 createRoom）
 * @param {Object} payload
 * @param {string} payload.name 名称
 * @param {number} payload.categoryId 分类 id
 * @param {string} payload.location 位置
 * @param {string} payload.openTime HH:mm，须早于 closeTime
 * @param {string} payload.closeTime HH:mm
 * @param {string} payload.description 介绍
 * @param {0|1} payload.roomStatus 1 开放 / 0 关闭
 * @param {string} [payload.coverImage] 封面 URL（先走 C31 上传）
 * @returns {Promise<object>} 新建的 RoomVO
 */
export function createRoom(payload) {
  return request.post('/admin/rooms', payload)
}

/**
 * B19 修改自习室（写审计 updateRoom）
 * @param {number} id 自习室 id
 * @param {Object} payload 可改字段同 B18
 * @returns {Promise<object>} 更新后的 RoomVO
 */
export function updateRoom(id, payload) {
  return request.put(`/admin/rooms/${id}`, payload)
}

/**
 * B20 软删除自习室（同事务级联软删座位，写审计 deleteRoom）
 * @param {number} id 自习室 id
 * @param {object} [config] 透传给 axios 的配置；传 { silent: true } 可由页面自行提示 4002
 * @returns {Promise<null>} 业务失败：4002 存在未完成预约
 */
export function deleteRoom(id, config) {
  return request.delete(`/admin/rooms/${id}`, config)
}
