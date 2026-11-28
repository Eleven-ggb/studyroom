/**
 * B 端 Mock 数据
 *
 * 对应接口：B48 统计卡片 / B49 近 7 天趋势 / B50 自习室分类分布 /
 *          B51 帖子分类分布 / B17 自习室列表。
 * 图表与表格先用固定数据，接入后替换为 `@/api/admin/dashboard` 的返回值。
 */
import dayjs from 'dayjs'

import { rooms } from './c'

/* ---------------- B48 统计卡片 ---------------- */
export const dashboardStats = [
  { key: 'room', label: '自习室总数', value: 6, unit: '间', tone: 'blue' },
  { key: 'reservation', label: '预约总数', value: 41, unit: '次', tone: 'green' },
  { key: 'news', label: '资讯总数', value: 5, unit: '篇', tone: 'amber' },
  { key: 'post', label: '帖子总数', value: 9, unit: '条', tone: 'violet' },
]

/* ---------------- B49 近 7 天趋势 ---------------- */
export const trendData = (() => {
  const counts = [3, 4, 4, 5, 4, 3, 2]
  return counts.map((count, index) => ({
    date: dayjs()
      .subtract(counts.length - 1 - index, 'day')
      .format('MM-DD'),
    count,
  }))
})()

/* ---------------- B50 自习室分类分布 ---------------- */
export const roomCategoryStats = [
  { categoryId: 1, categoryName: '静音自习室', count: 3 },
  { categoryId: 2, categoryName: '考研考公专区', count: 2 },
  { categoryId: 4, categoryName: '小组讨论室', count: 1 },
  { categoryId: 3, categoryName: 'VIP 独立座', count: 1 },
]

/* ---------------- B51 帖子分类分布 ---------------- */
export const postCategoryStats = [
  { categoryId: 1, categoryName: '学习打卡', count: 2 },
  { categoryId: 2, categoryName: '资料分享', count: 2 },
  { categoryId: 3, categoryName: '经验交流', count: 3 },
  { categoryId: 4, categoryName: '闲置求助', count: 2 },
]

/* ---------------- B17 自习室列表 ---------------- */
export const adminRooms = rooms.map((room) => ({
  ...room,
  createTime: dayjs()
    .subtract(room.id * 2, 'day')
    .format('YYYY-MM-DD HH:mm'),
}))
