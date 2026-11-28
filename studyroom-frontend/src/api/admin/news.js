/**
 * B 端资讯管理（B43~B47）
 * 新增即草稿，发布后才对 C 端可见。
 * 路径相对 /api，见接口文档 5.6
 */
import request from '../request'

/**
 * B43 资讯列表（含草稿，分页）
 * @param {Object} [params]
 * @param {string} [params.title] 标题模糊
 * @param {0|1} [params.publishStatus] 0 草稿 / 1 已发布
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort] 默认 publishTime
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, title:string, content:string, coverImage:string,
 *   publishStatus:number, publishTime:string|null, viewCount:number, createTime:string
 * }> }>}
 */
export function getNews(params) {
  return request.get('/admin/news', { params })
}

/**
 * B44 新建资讯草稿
 * @param {{ title:string, content:string, coverImage?:string }} payload
 * @returns {Promise<object>} 新建的 NewsVO（publishStatus=0，viewCount=0）
 */
export function createNews(payload) {
  return request.post('/admin/news', payload)
}

/**
 * B45 修改资讯
 * @param {number} id 资讯 id
 * @param {{ title?:string, content?:string, coverImage?:string }} payload
 * @returns {Promise<object>} 更新后的 NewsVO
 */
export function updateNews(id, payload) {
  return request.put(`/admin/news/${id}`, payload)
}

/**
 * B46 发布资讯（置 publishStatus=1 并写 publishTime，写审计 publishContent）
 * @param {number} id 资讯 id
 * @returns {Promise<object>} 发布后的 NewsVO
 */
export function publishNews(id, config) {
  return request.put(`/admin/news/${id}/publish`, null, config)
}

/**
 * B47 删除资讯（物理删除，写审计 deleteContent）
 * @param {number} id 资讯 id
 * @returns {Promise<null>}
 */
export function deleteNews(id, config) {
  return request.delete(`/admin/news/${id}`, config)
}
