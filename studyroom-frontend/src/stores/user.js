/**
 * C 端用户 store
 *
 * 令牌唯一来源是 utils/auth.js（localStorage + ref 双写），
 * 这里只做 computed 订阅，保证拦截器清 token 后 isLoggedIn 立刻变 false。
 */
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import {
  login as loginApi,
  logout as logoutApi,
  refreshToken as refreshTokenApi,
  register as registerApi,
  changePassword as changePasswordApi,
  getProfile,
  updateProfile as updateProfileApi,
} from '@/api/auth'
import {
  cIsLoggedIn,
  cToken,
  clearAuth,
  getRefreshToken,
  setTokens,
} from '@/utils/auth'

export const useUserStore = defineStore('user', () => {
  /** 当前用户信息（UserVO 的子集，登录后逐步补全） */
  const userInfo = ref(null)
  /** 是否已拉过完整 profile，避免重复请求 */
  const profileLoaded = ref(false)

  const accessToken = computed(() => cToken.value)
  const isLoggedIn = computed(() => cIsLoggedIn.value)
  const displayName = computed(
    () => userInfo.value?.name || userInfo.value?.username || (cIsLoggedIn.value ? '我的账号' : '未登录'),
  )

  /**
   * 登录（C02）
   * @param {{ username: string, password: string }} payload
   * @returns {Promise<{ id:number, username:string, name:string, accessToken:string, refreshToken:string }>}
   */
  async function login(payload) {
    const data = await loginApi(payload)
    setTokens('c', data)
    userInfo.value = {
      id: data.id,
      username: data.username,
      name: data.name,
    }
    profileLoaded.value = false
    return data
  }

  /**
   * 注册（C01），注册成功后不自动登录
   * @param {{ username:string, password:string, phone?:string }} payload
   * @returns {Promise<{ id:number, username:string, name:string }>}
   */
  async function register(payload) {
    return registerApi(payload)
  }

  /**
   * 续期（C03）：双 token 原子替换。拦截器已自动处理 401，
   * 这里保留给「进入页面前主动续期」等场景。
   * @returns {Promise<string>} 新 accessToken
   */
  async function refresh() {
    const refreshToken = getRefreshToken('c')
    if (!refreshToken) throw new Error('缺少 refreshToken，请重新登录')
    const data = await refreshTokenApi(refreshToken)
    setTokens('c', data)
    return data.accessToken
  }

  /**
   * 退出登录（C04）：先通知服务端递增 tokenVersion，再清本地
   * @returns {Promise<void>}
   */
  async function logout() {
    try {
      if (accessToken.value) await logoutApi()
    } catch (error) {
      // 令牌已失效也必须完成本地登出，否则用户会卡在假登录态
      console.warn('[user] 退出接口失败，继续清理本地登录态', error?.message)
    } finally {
      clearAuth('c')
      userInfo.value = null
      profileLoaded.value = false
    }
  }

  /**
   * 拉取个人信息（C06）
   * @param {boolean} [force=false]
   * @returns {Promise<object|null>} 请求失败返回已有缓存
   */
  async function fetchProfile(force = false) {
    if (profileLoaded.value && !force) return userInfo.value
    try {
      const data = await getProfile()
      userInfo.value = data
      profileLoaded.value = true
      return data
    } catch (error) {
      console.warn('[user] 个人信息加载失败', error?.message)
      return userInfo.value
    }
  }

  /**
   * 修改个人信息（C07）
   * @param {{ name?:string, avatar?:string, phone?:string }} payload
   * @returns {Promise<object>} 更新后的 UserVO
   */
  async function updateProfile(payload) {
    const data = await updateProfileApi(payload)
    userInfo.value = data || userInfo.value
    return data
  }

  /**
   * 修改密码（C05）
   *
   * 后端成功后递增 tokenVersion，所有设备的令牌立即失效，
   * 因此这里必须顺手清本地登录态，否则页面会停在「假登录」状态。
   * @param {{ oldPassword:string, newPassword:string }} payload
   * @returns {Promise<void>}
   */
  async function changePassword(payload) {
    await changePasswordApi(payload)
    clearAuth('c')
    userInfo.value = null
    profileLoaded.value = false
  }

  /** 清空本地登录态（不调接口，用于排障 / 令牌异常兜底） */
  function reset() {
    clearAuth('c')
    userInfo.value = null
    profileLoaded.value = false
  }

  return {
    userInfo,
    profileLoaded,
    accessToken,
    isLoggedIn,
    displayName,
    login,
    register,
    refresh,
    logout,
    fetchProfile,
    updateProfile,
    changePassword,
    reset,
  }
})
