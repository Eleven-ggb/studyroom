/**
 * B 端数据看板（B48~B51）
 * 口径见接口文档 5.7：均为截至查询时刻的存量快照，取消率分母不含「已释放」以外的其他状态。
 */
import request from '../request'

/**
 * B48 统计卡片
 * @returns {Promise<{
 *   roomCount:number, newsCount:number, postCount:number, effectiveCount:number,
 *   pendingCount:number, completedCount:number, cancelCount:number, releasedCount:number,
 *   cancelRate:number
 * }>}
 *   effectiveCount = 待使用 + 已完成；cancelRate ∈ [0,1]，分母为 0 时返回 0
 */
export function getStats() {
  return request.get('/admin/dashboard/stats')
}

/**
 * B49 近 7 天趋势
 * @param {{ type:'create'|'used' }} params
 *   create：按 createTime；used：按 settleTime（运营默认，不按 reserveDate）
 * @returns {Promise<{ points:Array<{ date:string, count:number }> }>}
 */
export function getTrends(params) {
  return request.get('/admin/dashboard/trends', { params })
}

/**
 * B50 自习室分类分布（含 0 数量分类）
 * @returns {Promise<Array<{ categoryId:number, categoryName:string, count:number }>>}
 */
export function getRoomCategoryStats() {
  return request.get('/admin/dashboard/room-category')
}

/**
 * B51 帖子分类分布
 * @returns {Promise<Array<{ categoryId:number, categoryName:string, count:number }>>}
 */
export function getPostCategoryStats() {
  return request.get('/admin/dashboard/post-category')
}
