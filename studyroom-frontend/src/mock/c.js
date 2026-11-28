/**
 * C 端 Mock 数据
 *
 * 说明：后端接口未联调前，页面用这里的数据把 UI 骨架与交互跑通。
 * 字段结构与接口文档一致，接入真实接口时只需把 `@/mock/c` 的引用换成
 * `@/api/room`、`@/api/reservation` 等对应方法即可（每个导出上方标注了接口编号）。
 */
import dayjs from 'dayjs'

/* ==========================================================================
   轮播图（C08 GET /banners）
   ========================================================================== */
export const banners = [
  {
    id: 1,
    tag: '新学期',
    title: '自习室全面开放',
    subtitle: '6 大自习室 · 256 个座位，等你来约',
    cta: '立即选座',
    tone: 'deep',
    link: '/rooms',
  },
  {
    id: 2,
    tag: '新增',
    title: '图书馆 VIP 独立座',
    subtitle: '独立隔断 · 专属台灯 · 安静到只剩翻页声',
    cta: '查看详情',
    tone: 'sky',
    link: '/rooms',
  },
  {
    id: 3,
    tag: '提醒',
    title: '预约席位请按时签到',
    subtitle: '超时 30 分钟未使用，系统将自动释放座位',
    cta: '查看规则',
    tone: 'ink',
    link: '/rooms',
  },
]

/* ==========================================================================
   公告（C20 附近，接口就绪后替换）
   ========================================================================== */
export const announcements = [
  { id: 1, title: '文明使用自习室的倡议书', createTime: '2026-11-24 09:00' },
  { id: 2, title: '关于 11 月 28 日闭馆检修的通知', createTime: '2026-11-23 17:30' },
  { id: 3, title: '座位预约规则调整说明（试行）', createTime: '2026-11-20 10:15' },
]

/* ==========================================================================
   热门资讯 / 热门帖子
   ========================================================================== */
export const hotNews = [
  { id: 1, title: '考研冲刺季：自习室延长开放至 23:00', views: 413 },
  { id: 2, title: '自习室预约系统正式上线，支持在线选座', views: 336 },
  { id: 3, title: '图书馆旁自习室使用公约（试行）', views: 256 },
  { id: 4, title: '座位预约规则调整说明', views: 189 },
  { id: 5, title: '自习室照明系统改造完成', views: 145 },
]

export const hotPosts = [
  { id: 1, title: '考研数学复习经验分享：如何高效刷题', comments: 3 },
  { id: 2, title: '整理了英语真题高频词汇，需要的同学自取', comments: 2 },
  { id: 3, title: '打卡第 30 天：早上七点的自习室真的很有治愈感', comments: 3 },
  { id: 4, title: '关于预约座位占用的一些建议', comments: 1 },
  { id: 5, title: '今天在静音区学习了 6 小时，太安静了', comments: 1 },
]

/* ==========================================================================
   自习室（C10 / C12 / C13）
   ========================================================================== */
export const roomCategories = [
  { id: 1, name: '静音自习室' },
  { id: 2, name: '考研考公专区' },
  { id: 3, name: 'VIP 独立座' },
  { id: 4, name: '小组讨论室' },
]

/** 封面配色：按分类给一个稳定的浅色场景 */
const categoryToneMap = {
  1: 'blue',
  2: 'green',
  3: 'amber',
  4: 'violet',
}

export const rooms = [
  {
    id: 1,
    name: '明德楼静音二厅',
    categoryId: 1,
    categoryName: '静音自习室',
    location: '明德楼二层 205 室',
    openTime: '08:00',
    closeTime: '22:00',
    totalSeats: 56,
    roomStatus: 1,
    description: '新增静音自习室，环境舒适、自然采光，配备人体工学座椅，学习体验舒适。',
    tone: categoryToneMap[1],
    features: ['静音', '自然采光', '人体工学椅'],
  },
  {
    id: 2,
    name: '逸夫楼考研专区',
    categoryId: 2,
    categoryName: '考研考公专区',
    location: '图书馆三楼 305 区',
    openTime: '07:00',
    closeTime: '23:00',
    totalSeats: 60,
    roomStatus: 1,
    description: '为考研与考公同学准备的长时间自习区，可申请固定座位与资料暂存柜。',
    tone: categoryToneMap[2],
    features: ['超长开放', '固定座位', '资料柜'],
  },
  {
    id: 3,
    name: '图书馆 VIP 独立座',
    categoryId: 3,
    categoryName: 'VIP 独立座',
    location: '图书馆四楼 401 室',
    openTime: '08:00',
    closeTime: '22:00',
    totalSeats: 16,
    roomStatus: 1,
    description: '独立隔断工位，配备护眼台灯与插座，适合需要高度专注的深度学习。',
    tone: categoryToneMap[3],
    features: ['独立隔断', '护眼台灯', '电源插座'],
  },
  {
    id: 4,
    name: '至善楼开放讨论区',
    categoryId: 4,
    categoryName: '小组讨论室',
    location: '至善楼一层 102 室',
    openTime: '08:30',
    closeTime: '21:30',
    totalSeats: 36,
    roomStatus: 1,
    description: '可轻声讨论的开放区域，支持小组协作与白板书写，适合课题讨论。',
    tone: categoryToneMap[4],
    features: ['可讨论', '白板', '小组协作'],
  },
  {
    id: 5,
    name: '明德楼考研自习室',
    categoryId: 2,
    categoryName: '考研考公专区',
    location: '明德楼二层 201 室',
    openTime: '07:00',
    closeTime: '23:00',
    totalSeats: 48,
    roomStatus: 1,
    description: '面向备考同学的专属自习室，每日 07:00 开放，夜间延时闭馆。',
    tone: categoryToneMap[2],
    features: ['超长开放', '备考专区'],
  },
  {
    id: 6,
    name: '逸夫楼静音自习室',
    categoryId: 1,
    categoryName: '静音自习室',
    location: '图书馆二楼 301 区',
    openTime: '08:00',
    closeTime: '22:00',
    totalSeats: 40,
    roomStatus: 1,
    description: '全静音管理，禁止交谈与外放设备，适合阅读与写作。',
    tone: categoryToneMap[1],
    features: ['静音', '阅读写作'],
  },
]

/** 详情页按 id 取（C13） */
export function findRoom(id) {
  return rooms.find((item) => String(item.id) === String(id)) || rooms[0]
}

/* ==========================================================================
   座位图（C14 GET /rooms/{roomId}/seats）
   ========================================================================== */
const ROWS = 7
const COLS = 8
/** 固定占用，保证每次渲染一致，便于验收 */
const RESERVED = new Set(['1-3', '2-2', '2-5', '3-4', '3-8', '4-1', '5-6', '6-3', '6-7', '7-5'])

/**
 * 生成座位矩阵
 * @param {number} [roomId]
 * @returns {Array<{id:number, seatNo:string, row:number, col:number, landmark:number, seatVisualStatus:'available'|'reserved'}>}
 */
export function buildSeats(roomId = 1) {
  const seats = []
  for (let row = 1; row <= ROWS; row += 1) {
    for (let col = 1; col <= COLS; col += 1) {
      const letter = String.fromCharCode(64 + row)
      seats.push({
        id: roomId * 1000 + row * 100 + col,
        seatNo: `${letter}${String(col).padStart(2, '0')}`,
        row,
        col,
        // 1 讲台 / 2 入口：用于在座位图顶部渲染方位标识
        landmark: row === 1 && col === 1 ? 1 : row === 1 && col === COLS ? 2 : 0,
        seatVisualStatus: RESERVED.has(`${row}-${col}`) ? 'reserved' : 'available',
      })
    }
  }
  return seats
}

/* ==========================================================================
   时段字典（C09），后端不可用时的兜底
   ========================================================================== */
export const timeSlots = [
  { code: 1, name: '上午', startTime: '08:00', endTime: '12:00' },
  { code: 2, name: '下午', startTime: '14:00', endTime: '18:00' },
  { code: 3, name: '晚间', startTime: '19:00', endTime: '22:00' },
]

/* ==========================================================================
   我的预约（C16 GET /reservations/my）
   ========================================================================== */
const reservationSeed = [
  { roomName: '逸夫楼考研专区', seatNo: 'A01', offset: 1, reserveStatus: 0, timeSlot: 1 },
  { roomName: '逸夫楼考研专区', seatNo: 'A01', offset: 2, reserveStatus: 2, timeSlot: 2 },
  { roomName: '逸夫楼静音自习室', seatNo: 'A01', offset: 3, reserveStatus: 2, timeSlot: 1 },
  { roomName: '逸夫楼静音自习室', seatNo: 'A08', offset: 4, reserveStatus: 1, timeSlot: 3 },
  { roomName: '至善楼开放讨论区', seatNo: 'B02', offset: 5, reserveStatus: 1, timeSlot: 2 },
  { roomName: '逸夫楼考研专区', seatNo: 'C02', offset: 6, reserveStatus: 1, timeSlot: 1 },
  { roomName: '明德楼考研自习室', seatNo: 'A07', offset: 7, reserveStatus: 1, timeSlot: 2 },
  { roomName: '明德楼静音二厅', seatNo: 'B01', offset: 8, reserveStatus: 1, timeSlot: 3 },
  { roomName: '逸夫楼静音自习室', seatNo: 'A05', offset: 9, reserveStatus: 3, timeSlot: 1 },
]

const slotNameMap = { 1: '上午', 2: '下午', 3: '晚间' }

/**
 * 生成我的预约（日期相对今天，避免出现「全是过去」的观感）
 * @returns {Array<object>}
 */
export function buildMyReservations() {
  return reservationSeed.map((item, index) => ({
    id: 9000 + index,
    roomId: (index % 6) + 1,
    roomName: item.roomName,
    seatId: 100000 + index,
    seatNo: item.seatNo,
    reserveDate: dayjs().add(item.offset, 'day').format('YYYY-MM-DD'),
    timeSlot: item.timeSlot,
    slotName: slotNameMap[item.timeSlot],
    reserveStatus: item.reserveStatus,
    createTime: dayjs().subtract(item.offset, 'day').format('YYYY-MM-DD HH:mm'),
  }))
}

/* ==========================================================================
   个人中心：我的帖子 / 反馈 / 评论
   ========================================================================== */
export const myPosts = [
  { id: 1, title: '考研数学复习经验分享：如何高效刷题', category: '经验交流', comments: 12, createTime: '2026-11-22 10:20' },
  { id: 2, title: '静音区自习三小时的真实体验', category: '学习打卡', comments: 5, createTime: '2026-11-19 21:05' },
  { id: 3, title: '整理了一份英语高频词汇表', category: '资料分享', comments: 8, createTime: '2026-11-15 08:40' },
]

export const myFeedbacks = [
  { id: 1, content: '明德楼二层空调温度偏低，希望调高一些。', type: '环境建议', handleStatus: 1, createTime: '2026-11-20 14:12' },
  { id: 2, content: '预约页面在手机上偶尔加载较慢。', type: '系统问题', handleStatus: 0, createTime: '2026-11-24 09:36' },
]

export const myComments = [
  { id: 1, postTitle: '考研数学复习经验分享：如何高效刷题', content: '按专题刷确实比按套卷更有效，感谢分享。', createTime: '2026-11-23 19:02' },
  { id: 2, postTitle: '打卡第 30 天：早上七点的自习室真的很有治愈感', content: '同感，早上的光线最好。', createTime: '2026-11-21 07:45' },
  { id: 3, postTitle: '关于预约座位占用的一些建议', content: '建议超时 20 分钟就释放，30 分钟有点久。', createTime: '2026-11-18 16:30' },
]
