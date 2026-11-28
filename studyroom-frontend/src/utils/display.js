/**
 * 展示层小工具：封面配色、文本截断、数字格式化
 *
 * 这些逻辑只影响「怎么显示」，不参与业务判定，统一收在这里避免各页面各写一套。
 */

/** 封面可选色调，与 RoomCover 的类名一一对应 */
const TONES = ['blue', 'green', 'amber', 'violet']

/**
 * 按分类 id 取一个稳定的封面色调
 * 同一分类永远得到同一种颜色，新增分类自动轮转，不会出现 undefined 类名
 * @param {number|string|null|undefined} categoryId
 * @returns {'blue'|'green'|'amber'|'violet'}
 */
export function categoryTone(categoryId) {
  const id = Number(categoryId)
  if (!Number.isFinite(id) || id <= 0) return 'blue'
  return TONES[(id - 1) % TONES.length]
}

/**
 * 轮播配色：按序号循环，保证相邻两张观感不同
 * @param {number} index
 * @returns {'deep'|'sky'|'ink'}
 */
export function bannerTone(index) {
  return ['deep', 'sky', 'ink'][index % 3]
}

/**
 * 截断长文本（按字符数，超出补省略号）
 * @param {string|null|undefined} text
 * @param {number} [max=80]
 * @returns {string}
 */
export function excerpt(text, max = 80) {
  const value = (text || '').trim()
  if (!value) return ''
  return value.length > max ? `${value.slice(0, max)}…` : value
}

/**
 * 序号补零：1 -> 01
 * @param {number} value
 * @returns {string}
 */
export function pad2(value) {
  return String(value).padStart(2, '0')
}
