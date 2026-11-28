/**
 * B 端座位管理（B21~B25）
 * 路径相对 /api，见接口文档 5.4
 */
import request from '../request'

/**
 * B21 座位列表（非分页）
 * @param {number} roomId 自习室 id
 * @returns {Promise<Array<{
 *   id:number, roomId:number, seatNo:string, row:number, col:number, landmark:number
 * }>>} 业务失败：2003 自习室不存在
 */
export function getSeats(roomId) {
  return request.get(`/admin/rooms/${roomId}/seats`)
}

/**
 * B22 批量生成座位（写审计 generateSeats）
 * @param {number} roomId 自习室 id
 * @param {Object} payload
 * @param {number} payload.rows 行数
 * @param {number} payload.cols 列数
 * @param {string} [payload.prefix] 编号前缀（如 A）
 * @param {number[]} [payload.skipSeats] 跳过的序号
 * @param {number[]} [payload.lectureArea] 讲台区序号（landmark=1）
 * @param {number[]} [payload.entranceArea] 入口区序号（landmark=2）
 * @returns {Promise<{ generated:number }>}
 */
export function generateSeats(roomId, payload) {
  return request.post(`/admin/rooms/${roomId}/seats/generate`, payload)
}

/**
 * B23 CSV 导入座位（multipart/form-data，字段名 file）
 * @param {number} roomId 自习室 id
 * @param {File} file CSV 文件
 * @returns {Promise<{ imported:number, failed:number }>}
 */
export function importSeats(roomId, file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post(`/admin/rooms/${roomId}/seats/import`, formData, {
    timeout: 60000,
  })
}

/**
 * B24 编辑座位（seatId 不可变，写审计 updateSeat）
 * @param {number} id 座位 id
 * @param {{ seatNo:string, row:number, col:number, landmark:0|1|2 }} payload
 * @returns {Promise<object>} 更新后的 SeatVO
 */
export function updateSeat(id, payload) {
  return request.put(`/admin/seats/${id}`, payload)
}

/**
 * B25 软删除座位（写审计 deleteSeat）
 * @param {number} id 座位 id
 * @param {object} [config] 透传给 axios 的配置（页面用 { silent: true } 自行提示）
 * @returns {Promise<null>} 业务失败：4004 存在未完成预约
 */
export function deleteSeat(id, config) {
  return request.delete(`/admin/seats/${id}`, config)
}
