/**
 * 鉴权令牌读写
 *
 * 存储约定（接口文档 2.5）：
 *   C 端：localStorage.c_access（2h）/ localStorage.c_refresh（7d）
 *   B 端：localStorage.b_access（2h，无 refreshToken）
 *
 * 为什么用「模块级 ref + localStorage」双写：
 *   令牌既是持久化数据，也是运行时的响应式状态。若只放 localStorage，
 *   axios 拦截器清 token 后 Pinia 里的 isLoggedIn 仍是旧值，守卫会放行；
 *   若只放内存，刷新页面就丢登录态。这里以 auth.js 作为唯一写入口，
 *   ref 与 localStorage 始终同步，store 通过 computed 订阅即可。
 */
import { computed, ref } from 'vue'

/** localStorage 键名（不要散落在业务代码里） */
export const TOKEN_KEYS = {
  cAccess: 'c_access',
  cRefresh: 'c_refresh',
  bAccess: 'b_access',
  /** B 端首登强制改密标记，持久化后刷新页面守卫仍能拦截 */
  bPwdRequired: 'b_pwd_required',
}

/* ---------- 安全读写：隐私模式 / 存储配额异常时不至于崩页面 ---------- */

function readStorage(key) {
  try {
    return localStorage.getItem(key) || ''
  } catch {
    return ''
  }
}

function writeStorage(key, value) {
  try {
    if (value) localStorage.setItem(key, value)
    else localStorage.removeItem(key)
  } catch {
    /* ignore */
  }
}

/* ---------- 单例状态 ---------- */

const cAccessToken = ref(readStorage(TOKEN_KEYS.cAccess))
const cRefreshToken = ref(readStorage(TOKEN_KEYS.cRefresh))
const bAccessToken = ref(readStorage(TOKEN_KEYS.bAccess))
const bPwdChangeRequired = ref(readStorage(TOKEN_KEYS.bPwdRequired) === '1')

/* ---------- 读取 ---------- */

/**
 * 取 accessToken
 * @param {'c'|'b'} [scope='c'] 端标识
 * @returns {string} 未登录返回空串
 */
export function getAccessToken(scope = 'c') {
  return scope === 'b' ? bAccessToken.value : cAccessToken.value
}

/**
 * 取 refreshToken（B 端无 refreshToken，恒为空串）
 * @param {'c'|'b'} [scope='c']
 * @returns {string}
 */
export function getRefreshToken(scope = 'c') {
  return scope === 'b' ? '' : cRefreshToken.value
}

/** B 端是否处于「首登强制改密」状态 */
export function getBPwdChangeRequired() {
  return bPwdChangeRequired.value
}

/* ---------- 写入 ---------- */

/**
 * 写入 accessToken
 * @param {'c'|'b'} scope
 * @param {string} token
 */
export function setAccessToken(scope, token) {
  const value = token || ''
  if (scope === 'b') {
    bAccessToken.value = value
    writeStorage(TOKEN_KEYS.bAccess, value)
    return
  }
  cAccessToken.value = value
  writeStorage(TOKEN_KEYS.cAccess, value)
}

/**
 * 写入 refreshToken（仅 C 端）
 * @param {'c'|'b'} scope
 * @param {string} token
 */
export function setRefreshToken(scope, token) {
  if (scope === 'b') return
  const value = token || ''
  cRefreshToken.value = value
  writeStorage(TOKEN_KEYS.cRefresh, value)
}

/**
 * 原子写入双 token（续期时必须成对替换）
 * @param {'c'|'b'} scope
 * @param {{ accessToken?: string, refreshToken?: string }} tokens
 */
export function setTokens(scope, tokens = {}) {
  if (tokens.accessToken !== undefined) setAccessToken(scope, tokens.accessToken)
  if (tokens.refreshToken !== undefined) setRefreshToken(scope, tokens.refreshToken)
}

/**
 * 设置 B 端强制改密标记
 * @param {boolean} required
 */
export function setBPwdChangeRequired(required) {
  bPwdChangeRequired.value = Boolean(required)
  writeStorage(TOKEN_KEYS.bPwdRequired, required ? '1' : '')
}

/**
 * 清空某一端的登录态
 * @param {'c'|'b'} scope
 */
export function clearAuth(scope) {
  if (scope === 'b') {
    bAccessToken.value = ''
    writeStorage(TOKEN_KEYS.bAccess, '')
    setBPwdChangeRequired(false)
    return
  }
  cAccessToken.value = ''
  cRefreshToken.value = ''
  writeStorage(TOKEN_KEYS.cAccess, '')
  writeStorage(TOKEN_KEYS.cRefresh, '')
}

/** 清空两端登录态（联调 / 排障用） */
export function clearAllAuth() {
  clearAuth('c')
  clearAuth('b')
}

/* ---------- 供 store 订阅的只读状态 ---------- */

/** C 端是否已登录 */
export const cIsLoggedIn = computed(() => Boolean(cAccessToken.value))
/** B 端是否已登录 */
export const bIsLoggedIn = computed(() => Boolean(bAccessToken.value))
/** C 端 accessToken（只读） */
export const cToken = computed(() => cAccessToken.value)
/** B 端 accessToken（只读） */
export const bToken = computed(() => bAccessToken.value)
/** B 端强制改密状态（只读） */
export const bPwdRequired = computed(() => bPwdChangeRequired.value)
