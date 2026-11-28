/**
 * 业务错误码取值
 *
 * HTTP 200 业务失败走 BizError.code，HTTP 4xx/5xx 由拦截器写在 AxiosError.bizCode 上。
 * 页面里统一用 bizCodeOf 取码，避免只判 bizCode 把 4002/2002 之类的业务失败静默吞掉。
 */

/**
 * @param {unknown} error
 * @returns {number} 业务码；取不到时返回 0
 */
export function bizCodeOf(error) {
  const code = error?.code ?? error?.bizCode
  return typeof code === 'number' ? code : 0
}

/**
 * 取后端返回的提示文案，按优先级回退
 * @param {any} error
 * @param {string} [fallback='操作失败']
 * @returns {string}
 */
export function bizMessageOf(error, fallback = '操作失败') {
  return error?.bizMessage || error?.message || fallback
}
