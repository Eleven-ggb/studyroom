/**
 * 全局路由守卫
 *
 * 规则（接口文档 2.5 + PRD 权限要求）：
 *   B 端：无 b_access -> /admin/login；
 *         有 token 但 pwdChangeRequired=1 且不在改密页 -> 强制 /admin/change-password；
 *         已登录再访问登录页 -> 看板（或改密页）。
 *   C 端：requiresAuth 且无 c_access -> /login?redirect=...；
 *         已登录再访问登录页 -> 首页。
 *
 * meta 约定：
 *   scope: 'c' | 'b'          该路由属于哪一端
 *   requiresAuth: boolean     是否需要登录
 *   guestOnly: boolean        仅未登录可访问（登录页）
 *   allowWhenPwdChangeRequired 强制改密期间唯一放行的页面
 */
import { getAccessToken, getBPwdChangeRequired } from '@/utils/auth'

const C_LOGIN = '/login'
const B_LOGIN = '/admin/login'
const B_HOME = '/admin/dashboard'
const C_HOME = '/'

/**
 * 安装守卫
 * @param {import('vue-router').Router} router
 */
export function setupRouterGuards(router) {
  router.beforeEach((to) => {
    const scope = to.meta.scope

    if (scope === 'b') {
      const bToken = getAccessToken('b')
      const pwdRequired = getBPwdChangeRequired()

      if (!bToken) {
        // 登录页本身放行，其余回登录并记住来源
        if (to.meta.guestOnly) return true
        return { path: B_LOGIN, query: { redirect: to.fullPath } }
      }

      // 首登强制改密：除改密页外一律拦截
      if (pwdRequired && !to.meta.allowWhenPwdChangeRequired) {
        return { name: 'admin-change-password' }
      }

      // 已登录访问登录页
      if (to.meta.guestOnly) return { path: B_HOME }
      return true
    }

    if (scope === 'c') {
      const cToken = getAccessToken('c')

      if (to.meta.requiresAuth && !cToken) {
        return { path: C_LOGIN, query: { redirect: to.fullPath } }
      }
      if (to.meta.guestOnly && cToken) return { path: C_HOME }
      return true
    }

    return true
  })

  // 页面标题：`页面名 · 站点名`
  router.afterEach((to) => {
    const appTitle = import.meta.env.VITE_APP_TITLE || '自习室预约选座系统'
    document.title = to.meta.title ? `${to.meta.title} · ${appTitle}` : appTitle
  })
}
