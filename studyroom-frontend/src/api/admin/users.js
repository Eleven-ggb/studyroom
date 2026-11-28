/**
 * B 端用户管理（B03~B04）
 * 路径相对 /api，见接口文档 5.2
 */
import request from '../request'

/**
 * B03 用户列表（分页）
 * @param {Object} [params]
 * @param {string} [params.name] 昵称模糊
 * @param {number} [params.accountStatus] 1 正常 / 0 封禁
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort] 默认 createTime
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, username:string, name:string, phone:string, avatar:string,
 *   accountStatus:number, createTime:string
 * }> }>}
 */
export function getUsers(params) {
  return request.get('/admin/users', { params })
}

/**
 * B04 封禁 / 解封用户
 * 封禁时后端同事务批量取消该用户待使用预约，并写审计 banUser/unbanUser。
 * @param {number} id 用户 id
 * @param {0|1} accountStatus 0 封禁 / 1 解封
 * @returns {Promise<null>}
 */
export function updateUserStatus(id, accountStatus, config) {
  return request.put(`/admin/users/${id}/status`, { accountStatus }, config)
}
