/**
 * Axios 统一封装
 *
 * 契约来源：接口文档 2.1 请求头 / 2.2 统一响应 / 2.3 拦截器 9 步判定 / 2.5 鉴权。
 *
 * 设计要点：
 *   1. baseURL = VITE_API_BASE_URL + '/api'，业务模块里的 url 一律写「相对 /api」的路径
 *      （C 端 '/users/login'，B 端 '/admin/login'），不再重复拼 /api。
 *   2. 成功响应统一返回 payload.data（业务数据），失败一律 reject 带 code 的 Error，
 *      绝不把业务失败吞成 resolve —— 调用方 catch 里的 err.code 即业务码。
 *   3. C 端 401 走 refresh 续期 + 并发锁 + 原请求重放；B 端无 refreshToken，直接跳登录。
 *   4. 响应若带 serverTime（body 或 X-Server-Time 头），同步到 system store 与时间工具。
 */
import axios from 'axios'
import { ElMessage } from 'element-plus'

import {
  SUCCESS_CODE,
  errorMessage,
} from '@/utils/constants'
import {
  clearAuth,
  getAccessToken,
  getRefreshToken,
  setBPwdChangeRequired,
  setTokens,
} from '@/utils/auth'
import { redirectTo, redirectToLogin } from '@/utils/navigation'

/** 后端根地址；生产留空表示同源部署（由 Nginx 反代 /api） */
const BASE_URL = import.meta.env.VITE_API_BASE_URL || ''
/** 接口统一前缀 */
export const API_BASE = `${BASE_URL}/api`

/** 无需 refresh 的 C 端接口（避免用过期 token 换 token 的死循环） */
const AUTH_ENDPOINTS = ['/users/login', '/users/register', '/users/refresh']

/* ==========================================================================
   业务错误对象
   ========================================================================== */

/**
 * 业务失败（HTTP 200 但 code≠1）或带业务码的 HTTP 错误
 * 调用方用 `err.code` 分支处理，用 `err.message` 展示兜底文案。
 */
export class BizError extends Error {
  /**
   * @param {string} message 提示文案
   * @param {{ code?: number, data?: any, httpStatus?: number }} [meta]
   */
  constructor(message, meta = {}) {
    super(message)
    this.name = 'BizError'
    this.isBizError = true
    this.code = meta.code ?? 0
    this.data = meta.data ?? null
    this.httpStatus = meta.httpStatus
  }
}

/**
 * 判断是否为业务错误
 * @param {unknown} error
 * @returns {error is BizError}
 */
export function isBizError(error) {
  return Boolean(error && error.isBizError)
}

/* ==========================================================================
   实例
   ========================================================================== */

const service = axios.create({
  baseURL: API_BASE,
  timeout: 10000,
})

/** 续期专用实例：不挂拦截器，避免 401 -> refresh -> 401 的递归 */
const refreshClient = axios.create({
  baseURL: API_BASE,
  timeout: 10000,
})

/* ==========================================================================
   工具
   ========================================================================== */

/** 轻量去重：并发请求同时失败时只弹一条 */
let lastToast = { message: '', at: 0 }

/**
 * 错误提示
 * @param {string} message
 */
function toastError(message) {
  const text = message || '操作失败'
  const t = Date.now()
  if (text === lastToast.message && t - lastToast.at < 1500) return
  lastToast = { message: text, at: t }
  ElMessage.error(text)
}

/**
 * 判断是否 B 端请求：B 端路径统一以 /admin 开头（相对 /api）
 * @param {import('axios').InternalAxiosRequestConfig} config
 * @returns {boolean}
 */
function isAdminRequest(config) {
  return (config?.url || '').startsWith('/admin')
}

/**
 * 当前页面是否处于管理端（/admin/**）
 * 上传接口双端共用，需要按所处端选择优先令牌，避免 C 端过期 token 抢在 B token 前面。
 * @returns {boolean}
 */
function isAdminPage() {
  return typeof window !== 'undefined' && window.location.pathname.startsWith('/admin')
}

/**
 * 选 token：
 *   - /files/upload 双端共用（C31），按当前页面所处端优先
 *   - /admin/** 用 B token
 *   - 其余用 C token
 * @param {import('axios').InternalAxiosRequestConfig} config
 * @returns {string}
 */
function resolveToken(config) {
  const url = config?.url || ''
  if (url.startsWith('/files/upload')) {
    return isAdminPage()
      ? getAccessToken('b') || getAccessToken('c')
      : getAccessToken('c') || getAccessToken('b')
  }
  return isAdminRequest(config) ? getAccessToken('b') : getAccessToken('c')
}

/**
 * 把 code / msg 挂到 AxiosError 上，保证调用方拿得到业务码
 * @param {any} error
 * @param {any} payload
 * @returns {any}
 */
function withBizCode(error, payload) {
  const code = typeof payload?.code === 'number' ? payload.code : 0
  error.bizCode = code
  error.bizMessage = payload?.msg || errorMessage(code)
  return error
}

/**
 * system store 延迟引入：stores/system -> api/portal -> api/request
 * 若顶层静态 import 会形成循环，这里动态引入并缓存。
 * @type {null | ReturnType<typeof import('@/stores/system').useSystemStore>}
 */
let systemStore = null

/**
 * 同步服务端时间
 * @param {import('axios').AxiosResponse} response
 */
function syncServerTime(response) {
  const value =
    response?.data?.serverTime ||
    response?.headers?.['x-server-time'] ||
    response?.headers?.['X-Server-Time'] ||
    // HTTP 标准头，网关/容器一定带：秒级精度，足以校正客户端时钟快慢
    response?.headers?.date ||
    response?.headers?.Date
  if (!value) return

  if (systemStore) {
    systemStore.applyServerTime(value)
    return
  }
  import('@/stores/system')
    .then(({ useSystemStore }) => {
      systemStore = useSystemStore()
      systemStore.applyServerTime(value)
    })
    .catch(() => {
      /* store 未就绪时忽略，不阻塞请求链路 */
    })
}

/* ==========================================================================
   C 端续期（并发锁）
   ========================================================================== */

/** @type {Promise<string> | null} 进行中的刷新，多个 401 共享同一个 Promise */
let refreshPromise = null

/**
 * 用 refreshToken 换新双 token（文档 C03：会递增 tokenVersion，必须原子替换）
 * @returns {Promise<string>} 新的 accessToken
 */
function refreshAccessToken() {
  const refreshToken = getRefreshToken('c')
  if (!refreshToken) {
    return Promise.reject(
      Object.assign(new Error('缺少 refreshToken'), { code: 'NO_REFRESH_TOKEN' }),
    )
  }

  if (!refreshPromise) {
    refreshPromise = refreshClient
      .post('/users/refresh', { refreshToken })
      .then((response) => {
        const payload = response.data
        if (!payload || payload.code !== SUCCESS_CODE || !payload.data?.accessToken) {
          throw new BizError(payload?.msg || '登录状态刷新失败', {
            code: payload?.code ?? 0,
            httpStatus: response.status,
          })
        }
        // 双 token 成对替换：旧 refreshToken 立即失效
        setTokens('c', payload.data)
        return payload.data.accessToken
      })
      .finally(() => {
        refreshPromise = null
      })
  }

  return refreshPromise
}

/* ==========================================================================
   判定分支
   ========================================================================== */

/**
 * 步骤 1：401 未认证
 * @param {any} error
 * @param {{ adminScope: boolean, config: any }} ctx
 * @returns {Promise<never>}
 */
async function handleUnauthorized(error, { adminScope, config }) {
  // B 端无 refreshToken，直接回登录页
  if (adminScope) {
    clearAuth('b')
    toastError('管理员登录已过期，请重新登录')
    redirectToLogin('b')
    return Promise.reject(withBizCode(error, error.response?.data))
  }

  const url = config?.url || ''
  const isAuthEndpoint = AUTH_ENDPOINTS.some((path) => url.includes(path))
  const canRefresh = !config?._retried && !isAuthEndpoint && Boolean(getRefreshToken('c'))

  if (!canRefresh) {
    clearAuth('c')
    toastError('登录已过期，请重新登录')
    redirectToLogin('c')
    return Promise.reject(withBizCode(error, error.response?.data))
  }

  try {
    const accessToken = await refreshAccessToken()
    // 重放原请求：只允许重试一次，防止 401 死循环
    config._retried = true
    if (config.headers && typeof config.headers.set === 'function') {
      config.headers.set('Authorization', `Bearer ${accessToken}`)
    } else {
      config.headers = { ...(config.headers || {}), Authorization: `Bearer ${accessToken}` }
    }
    return service(config)
  } catch (refreshError) {
    if (refreshError?.response?.status === 401 || refreshError?.code === 'NO_REFRESH_TOKEN') {
      // refreshToken 失效 / 被重用：登录态确实不可救，清 token 回登录
      clearAuth('c')
      toastError('登录已过期，请重新登录')
      redirectToLogin('c')
    } else {
      // 网络抖动 / 5xx：保留登录态，否则断网会把用户踢下线
      toastError('登录状态刷新失败，请检查网络后重试')
    }
    return Promise.reject(error)
  }
}

/**
 * 步骤 2~5：403 拒绝访问
 * @param {any} error
 * @param {{ payload: any }} ctx
 * @returns {Promise<never>}
 */
function handleForbidden(error, { payload }) {
  const code = payload?.code

  if (code === 1003) {
    // 封禁用户：清 C 端 token
    clearAuth('c')
    toastError(payload?.msg || errorMessage(1003))
    redirectToLogin('c')
  } else if (code === 1005) {
    // 管理员停用：清 B 端 token
    clearAuth('b')
    toastError(payload?.msg || errorMessage(1005))
    redirectToLogin('b')
  } else if (code === 1006) {
    // 首登强制改密：保留 token，只跳改密页
    setBPwdChangeRequired(true)
    toastError(payload?.msg || errorMessage(1006))
    redirectTo({ path: '/admin/change-password' })
  } else {
    // 越权 / 跨端调用：只提示，不清 token、不跳页
    toastError(payload?.msg || '无权限访问')
  }

  return Promise.reject(withBizCode(error, payload))
}

/* ==========================================================================
   拦截器
   ========================================================================== */

service.interceptors.request.use(
  (config) => {
    if (config.skipAuth) return config

    const token = resolveToken(config)
    if (!token) return config

    if (config.headers && typeof config.headers.set === 'function') {
      config.headers.set('Authorization', `Bearer ${token}`)
    } else {
      config.headers = { ...(config.headers || {}), Authorization: `Bearer ${token}` }
    }
    return config
  },
  (error) => Promise.reject(error),
)

service.interceptors.response.use(
  (response) => {
    syncServerTime(response)

    const payload = response.data
    // 非统一结构（如后续接入文件流）原样返回
    if (!payload || typeof payload !== 'object' || !('code' in payload)) return payload

    if (payload.code === SUCCESS_CODE) return payload.data

    // 步骤 9 后半：HTTP 200 但 code≠1 —— 提示后把 code 透传给调用方
    // config.silent = true 时由调用方自行提示（如 2001/2004 需要更具体的文案）
    const message = payload.msg || errorMessage(payload.code)
    if (!response.config?.silent) toastError(message)
    return Promise.reject(
      new BizError(message, {
        code: payload.code,
        data: payload.data,
        httpStatus: response.status,
      }),
    )
  },
  async (error) => {
    if (axios.isCancel(error)) return Promise.reject(error)

    const response = error.response
    if (!response) {
      const timeout = error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT'
      const message = timeout ? '请求超时，请稍后重试' : '网络异常，请检查网络连接'
      toastError(message)
      error.friendlyMessage = message
      return Promise.reject(error)
    }

    syncServerTime(response)

    const status = response.status
    const payload = response.data && typeof response.data === 'object' ? response.data : {}
    const config = error.config || {}
    // 上传接口路径不以 /admin 开头，但管理端的 401 应直接回后台登录页
    const adminScope = isAdminRequest(config) || (String(config.url || '').startsWith('/files/upload') && isAdminPage())

    // 步骤 1：401
    if (status === 401) return handleUnauthorized(error, { adminScope, config })

    // 步骤 2~5：403
    if (status === 403) return handleForbidden(error, { payload })

    // 步骤 6：404 —— 仅路由不存在，不清 token
    if (status === 404) {
      toastError('页面不存在（路由无效）')
      console.warn('[api] 404', config.method, config.url)
      return Promise.reject(withBizCode(error, payload))
    }

    // 步骤 7：400
    if (status === 400) {
      if (!config.silent) toastError(payload.msg || '请求参数有误')
      return Promise.reject(withBizCode(error, payload))
    }

    // 步骤 8：500
    if (status === 500) {
      if (!config.silent) toastError('服务异常，请稍后重试')
      console.error('[api] 500', config.method, config.url, payload)
      return Promise.reject(withBizCode(error, payload))
    }

    toastError(payload.msg || `请求失败（${status}）`)
    return Promise.reject(withBizCode(error, payload))
  },
)

export default service
