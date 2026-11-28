/**
 * C 端账户接口（C01~C07）
 * 路径均相对 /api，见接口文档 4.1
 */
import request from './request'

/**
 * C01 用户注册
 * @param {Object} payload
 * @param {string} payload.username 3–20 字符，全表唯一
 * @param {string} payload.password 6–20 字符
 * @param {string} [payload.phone] 11 位手机号
 * @returns {Promise<{ id:number, username:string, name:string }>}
 */
export function register(payload) {
  return request.post('/users/register', payload)
}

/**
 * C02 用户登录
 * @param {{ username:string, password:string }} payload
 * @returns {Promise<{ id:number, username:string, name:string, accessToken:string, refreshToken:string }>}
 *   业务失败：1002 用户名或密码错误 / 1003 账号已被封禁（HTTP 200，不签发 token）
 */
export function login(payload) {
  return request.post('/users/login', payload)
}

/**
 * C03 令牌续期（轮换）
 * 注意：成功后旧双 token 立即失效，必须原子替换，禁止并发刷新。
 * 日常 401 续期由 request.js 的并发锁统一处理，此方法供主动续期使用。
 * @param {string} refreshToken 旧 refreshToken
 * @returns {Promise<{ accessToken:string, refreshToken:string }>}
 */
export function refreshToken(refreshToken) {
  return request.post('/users/refresh', { refreshToken })
}

/**
 * C04 退出登录（递增 tokenVersion，全端下线）
 * @returns {Promise<null>}
 */
export function logout() {
  return request.post('/users/logout')
}

/**
 * C05 修改密码（成功后全部设备下线，需重新登录）
 * @param {{ oldPassword:string, newPassword:string }} payload
 * @returns {Promise<null>} 业务失败：1004 旧密码错误
 */
export function changePassword(payload) {
  return request.post('/users/change-password', payload)
}

/**
 * C06 查看个人信息（身份取 token 的 uid）
 * @returns {Promise<{ id:number, username:string, name:string, phone:string, avatar:string, accountStatus:number, createTime:string }>}
 */
export function getProfile() {
  return request.get('/users/profile')
}

/**
 * C07 修改个人信息（username 不可改）
 * @param {{ name?:string, avatar?:string, phone?:string }} payload
 * @returns {Promise<object>} 更新后的 UserVO
 */
export function updateProfile(payload) {
  return request.put('/users/profile', payload)
}
