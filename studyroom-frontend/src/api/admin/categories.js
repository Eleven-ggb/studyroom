/**
 * B 端分类管理（B09~B16）：自习室分类 + 帖子分类
 * 两个分类共用 CategoryVO，name 全表唯一。
 * 路径相对 /api，见接口文档 5.3
 */
import request from '../request'

/* ==================== 自习室分类 ==================== */

/**
 * B09 自习室分类列表（全量非分页，含 createTime）
 * @returns {Promise<Array<{ id:number, name:string, createTime:string }>>}
 */
export function getRoomCategories() {
  return request.get('/admin/room-categories')
}

/**
 * B10 新增自习室分类
 * @param {{ name:string }} payload
 * @returns {Promise<object>} 新建的 CategoryVO；业务失败：4007 名称已存在
 */
export function createRoomCategory(payload, config) {
  return request.post('/admin/room-categories', payload, config)
}

/**
 * B11 修改自习室分类
 * @param {number} id 分类 id
 * @param {{ name:string }} payload
 * @returns {Promise<object>} 更新后的 CategoryVO；业务失败：4007
 */
export function updateRoomCategory(id, payload, config) {
  return request.put(`/admin/room-categories/${id}`, payload, config)
}

/**
 * B12 删除自习室分类
 * @param {number} id 分类 id
 * @returns {Promise<null>} 业务失败：4003 分类下仍有自习室
 */
export function deleteRoomCategory(id, config) {
  return request.delete(`/admin/room-categories/${id}`, config)
}

/* ==================== 帖子分类 ==================== */

/**
 * B13 帖子分类列表（全量非分页）
 * @returns {Promise<Array<{ id:number, name:string, createTime:string }>>}
 */
export function getPostCategories() {
  return request.get('/admin/post-categories')
}

/**
 * B14 新增帖子分类
 * @param {{ name:string }} payload
 * @returns {Promise<object>} 新建的 CategoryVO；业务失败：4007
 */
export function createPostCategory(payload, config) {
  return request.post('/admin/post-categories', payload, config)
}

/**
 * B15 修改帖子分类
 * @param {number} id 分类 id
 * @param {{ name:string }} payload
 * @returns {Promise<object>} 更新后的 CategoryVO；业务失败：4007
 */
export function updatePostCategory(id, payload, config) {
  return request.put(`/admin/post-categories/${id}`, payload, config)
}

/**
 * B16 删除帖子分类（写审计 deleteCategory）
 * @param {number} id 分类 id
 * @returns {Promise<null>} 业务失败：4006 分类下仍有内容
 */
export function deletePostCategory(id, config) {
  return request.delete(`/admin/post-categories/${id}`, config)
}
