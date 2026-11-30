/**
 * 全局常量：业务错误码 + 状态枚举 + label 辅助函数
 *
 * 数据来源：《自习室预约选座系统 接口文档 V1.0》
 *   - 错误码：2.4 业务错误码表
 *   - 枚举：附录 B 状态枚举速查
 * 约定：枚举一律用「码值 -> 中文」的纯对象表达，取值顺序与文档一致，
 *      便于直接 v-for 生成筛选下拉，也便于按码值取 label。
 */

/* ==========================================================================
   一、业务错误码 -> 中文提示
   ========================================================================== */

export const ERROR_MSG = {
  1: 'success',
  0: '操作失败',

  // 1xxx 账户
  1001: '用户名已存在',
  1002: '用户名或密码错误',
  1003: '账号已被封禁',
  1004: '旧密码错误',
  1005: '管理员账号已停用',
  1006: '需强制修改密码',
  1007: '不能停用当前账号',
  1008: '管理员用户名已存在',

  // 2xxx 预约
  2001: '座位在该时段已被预约',
  // 2002 是「状态不可操作」的通用冲突码：用户取消(C17)与管理员代核销(B52)共用，
  // 因此这里的兜底文案取中性表述，具体场景由页面用专属文案覆盖
  2002: '该预约当前状态不可操作',
  2003: '自习室不存在或不可预约',
  2004: '您已预约该时段座位',
  2005: '预约日期不合法',
  2006: '该时段不可预约',
  2007: '预约不存在或无权操作',
  2008: '未到签到时间',
  2009: '已过签到时间',
  2010: '该预约不可签到',

  // 3xxx 帖子
  3001: '帖子不存在或已删除',

  // 4xxx 内容与资源约束（文档中 4005 未定义，故不映射）
  4001: '内容不存在或已删除',
  4002: '自习室存在未完成预约，禁止删除',
  4003: '分类下仍有自习室，禁止删除',
  4004: '座位存在未完成预约，禁止删除',
  4006: '分类下仍有内容，禁止删除',
  4007: '分类名称已存在',
}

/** 成功业务码 */
export const SUCCESS_CODE = 1

/**
 * 取错误码对应的中文提示
 * @param {number} code 业务码
 * @param {string} [fallback] 未收录时的兜底文案
 * @returns {string}
 */
export function errorMessage(code, fallback = '操作失败') {
  return ERROR_MSG[code] || fallback
}

/* ==========================================================================
   二、状态枚举
   ========================================================================== */

/** 用户账号状态 */
export const accountStatus = { 1: '正常', 0: '封禁' }

/** 管理员状态 */
export const adminStatus = { 1: '启用', 0: '停用' }

/** 自习室状态 */
export const roomStatus = { 1: '开放', 0: '关闭' }

/**
 * 预约状态
 *
 * 4 为签到核销新增（PRD V2.9 / 接口文档 V1.4）：C32 自助签到或 B52 管理员代核销后进入，
 * 记录仍占用座位直到时段结束，随后由定时任务 4→1 结单。
 * 因此 **0 与 4 同属「有效占用」**（后端生成列口径 reserve_status IN (0,4)），
 * 判断「是否已被占用 / 是否算有效预约」时不能只认 0。
 * 中文名与后端 ReservationStatus 保持一致，避免两端文案漂移。
 */
export const reserveStatus = { 0: '待使用', 1: '已完成', 2: '已取消', 3: '已释放', 4: '已签到' }

/** 反馈处理状态 */
export const handleStatus = { 0: '未处理', 1: '已处理' }

/** 资讯 / 公告发布状态 */
export const publishStatus = { 0: '草稿', 1: '已发布' }

/** 时段编码 */
export const timeSlot = { 1: '上午', 2: '下午', 3: '晚间' }

/** 座位展示状态（后端派生，selected 为纯前端态，不落库） */
export const seatVisualStatus = { available: '可选', reserved: '已约' }

/** 反馈类型 */
export const feedbackType = { 1: '系统问题', 2: '环境建议' }

/** 座位方位标记 */
export const seatLandmark = { 0: '无', 1: '讲台', 2: '入口' }

/* ==========================================================================
   三、label 辅助函数
   ========================================================================== */

/**
 * 从枚举字典取中文 label
 * @param {Record<string|number, string>} dict 枚举字典
 * @param {string|number|null|undefined} value 码值
 * @param {string} [fallback='—'] 空值兜底
 * @returns {string}
 */
export function labelOf(dict, value, fallback = '—') {
  if (value === null || value === undefined || value === '') return fallback
  return dict[value] ?? fallback
}

/**
 * 把枚举字典转成下拉选项，数字键自动还原为 number
 * @param {Record<string|number, string>} dict 枚举字典
 * @returns {{ value: string|number, label: string }[]}
 */
export function optionsOf(dict) {
  return Object.entries(dict).map(([value, label]) => ({
    value: Number.isNaN(Number(value)) ? value : Number(value),
    label,
  }))
}

/** 账号状态 label */
export const accountStatusLabel = (value, fallback) => labelOf(accountStatus, value, fallback)
/** 管理员状态 label */
export const adminStatusLabel = (value, fallback) => labelOf(adminStatus, value, fallback)
/** 自习室状态 label */
export const roomStatusLabel = (value, fallback) => labelOf(roomStatus, value, fallback)
/** 预约状态 label */
export const reserveStatusLabel = (value, fallback) => labelOf(reserveStatus, value, fallback)
/** 反馈处理状态 label */
export const handleStatusLabel = (value, fallback) => labelOf(handleStatus, value, fallback)
/** 发布状态 label */
export const publishStatusLabel = (value, fallback) => labelOf(publishStatus, value, fallback)
/** 时段 label */
export const timeSlotLabel = (value, fallback) => labelOf(timeSlot, value, fallback)
/** 反馈类型 label */
export const feedbackTypeLabel = (value, fallback) => labelOf(feedbackType, value, fallback)
