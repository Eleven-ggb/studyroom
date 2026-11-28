/**
 * 路由导航桥
 *
 * 为什么不让 request.js 直接 import router：
 *   router -> stores -> api -> request -> router 会形成循环依赖，模块求值阶段
 *   拿到的可能是 undefined。这里放一个「晚绑定」的单例引用，由 router/index.js
 *   在创建后注入；拦截器只依赖本文件（叶子模块），不产生环。
 */
let routerRef = null

/**
 * 注入 router 实例（router/index.js 创建后调用）
 * @param {import('vue-router').Router} router
 */
export function bindRouter(router) {
  routerRef = router
}

/**
 * 当前完整路径（含 query）
 * @returns {string}
 */
export function currentFullPath() {
  if (routerRef) return routerRef.currentRoute.value.fullPath
  return window.location.pathname + window.location.search
}

/**
 * 跳转；已在目标路径时不做重复导航（避免冗余历史记录 / NavigationDuplicated）
 * @param {string|import('vue-router').RouteLocationRaw} target 目标路由
 * @param {{ replace?: boolean }} [options]
 * @returns {Promise<unknown> | void}
 */
export function redirectTo(target, options = {}) {
  const { replace = true } = options
  if (!routerRef) {
    window.location.replace(typeof target === 'string' ? target : '/')
    return
  }

  const current = routerRef.currentRoute.value
  if (typeof target === 'string' && current.path === target) return
  if (typeof target === 'object' && target.path && current.path === target.path) return

  return replace ? routerRef.replace(target) : routerRef.push(target)
}

/**
 * 按端跳登录页，并带上 redirect 便于登录后回到原页面
 * @param {'c'|'b'} [scope='c']
 */
export function redirectToLogin(scope = 'c') {
  const isAdmin = scope === 'b'
  const loginPath = isAdmin ? '/admin/login' : '/login'
  const current = currentFullPath()
  const alreadyThere = isAdmin ? current.startsWith('/admin/login') : current.startsWith('/login')
  if (alreadyThere) return

  const query = current && current !== '/' ? { redirect: current } : {}
  redirectTo({ path: loginPath, query })
}
