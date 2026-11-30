/**
 * 马卡龙标签的「语义槽位」映射
 *
 * 色值只在 styles/index.css 的 .tag-macaron--* 里定义一次，页面只回答
 * 「这个状态属于哪一类」，不出现任何十六进制色值。好处：
 *   1. 改色只改一处，全站同步；
 *   2. 状态 → 颜色的判断集中在这里，各页面不会各写一版；
 *   3. 新增状态时漏配会退化成 neutral 灰，不会渲染出 Element 默认蓝。
 *
 * 槽位对照：
 *   warning  待使用 / 待处理 / 预警   #FFF7E6 / #D46B08
 *   success  正常 / 已签到 / 已发布   #F6FFED / #389E0D
 *   info     已完成 / 信息类          #E6F4FF / #0958D9
 *   danger   已取消 / 已释放 / 封禁   #FFF1F0 / #CF1322
 *   violet   角色 / 分类 / 辅助信息   #F9F0FF / #531DAB
 *   pink     次要分类 / 生活类内容     #FFF0F6 / #C41D7F
 *   neutral  停用 / 草稿 / 默认       #F4F4F5 / #52525B
 */

export const TAG_TONES = ['warning', 'success', 'info', 'danger', 'violet', 'pink', 'neutral']

/**
 * 拼装标签类名
 * @param {string} tone  语义槽位，非法值退回 neutral
 * @param {{ dot?: boolean, flat?: boolean }} options
 *        dot  前置 5px 圆点 —— 状态列建议开启，读起来更快
 *        flat 轻标签（字重 500）—— 分类、类型这类非状态信息
 */
export function tagClass(tone = 'neutral', options = {}) {
  const safe = TAG_TONES.includes(tone) ? tone : 'neutral'
  const { dot = true, flat = false } = options
  return [
    'tag-macaron',
    `tag-macaron--${safe}`,
    dot ? 'tag-macaron--dot' : '',
    flat ? 'tag-macaron--flat' : '',
  ]
    .filter(Boolean)
    .join(' ')
}

/* --------------------------------------------------------------------------
   业务字典 → 槽位
   -------------------------------------------------------------------------- */

/** 预约状态：0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 / 4 已签到 */
const RESERVE_TONE = {
  0: 'warning',
  1: 'info',
  2: 'danger',
  3: 'danger',
  4: 'success',
}

export const reserveTagClass = (status) => tagClass(RESERVE_TONE[status])

/** 账号 / 管理员 / 自习室：启用一侧按 success，另一侧按语义分开 */
export const accountTagClass = (status) => tagClass(status === 1 ? 'success' : 'danger')

export const roomTagClass = (status) => tagClass(status === 1 ? 'success' : 'neutral')

export const publishTagClass = (status) => tagClass(status === 1 ? 'success' : 'neutral')

export const handleTagClass = (status) => tagClass(status === 1 ? 'success' : 'warning')

/* --------------------------------------------------------------------------
   审计日志「操作对象」类型 → 槽位
   --------------------------------------------------------------------------
   12 种 target.type 按「实体性质」分组，而不是按字母序轮流上色：
     人（用户 / 管理员）       success  绿
     空间资源（座位 / 自习室 / 预约） info  蓝
     内容（帖子 / 评论 / 反馈）      warning  橙
     对外发布（资讯 / 公告 / 轮播）   pink    粉
     系统字典（分类）           violet   紫
   新增类型漏配时退成 neutral 灰，不会出现 Element 默认蓝。
   -------------------------------------------------------------------------- */

const TARGET_TONE = {
  user: 'success',
  admin: 'success',
  seat: 'info',
  room: 'info',
  reservation: 'info',
  post: 'warning',
  comment: 'warning',
  feedback: 'warning',
  news: 'pink',
  announcement: 'pink',
  banner: 'pink',
  category: 'violet',
}

/** 操作对象类型标签：轻标签，颜色随实体类型 */
export const targetTagClass = (key) => tagClass(TARGET_TONE[key] || 'neutral', { dot: false, flat: true })

/* --------------------------------------------------------------------------
   帖子分类 → 槽位（按分类名而非 ID 判定）
   --------------------------------------------------------------------------
   分类是运营在「分类管理」里随时可增删的业务字典（C11 拉取），ID 会漂移、
   名称才是语义载体。所以这里按「名称」判定，名称改了什么颜色就跟着变。

   兜底策略：表里没有、关键词也认不出的分类 → neutral 浅灰。
   宁可灰，也不要随机上色——随机会让两个不相干的分类撞成同色，
   也会让"新增了一个分类"看起来像换了一版主题。
   需要给新分类上色时，往 CATEGORY_TONE 加一行即可，无需动 CSS。
   -------------------------------------------------------------------------- */

/** 精确匹配表：命中即定色，优先级最高 */
const CATEGORY_TONE = {
  学习交流: 'info',
  自习区: 'info',
  研讨区: 'violet',
  静音区: 'success',
  学习打卡: 'info',
  考研考公: 'violet',
  经验分享: 'success',
  经验交流: 'success',
  资料分享: 'success',
  求助问答: 'warning',
  闲置求助: 'warning',
  活动通知: 'violet',
  闲聊灌水: 'pink',
}

/**
 * 关键词兜底：名称里带这几个词就归到对应色系，用于运营自拟的分类名。
 * 顺序有意义——「学习经验分享」应判绿（经验），不是蓝（学习），
 * 所以「经验 / 分享」排在「学习」前面。
 */
const CATEGORY_KEYWORDS = [
  [/(求助|问答|提问|疑问|答疑|问题)/, 'warning'],
  [/(经验|分享|心得|总结|干货)/, 'success'],
  [/(学习|自习|资料|课程|笔记|打卡|备考)/, 'info'],
  [/(研讨|讨论|会议|沙龙)/, 'violet'],
  [/(静音|安静|专注|沉浸)/, 'success'],
  [/(活动|通知|公告|招募|组队)/, 'violet'],
  [/(闲聊|灌水|日常|吐槽|生活|树洞)/, 'pink'],
]

/**
 * 分类名 → 槽位
 * @param {string} name 分类名称（后端 postCategories[].name）
 * @returns {string} 语义槽位，认不出时返回 neutral
 */
export function categoryTone(name) {
  const key = String(name || '').trim()
  if (!key || key === '未分类') return 'neutral'
  if (CATEGORY_TONE[key]) return CATEGORY_TONE[key]
  const hit = CATEGORY_KEYWORDS.find(([pattern]) => pattern.test(key))
  return hit ? hit[1] : 'neutral'
}

/** 帖子分类标签：轻标签（无圆点、500 字重），颜色随分类名变化 */
export const categoryTagClass = (name) => tagClass(categoryTone(name), { dot: false, flat: true })

/**
 * 只返回修饰类（不带 .tag-macaron 的尺寸 / 内边距），
 * 供「分类管理」页那种自绘方块复用同一套 --tag-bg / --tag-fg 变量
 */
export const categoryTint = (name) => `tag-macaron--${categoryTone(name)}`
