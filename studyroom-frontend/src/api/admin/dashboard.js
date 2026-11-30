/**
 * B 端数据看板（B48~B54）
 * 口径见接口文档 5.7：均为截至查询时刻的存量快照；取消率分母为五类状态之和（含已签到）。
 */
import request from '../request'

/**
 * B48 统计卡片
 * @returns {Promise<{
 *   roomCount:number, newsCount:number, postCount:number, effectiveCount:number,
 *   pendingCount:number, checkedInCount:number, completedCount:number, cancelCount:number,
 *   releasedCount:number, cancelRate:number
 * }>}
 *   effectiveCount = 待使用(0) + 已完成(1) + 已签到(4)；cancelRate ∈ [0,1]，分母为 0 时返回 0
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

/**
 * B53 热门自习室 TOP5（横向条形图）
 *
 * 口径：累计预约单量（含已取消 / 已释放），已软删自习室不参与排名。
 * 可能少于 5 条（预约集中在少数房间），也可能为空（新库），前端按实际长度渲染。
 *
 * @returns {Promise<Array<{ roomId:number, roomName:string, count:number }>>}
 */
export function getHotRooms() {
  return request.get('/admin/dashboard/hot-rooms')
}

/**
 * B54 用户预约时段偏好（环形图）
 *
 * 恒定返回 3 条（上午 / 下午 / 晚间），没有预约的时段 count=0 也会返回，
 * 避免环形图少一块被误读成「该时段不存在」。起止时刻来自时段字典，前端不硬编码。
 *
 * @returns {Promise<Array<{
 *   timeSlot:number, slotName:string, startTime:string, endTime:string, count:number
 * }>>}
 */
export function getTimeSlotPreference() {
  return request.get('/admin/dashboard/time-slots')
}
