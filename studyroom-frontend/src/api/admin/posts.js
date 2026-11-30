/**
 * B 端帖子审核（B28~B29）
 * 路径相对 /api，见接口文档 5.6
 */
import request from '../request'

/**
 * B28 帖子列表（分页）
 * @param {Object} [params]
 * @param {string} [params.title] 标题模糊
 * @param {number} [params.categoryId]
 * @param {string|number} [params.author] 作者：用户 ID 或账号名（后端先精确后模糊）
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort] 默认 createTime；亦可 likeCount 等真实字段
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<object> }>} PostVO 列表
 */
export function getPosts(params) {
  return request.get('/admin/posts', { params })
}

/**
 * B29 删除帖子（物理删除，级联评论/点赞/浏览记录，写审计 deleteContent）
 * @param {number} id 帖子 id
 * @returns {Promise<null>}
 */
export function deletePost(id, config) {
  return request.delete(`/admin/posts/${id}`, config)
}
