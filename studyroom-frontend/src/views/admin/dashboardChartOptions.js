/**
 * 数据看板 ECharts 配置工厂
 *
 * 为什么单独抽一个文件：
 *   1. 配置是纯数据（无副作用、不碰 DOM），可以脱离 Vue 单独做单测与截图验证；
 *   2. 五张图共用同一套坐标轴 / tooltip / 渐变语言，抽出来后「清爽感」是统一的，
 *      而不是每个函数里各写一遍不同深浅的灰；
 *   3. 视图层只负责「取数 -> 调工厂 -> setOption」，换图表库时改动面收敛在一处。
 *
 * 配色纪律（对齐 Tlias 报表的观感）：
 *   - 主蓝 #1677FF 负责「趋势 / 主指标」，永远是画面主角；
 *   - 强调色只在需要「区分」的地方出现（环形图分类、柱状图分类、状态构成），
 *     不用于装饰；
 *   - 所有网格线一律浅灰虚线，坐标轴实线全部去掉 —— 报表的干净程度来自
 *     「少画线」，不是来自把线画细。
 */

/** 图表绘制区高度（px）。320 是「饼图能呼吸、页面不冗长」的平衡点 */
export const CHART_HEIGHT = 320
/** 首行两张图略高，给折线留出纵向空间 */
export const CHART_HEIGHT_LG = 360

/** 分类色调：蓝 / 薄荷 / 橙 / 紫 / 青 / 玫红 / 靛，相邻色相至少差 60° */
export const PALETTE = ['#1677FF', '#10B981', '#F59E0B', '#8B5CF6', '#06B6D4', '#F43F5E', '#6366F1']

/** 预约状态色，与列表页标签体系一致，看板不另起一套 */
export const STATUS_COLORS = {
  pending: '#1677FF',
  checkedIn: '#10B981',
  completed: '#8B5CF6',
  cancelled: '#F59E0B',
  released: '#94A3B8',
}

const MONO = "'SFMono-Regular', 'JetBrains Mono', Menlo, Consolas, monospace"
const FONT = "'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei', 'Noto Sans SC', sans-serif"
const INK = '#0F172A'
const INK_SOFT = '#475569'
const MUTED = '#94A3B8'
const GRID_LINE = '#EFF2F7'

/** #RRGGBB -> rgba(r,g,b,a)，用于渐变停靠点与阴影 */
function rgba(hex, alpha) {
  const value = hex.replace('#', '')
  const r = parseInt(value.slice(0, 2), 16)
  const g = parseInt(value.slice(2, 4), 16)
  const b = parseInt(value.slice(4, 6), 16)
  return `rgba(${r}, ${g}, ${b}, ${alpha})`
}

/** 纵向渐变（上浅下深 / 上实下透），柱体用它做出玻璃质感 */
function verticalGradient(hex, fromAlpha = 1, toAlpha = 0.45) {
  return {
    type: 'linear',
    x: 0,
    y: 0,
    x2: 0,
    y2: 1,
    colorStops: [
      { offset: 0, color: rgba(hex, fromAlpha) },
      { offset: 1, color: rgba(hex, toAlpha) },
    ],
  }
}

/** 统一的浮层样式：白底、发丝描边、无箭头，避免默认深色 tooltip 破坏白卡风格 */
const tooltipBase = {
  backgroundColor: 'rgba(255, 255, 255, 0.98)',
  borderColor: '#E8EDF5',
  borderWidth: 1,
  padding: [9, 12],
  textStyle: { color: INK_SOFT, fontSize: 12, fontFamily: FONT },
  extraCssText: 'box-shadow: 0 10px 30px rgba(15, 23, 42, 0.10); border-radius: 8px;',
}

/** 只留水平虚线，X/Y 轴线与刻度全部隐藏 */
const splitLine = { lineStyle: { color: GRID_LINE, type: [4, 4], width: 1 } }

/** 文本超长截断，给横向条形图的类目轴留出可读宽度 */
function ellipsis(text, max) {
  const value = String(text ?? '')
  return value.length > max ? `${value.slice(0, max)}…` : value
}

/* ==========================================================================
   1. 近 7 天预约趋势（平滑折线 + 淡渐变面积）
   ========================================================================== */

/**
 * @param {Array<{date:string, count:number}>} points 恒 7 个点，缺数据已由后端补 0
 * @param {'create'|'used'} type 决定文案（新增 / 结单），不改变绘图
 */
export function trendOption(points, type = 'create') {
  const dates = points.map((item) => item.date)
  const values = points.map((item) => Number(item.count || 0))
  const total = values.reduce((sum, value) => sum + value, 0)
  const label = type === 'create' ? '新增预约' : '结单量'

  return {
    animationDuration: 900,
    animationEasing: 'cubicOut',
    // top 给「日均」markLine 的标签留位置，否则会被裁掉
    grid: { left: 4, right: 20, top: 34, bottom: 4, containLabel: true },
    tooltip: {
      ...tooltipBase,
      trigger: 'axis',
      axisPointer: { type: 'line', lineStyle: { color: '#CBD5E1', type: [4, 4], width: 1 } },
      formatter: (params) => {
        const item = params?.[0]
        if (!item) return ''
        return `<div style="font-size:12px;color:${MUTED};margin-bottom:2px">${item.axisValue}</div>
          <div style="display:flex;align-items:center;gap:6px">
            ${item.marker}<span>${label}</span>
            <b style="margin-left:auto;font-family:${MONO}">${item.value}</b>
            <span style="color:${MUTED}">单</span>
          </div>`
      },
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: dates,
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: {
        color: MUTED,
        fontSize: 12,
        fontFamily: MONO,
        margin: 12,
        // 接口给的是 yyyy-MM-dd，轴上只留 MM-DD：年份在报表语境里是噪音
        formatter: (value) => String(value).slice(5),
      },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitNumber: 4,
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: MUTED, fontSize: 12, fontFamily: MONO },
      splitLine,
    },
    series: [
      {
        name: label,
        type: 'line',
        smooth: 0.4,
        showSymbol: false,
        symbol: 'circle',
        symbolSize: 8,
        data: values,
        lineStyle: {
          width: 3,
          color: PALETTE[0],
          shadowColor: rgba(PALETTE[0], 0.28),
          shadowBlur: 14,
          shadowOffsetY: 8,
        },
        itemStyle: { color: PALETTE[0], borderColor: '#fff', borderWidth: 2 },
        emphasis: { scale: 1.4, focus: 'series' },
        // 面积从主色 22% 渐到全透明，只做「托底」不抢折线
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: rgba(PALETTE[0], 0.26) },
              { offset: 0.6, color: rgba(PALETTE[0], 0.05) },
              { offset: 1, color: rgba(PALETTE[0], 0) },
            ],
          },
        },
        markLine: total
          ? {
              silent: true,
              symbol: 'none',
              lineStyle: { color: '#CBD5E1', type: [4, 4], width: 1 },
              label: {
                formatter: (params) => `日均 ${Math.round(params.value)}`,
                position: 'insideEndTop',
                color: MUTED,
                fontSize: 12,
                fontFamily: MONO,
              },
              data: [{ type: 'average' }],
            }
          : undefined,
      },
    ],
  }
}

/* ==========================================================================
   2. 环形图（自习室分类 / 时段偏好共用）
   ========================================================================== */

/**
 * @param {Array<{name:string, value:number}>} items 已排好序的切片
 * @param {string} centerLabel 中心文字标签（「自习室总数」/「预约总量」）
 * @param {string} unit tooltip 与图例的单位
 */
export function donutOption(items, { centerLabel = '总计', unit = '个' } = {}) {
  const data = items.map((item, index) => ({
    name: item.name,
    value: Number(item.value || 0),
    itemStyle: { color: PALETTE[index % PALETTE.length] },
  }))
  const total = data.reduce((sum, item) => sum + item.value, 0)

  // 中心文字：graphic group 锚定在 canvas 中心，内部两行相对排版。
  //
  // 之前是两条独立的 text，分别写 top: 42% / 55% —— 那是按某一个具体卡高凑出来的
  // 视觉重心，卡片被栅格拉高（320 → 380）或图例换行把绘图区压矮时，环心随容器变化，
  // 文字却停在旧比例上，于是「文字偏了」。
  //
  // 现在 group 用 left:'center' / top:'middle'，语义是「把包围盒中心放在 canvas 中心」；
  // 而饼图的 center 也是 ['50%','50%']，两个锚点是同一个点，容器怎么变都不会分离。
  // 组内两行用固定 y 相对排版，只有行距是常量，不再有任何跟随高度的比例值。
  return {
    animationDuration: 900,
    animationEasing: 'cubicOut',
    tooltip: {
      ...tooltipBase,
      trigger: 'item',
      formatter: (params) =>
        `<div style="display:flex;align-items:center;gap:6px">
          ${params.marker}<span>${params.name}</span>
          <b style="margin-left:12px;font-family:${MONO}">${params.value}</b>
          <span style="color:${MUTED}">${unit} · ${params.percent}%</span>
        </div>`,
    },
    graphic: [
      {
        type: 'group',
        silent: true,
        z: 10,
        left: 'center',
        top: 'middle',
        children: [
          // 透明占位矩形：把整个 group 的包围盒固定成以 (0,0) 为中心的 120×54。
          // 这一步是关键 —— 若没有它，group 的 bounding 由两行文字的实际字高拼出来
          // （30px 数字 + 11px 标签），bounding 中心落在两行之间偏下的位置，
          // 对齐到圆心后整块文字就会低几像素。有了它，锚点就是圆心本身，
          // 与容器高度、字号微调彻底解耦。
          {
            type: 'rect',
            shape: { x: -60, y: -30, width: 120, height: 60 },
            style: { fill: 'transparent' },
            silent: true,
          },
          {
            type: 'text',
            // 字号回调到 28/13 后，间距按「数字半高 14 + 空隙 6 + 标签半高 6.5」重算：
            // 数字块占 -30..-2、标签占 +3.5..+16.5，整块视觉中心落在圆心上方约 6px，
            // 保持「数字是主体、略微偏上」的观感。
            y: -16,
            style: {
              text: String(total),
              textAlign: 'center',
              textVerticalAlign: 'middle',
              fill: INK,
              font: `600 28px ${MONO}`,
            },
          },
          {
            type: 'text',
            y: 10,
            style: {
              text: centerLabel,
              textAlign: 'center',
              textVerticalAlign: 'middle',
              fill: '#8A94A6',
              font: `400 13px ${FONT}`,
            },
          },
        ],
      },
    ],
    series: [
      {
        name: centerLabel,
        type: 'pie',
        radius: ['58%', '82%'],
        center: ['50%', '50%'],
        startAngle: 90,
        // 静止态用 2px 卡片底色描边把相邻色块「切开」：1px 在窄环上会糊成一片，
        // 3px 又像一道裂缝。这个描边只在静止态存在，悬停态显式清零（见 emphasis）
        itemStyle: { borderColor: '#FFFFFF', borderWidth: 2, borderRadius: 4 },
        label: { show: false },
        labelLine: { show: false },
        // 悬停只做「浮起」：放大 4px + 轻投影，**不再带描边**。
        // 坑在这里：emphasis 会继承基础 itemStyle 的白描边，而 scaleSize 是按半径外扩，
        // 描边跟着一起被放大 → 看起来就是一圈很粗、很扎眼的白边。
        // 所以必须显式 borderWidth: 0，让高亮的那一瓣与邻瓣直接贴合。
        emphasis: {
          scale: true,
          scaleSize: 4,
          itemStyle: {
            borderColor: 'transparent',
            borderWidth: 0,
            shadowBlur: 16,
            shadowColor: 'rgba(15, 23, 42, 0.14)',
            shadowOffsetY: 2,
          },
        },
        data,
      },
    ],
  }
}

/* ==========================================================================
   3. 热门自习室 TOP5（横向条形）
   ========================================================================== */

/**
 * @param {Array<{roomName:string, count:number}>} items 已按 count 倒序
 */
export function hotRoomOption(items) {
  const data = items.map((item) => ({
    name: item.roomName,
    value: Number(item.count || 0),
  }))
  const rankOne = data[0]?.value || 0

  return {
    animationDuration: 700,
    animationDelay: (index) => index * 70,
    grid: { left: 0, right: 46, top: 8, bottom: 4, containLabel: true },
    tooltip: {
      ...tooltipBase,
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(22, 119, 255, 0.05)' } },
      formatter: (params) => {
        const item = params?.[0]
        if (!item) return ''
        const percent = rankOne ? Math.round((item.value / rankOne) * 100) : 0
        return `<div style="display:flex;align-items:center;gap:6px">
          ${item.marker}<span>${item.name}</span>
          <b style="margin-left:12px;font-family:${MONO}">${item.value}</b>
          <span style="color:${MUTED}">单</span>
        </div>
        <div style="margin-top:2px;font-size:12px;color:${MUTED}">相当于榜首的 ${percent}%</div>`
      },
    },
    xAxis: { type: 'value', show: false, max: rankOne ? Math.ceil(rankOne * 1.08) : undefined },
    yAxis: {
      type: 'category',
      // inverse：分数最高的排最上面，与「排行榜」的阅读顺序一致
      inverse: true,
      data: data.map((item) => item.name),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: {
        color: INK_SOFT,
        fontSize: 12,
        fontFamily: FONT,
        margin: 12,
        formatter: (value) => ellipsis(value, 7),
      },
    },
    series: [
      {
        type: 'bar',
        barWidth: 16,
        // 轨道条让「短条」也有视觉参照，避免一眼看不出差距
        showBackground: true,
        backgroundStyle: { color: '#F4F7FC', borderRadius: 7 },
        data: data.map((item, index) => ({
          value: item.value,
          itemStyle: {
            borderRadius: [0, 7, 7, 0],
            // 名次只做「轻微降权」，不做成一条比一条淡的灰条：
            // 淡到看不见的条形读不出数值，反而要去看标签。
            // 榜首实心主蓝，其余统一为半透明的同色渐变，一眼看出谁是第一
            color:
              index === 0
                ? {
                    type: 'linear',
                    x: 0,
                    y: 0,
                    x2: 1,
                    y2: 0,
                    colorStops: [
                      { offset: 0, color: '#1677FF' },
                      { offset: 1, color: '#69B1FF' },
                    ],
                  }
                : {
                    type: 'linear',
                    x: 0,
                    y: 0,
                    x2: 1,
                    y2: 0,
                    colorStops: [
                      { offset: 0, color: 'rgba(22, 119, 255, 0.62)' },
                      { offset: 1, color: 'rgba(22, 119, 255, 0.42)' },
                    ],
                  },
          },
        })),
        label: {
          show: true,
          position: 'right',
          distance: 10,
          color: INK_SOFT,
          fontSize: 12,
          fontWeight: 600,
          fontFamily: MONO,
          formatter: (params) => params.value,
        },
        emphasis: { itemStyle: { shadowBlur: 12, shadowColor: 'rgba(22, 119, 255, 0.35)' } },
      },
    ],
  }
}

/* ==========================================================================
   4. 帖子分类分布（圆角柱 + 分色渐变）
   ========================================================================== */

/**
 * @param {Array<{categoryName:string, count:number}>} items
 */
export function postCategoryOption(items) {
  const names = items.map((item) => item.categoryName)
  const values = items.map((item) => Number(item.count || 0))

  return {
    animationDuration: 800,
    animationDelay: (index) => index * 60,
    // top 留出柱顶数值的位置
    grid: { left: 4, right: 8, top: 30, bottom: 4, containLabel: true },
    tooltip: {
      ...tooltipBase,
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(15, 23, 42, 0.04)' } },
      formatter: (params) => {
        const item = params?.[0]
        if (!item) return ''
        return `<div style="display:flex;align-items:center;gap:6px">
          ${item.marker}<span>${item.name}</span>
          <b style="margin-left:12px;font-family:${MONO}">${item.value}</b>
          <span style="color:${MUTED}">条</span>
        </div>`
      },
    },
    xAxis: {
      type: 'category',
      data: names,
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: {
        color: '#64748B',
        fontSize: 12,
        fontFamily: FONT,
        interval: 0,
        margin: 10,
        formatter: (value) => ellipsis(value, 5),
      },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitNumber: 4,
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { show: false },
      splitLine,
    },
    series: [
      {
        type: 'bar',
        barWidth: 24,
        data: values.map((value, index) => {
          const color = PALETTE[index % PALETTE.length]
          return {
            value,
            itemStyle: {
              borderRadius: [6, 6, 0, 0],
              color: verticalGradient(color, 1, 0.42),
              shadowColor: rgba(color, 0.22),
              shadowBlur: 10,
              shadowOffsetY: 4,
            },
          }
        }),
        label: {
          show: true,
          position: 'top',
          distance: 8,
          color: INK,
          fontSize: 12,
          fontWeight: 600,
          fontFamily: MONO,
          formatter: (params) => params.value,
        },
        emphasis: { itemStyle: { shadowBlur: 16, shadowOffsetY: 6 } },
      },
    ],
  }
}
