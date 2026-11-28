/**
 * B 端管理员管理（B05~B07）
 * 无删除接口，以停用替代（保留审计关联）。
 * 路径相对 /api，见接口文档 5.2
 */
import request from '../request'

/**
 * B05 管理员列表（分页）
 * @param {{ page?:number, pageSize?:number, sort?:string, order?:'asc'|'desc' }} [params]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, username:string, name:string, adminStatus:number,
 *   pwdChangeRequired:number, createTime:string
 * }> }>}
 */
export function getAdmins(params) {
  return request.get('/admin/admins', { params })
}

/**
 * B06 新增管理员（新账号 pwdChangeRequired=1，首登强制改密）
 * @param {{ username:string, password:string, name:string }} payload
 * @returns {Promise<object>} 新建的 AdminVO；业务失败：1008 用户名已存在
 */
export function createAdmin(payload, config) {
  return request.post('/admin/admins', payload, config)
}

/**
 * B07 修改 / 启停管理员
 * @param {number} id 管理员 id
 * @param {{ name?:string, adminStatus?:0|1 }} payload
 * @returns {Promise<object>} 更新后的 AdminVO；业务失败：1007 不能停用当前账号
 */
export function updateAdmin(id, payload, config) {
  return request.put(`/admin/admins/${id}`, payload, config)
}
