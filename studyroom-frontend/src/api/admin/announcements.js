/**
 * B 端公告管理（B38~B42）
 * 新增即草稿（publishStatus=0），发布后才对 C 端可见。
 * 路径相对 /api，见接口文档 5.6
 */
import request from '../request'

/**
 * B38 公告列表（含草稿，分页）
 * @param {Object} [params]
 * @param {string} [params.title] 标题模糊
 * @param {0|1} [params.publishStatus] 0 草稿 / 1 已发布
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort] 默认 publishTime
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, title:string, content:string, publishStatus:number,
 *   publishTime:string|null, createTime:string
 * }> }>}
 */
export function getAnnouncements(params) {
  return request.get('/admin/announcements', { params })
}

/**
 * B39 新建公告草稿
 * @param {{ title:string, content:string }} payload
 * @returns {Promise<object>} 新建的 AnnouncementVO（publishStatus=0）
 */
export function createAnnouncement(payload) {
  return request.post('/admin/announcements', payload)
}

/**
 * B40 修改公告
 * @param {number} id 公告 id
 * @param {{ title?:string, content?:string }} payload
 * @returns {Promise<object>} 更新后的 AnnouncementVO
 */
export function updateAnnouncement(id, payload) {
  return request.put(`/admin/announcements/${id}`, payload)
}

/**
 * B41 发布公告（置 publishStatus=1 并写 publishTime，写审计 publishContent）
 * @param {number} id 公告 id
 * @returns {Promise<object>} 发布后的 AnnouncementVO
 */
export function publishAnnouncement(id, config) {
  return request.put(`/admin/announcements/${id}/publish`, null, config)
}

/**
 * B42 删除公告（物理删除，写审计 deleteContent）
 * @param {number} id 公告 id
 * @returns {Promise<null>}
 */
export function deleteAnnouncement(id, config) {
  return request.delete(`/admin/announcements/${id}`, config)
}
