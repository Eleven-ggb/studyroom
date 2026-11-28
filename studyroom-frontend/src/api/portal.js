/**
 * 门户接口（C08~C11）
 * 全部为公开、非分页数据，路径相对 /api，见接口文档 4.2
 */
import request from './request'

/**
 * C08 轮播图列表（按 sort 升序）
 * @returns {Promise<Array<{ id:number, imageUrl:string, linkUrl:string, sort:number, createTime:string }>>}
 */
export function getBanners() {
  return request.get('/banners')
}

/**
 * C09 时段字典（固定 3 条，不接收 page/pageSize/sort）
 * @returns {Promise<Array<{ code:number, name:string, startTime:string, endTime:string }>>}
 *   code：1 上午 / 2 下午 / 3 晚间
 */
export function getTimeSlots() {
  return request.get('/time-slots')
}

/**
 * C10 自习室分类字典
 * @returns {Promise<Array<{ id:number, name:string, createTime:string }>>}
 */
export function getRoomCategories() {
  return request.get('/room-categories')
}

/**
 * C11 帖子分类字典
 * @returns {Promise<Array<{ id:number, name:string, createTime:string }>>}
 */
export function getPostCategories() {
  return request.get('/post-categories')
}
