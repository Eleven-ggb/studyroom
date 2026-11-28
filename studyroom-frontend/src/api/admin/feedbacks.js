/**
 * B 端反馈处理（B32~B33）
 * 路径相对 /api，见接口文档 5.6
 */
import request from '../request'

/**
 * B32 反馈列表（分页）
 * @param {Object} [params]
 * @param {0|1} [params.handleStatus] 0 未处理 / 1 已处理
 * @param {1|2} [params.type] 1 系统问题 / 2 环境建议
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort]
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, userId:number, content:string, type:number, contact:string,
 *   handleStatus:number, reply:string, createTime:string
 * }> }>}
 */
export function getFeedbacks(params) {
  return request.get('/admin/feedbacks', { params })
}

/**
 * B33 处理反馈（写审计 handleFeedback）
 * @param {number} id 反馈 id
 * @param {{ handleStatus:1, reply:string }} payload
 * @returns {Promise<object>} 更新后的 FeedbackVO
 */
export function handleFeedback(id, payload, config) {
  return request.put(`/admin/feedbacks/${id}`, payload, config)
}
