/**
 * B 端登录与账户接口（B01~B02）
 * 路径相对 /api（已含 admin 段），见接口文档 5.1
 */
import request from '../request'

/**
 * B01 管理员登录
 * @param {{ username:string, password:string }} payload
 * @returns {Promise<{
 *   id:number, username:string, name:string, adminStatus:number,
 *   pwdChangeRequired:number, accessToken:string
 * }>}
 *   业务失败：1002 用户名或密码错误；1005 已停用（HTTP 403）
 */
export function login(payload) {
  return request.post('/admin/login', payload)
}

/**
 * B02 管理员改密（首登强制改密时唯一放行的接口）
 * 成功后 pwdChangeRequired 置 0 且 tokenVersion 递增，需重新登录。
 * @param {{ oldPassword:string, newPassword:string }} payload
 * @returns {Promise<null>} 业务失败：1004 旧密码错误
 */
export function changePassword(payload) {
  return request.post('/admin/change-password', payload)
}
