/**
 * B 端管理员 store
 *
 * 与 C 端的关键差异（接口文档 2.5 / B01）：
 *   - 只有 accessToken（2h），没有 refreshToken，过期只能重新登录；
 *   - 登录响应带 pwdChangeRequired，首登必须先去改密页；
 *   - 后端没有「管理员退出」接口，退出即清本地令牌。
 */
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { changePassword as changePasswordApi, login as adminLoginApi } from '@/api/admin/login'
import {
  bIsLoggedIn,
  bPwdRequired,
  bToken,
  clearAuth,
  setAccessToken,
  setBPwdChangeRequired,
  TOKEN_KEYS,
} from '@/utils/auth'

/** 管理员信息本地缓存键：刷新页面后仍能展示姓名、判断是否需改密 */
const ADMIN_CACHE_KEY = 'b_admin'

/**
 * 读取缓存的 AdminVO 子集；token 不在则视为无效缓存
 * @returns {{ id:number, username:string, name:string, adminStatus:number } | null}
 */
function readCachedAdmin() {
  try {
    if (!localStorage.getItem(TOKEN_KEYS.bAccess)) return null
    const raw = localStorage.getItem(ADMIN_CACHE_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

/**
 * 写入 / 清除管理员缓存
 * @param {object|null} info
 */
function writeCachedAdmin(info) {
  try {
    if (info) localStorage.setItem(ADMIN_CACHE_KEY, JSON.stringify(info))
    else localStorage.removeItem(ADMIN_CACHE_KEY)
  } catch {
    /* ignore */
  }
}

export const useAdminStore = defineStore('admin', () => {
  const adminInfo = ref(readCachedAdmin())

  const accessToken = computed(() => bToken.value)
  const isLoggedIn = computed(() => bIsLoggedIn.value)
  /** 是否需要强制修改初始密码（守卫据此拦截） */
  const pwdChangeRequired = computed(() => bPwdRequired.value)
  const displayName = computed(
    () => adminInfo.value?.name || adminInfo.value?.username || '管理员',
  )

  /**
   * 管理员登录（B01）
   * @param {{ username:string, password:string }} payload
   * @returns {Promise<{ id:number, username:string, name:string, adminStatus:number, pwdChangeRequired:number, accessToken:string }>}
   */
  async function login(payload) {
    const data = await adminLoginApi(payload)
    setAccessToken('b', data.accessToken)
    setBPwdChangeRequired(data.pwdChangeRequired === 1)

    const info = {
      id: data.id,
      username: data.username,
      name: data.name,
      adminStatus: data.adminStatus,
    }
    adminInfo.value = info
    writeCachedAdmin(info)
    return data
  }

  /**
   * 修改密码（B02）
   * 成功后 tokenVersion 递增、旧令牌全部失效，因此本地直接登出，要求重新登录。
   * @param {{ oldPassword:string, newPassword:string }} payload
   * @returns {Promise<null>}
   */
  async function changePassword(payload) {
    const result = await changePasswordApi(payload)
    logout()
    return result
  }

  /** 退出登录：后端无 B 端退出接口，清本地令牌与缓存即可 */
  function logout() {
    clearAuth('b')
    adminInfo.value = null
    writeCachedAdmin(null)
  }

  return {
    adminInfo,
    accessToken,
    isLoggedIn,
    pwdChangeRequired,
    displayName,
    login,
    changePassword,
    logout,
  }
})
