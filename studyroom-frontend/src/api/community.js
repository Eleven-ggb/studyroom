/**
 * C 端社区接口（C18~C30）：公告 / 资讯 / 帖子 / 评论 / 反馈
 * 路径相对 /api，见接口文档 4.4
 */
import request from './request'

/* ============================ 公告 ============================ */

/**
 * C18 公告列表（仅已发布，分页）
 * @param {Object} [params]
 * @param {string} [params.title] 标题模糊
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @param {string} [params.sort] 默认 createTime
 * @param {'asc'|'desc'} [params.order]
 * @returns {Promise<{ total:number, rows:Array<{ id:number, title:string, content:string, publishTime:string, createTime:string }> }>}
 */
export function getAnnouncements(params) {
  return request.get('/announcements', { params })
}

/**
 * C19 公告详情
 * @param {number} id 公告 id
 * @returns {Promise<{ id:number, title:string, content:string, publishTime:string, createTime:string }>}
 *   业务失败：4001 内容不存在/已删除/未发布
 */
export function getAnnouncementDetail(id) {
  return request.get(`/announcements/${id}`)
}

/* ============================ 资讯 ============================ */

/**
 * C20 资讯列表（仅已发布，分页）
 * @param {Object} [params]
 * @param {string} [params.title] 标题模糊
 * @param {string} [params.sort] 默认 publishTime；首页热门传 viewCount
 * @param {'asc'|'desc'} [params.order]
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, title:string, content:string, coverImage:string,
 *   publishTime:string, viewCount:number, createTime:string
 * }> }>}
 */
export function getNewsList(params) {
  return request.get('/news', { params })
}

/**
 * C21 资讯详情（有效访问 viewCount +1）
 * @param {number} id 资讯 id
 * @returns {Promise<{ id:number, title:string, content:string, coverImage:string, publishTime:string, viewCount:number }>}
 *   业务失败：4001 内容不存在/已删除/未发布
 */
export function getNewsDetail(id) {
  return request.get(`/news/${id}`)
}

/* ============================ 帖子 ============================ */

/**
 * C22 帖子列表（可带 token 以派生 liked）
 * @param {Object} [params]
 * @param {string} [params.title] 标题模糊
 * @param {number} [params.categoryId]
 * @param {number} [params.authorId] 作者过滤（“我的帖子”须由 token 派生，不得传参冒充）
 * @param {string} [params.sort] 默认 hot（likeCount+commentCount），可切 createTime
 * @param {'asc'|'desc'} [params.order]
 * @param {number} [params.page]
 * @param {number} [params.pageSize]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, title:string, content:string, categoryId:number, authorId:number,
 *   images:string[], viewCount:number, likeCount:number, commentCount:number,
 *   liked:boolean, createTime:string
 * }> }>}
 */
export function getPosts(params) {
  return request.get('/posts', { params })
}

/**
 * C23 发布帖子（authorId 取 token）
 * @param {Object} payload
 * @param {string} payload.title ≤100 字符
 * @param {string} payload.content 正文
 * @param {number} payload.categoryId 帖子分类 id
 * @param {string[]} [payload.images] 图片 URL 数组，≤9
 * @returns {Promise<object>} 新建的 PostVO
 */
export function createPost(payload) {
  return request.post('/posts', payload)
}

/**
 * C24 帖子详情（有效访问 viewCount +1）
 * @param {number} id 帖子 id
 * @returns {Promise<object>} PostVO；业务失败：3001 不存在或已删除
 */
export function getPostDetail(id) {
  return request.get(`/posts/${id}`)
}

/**
 * C25 设置点赞状态（真幂等，目标状态非 toggle）
 * @param {number} id 帖子 id
 * @param {boolean} liked true=点赞 / false=取消
 * @returns {Promise<{ liked:boolean, likeCount:number }>}
 *   业务失败：3001 帖子不存在
 */
export function setPostLike(id, liked) {
  return request.put(`/posts/${id}/like`, { liked })
}

/* ============================ 评论 ============================ */

/**
 * C26 评论列表（分页）
 * @param {number} postId 帖子 id
 * @param {{ page?:number, pageSize?:number, sort?:string, order?:'asc'|'desc' }} [params]
 * @returns {Promise<{ total:number, rows:Array<{ id:number, postId:number, content:string, authorId:number, createTime:string }> }>}
 */
export function getPostComments(postId, params) {
  return request.get(`/posts/${postId}/comments`, { params })
}

/**
 * C27 发表评论（事务内 commentCount +1）
 * @param {number} postId 帖子 id
 * @param {{ content:string }} payload
 * @returns {Promise<{ id:number, postId:number, content:string, authorId:number, createTime:string }>}
 *   业务失败：3001 帖子不存在
 */
export function createComment(postId, payload) {
  return request.post(`/posts/${postId}/comments`, payload)
}

/**
 * C28 我的评论（authorId 强制取 token）
 * @param {{ page?:number, pageSize?:number, sort?:string, order?:'asc'|'desc' }} [params]
 * @returns {Promise<{ total:number, rows:Array<object> }>}
 */
export function getMyComments(params) {
  return request.get('/comments/my', { params })
}

/* ============================ 反馈 ============================ */

/**
 * C29 提交反馈（userId 取 token）
 * @param {{ content:string, type:1|2, contact?:string }} payload
 *   type：1 系统问题 / 2 环境建议
 * @returns {Promise<object>} 新建的 FeedbackVO（handleStatus=0）
 */
export function createFeedback(payload) {
  return request.post('/feedbacks', payload)
}

/**
 * C30 我的反馈（分页，含处理回复）
 * @param {{ page?:number, pageSize?:number, sort?:string, order?:'asc'|'desc' }} [params]
 * @returns {Promise<{ total:number, rows:Array<{
 *   id:number, userId:number, content:string, type:number, contact:string,
 *   handleStatus:number, reply:string, createTime:string
 * }> }>}
 */
export function getMyFeedbacks(params) {
  return request.get('/feedbacks/my', { params })
}
