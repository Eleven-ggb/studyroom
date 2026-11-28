/**
 * B 端轮播图管理（B34~B37）
 * 路径相对 /api，见接口文档 5.6
 */
import request from '../request'

/**
 * B34 轮播图列表（分页，默认 sort / asc）
 * @param {{ page?:number, pageSize?:number, sort?:string, order?:'asc'|'desc' }} [params]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, imageUrl:string, linkUrl:string, sort:number, createTime:string
 * }> }>}
 */
export function getBanners(params) {
  return request.get('/admin/banners', { params })
}

/**
 * B35 新增轮播图
 * @param {{ imageUrl:string, linkUrl?:string, sort?:number }} payload
 * @returns {Promise<object>} 新建的 BannerVO
 */
export function createBanner(payload) {
  return request.post('/admin/banners', payload)
}

/**
 * B36 修改轮播图
 * @param {number} id 轮播图 id
 * @param {{ imageUrl?:string, linkUrl?:string, sort?:number }} payload
 * @returns {Promise<object>} 更新后的 BannerVO
 */
export function updateBanner(id, payload) {
  return request.put(`/admin/banners/${id}`, payload)
}

/**
 * B37 删除轮播图（写审计 deleteContent）
 * @param {number} id 轮播图 id
 * @returns {Promise<null>}
 */
export function deleteBanner(id, config) {
  return request.delete(`/admin/banners/${id}`, config)
}
