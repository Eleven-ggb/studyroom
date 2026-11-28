/**
 * B 端审计日志（B08）
 * 路径相对 /api，见接口文档 5.2
 */
import request from '../request'

/**
 * B08 审计日志列表（分页）
 * @param {Object} [params]
 * @param {number} [params.adminId] 操作人筛选
 * @param {string} [params.action] 动作枚举筛选（见文档附录 C）
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort] 默认 createTime
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, adminId:number, adminName:string, action:string, actionName:string,
 *   target:string, ip:string, createTime:string
 * }> }>}
 *   target 为 JSON 字符串 {type,id,name}，展示前需 JSON.parse
 */
export function getAuditLogs(params) {
  return request.get('/admin/audit-logs', { params })
}
