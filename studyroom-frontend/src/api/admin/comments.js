/**
 * B 端评论审核（B30~B31）
 * 路径相对 /api，见接口文档 5.6
 */
import request from '../request'

/**
 * B30 评论列表（分页）
 * @param {Object} [params]
 * @param {number} [params.postId]
 * @param {string|number} [params.author] 作者：用户 ID 或账号名（后端先精确后模糊）
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort]
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, postId:number, content:string, authorId:number, authorName:string, createTime:string
 * }> }>}
 */
export function getComments(params) {
  return request.get('/admin/comments', { params })
}

/**
 * B31 删除评论（物理删除，事务内 commentCount−1，写审计 deleteContent）
 * @param {number} id 评论 id
 * @returns {Promise<null>}
 */
export function deleteComment(id, config) {
  return request.delete(`/admin/comments/${id}`, config)
}
