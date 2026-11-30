<script setup>
/**
 * 数据看板（报表版）
 *
 * B48 GET /admin/dashboard/stats            统计卡片（存量快照）
 * B49 GET /admin/dashboard/trends           近 7 天趋势（type=create / used）
 * B50 GET /admin/dashboard/room-category    自习室分类分布
 * B51 GET /admin/dashboard/post-category    帖子分类分布
 * B53 GET /admin/dashboard/hot-rooms        热门自习室 TOP5
 * B54 GET /admin/dashboard/time-slots       用户预约时段偏好
 *
 * 视觉方向：工业实用（报表级仪表盘）—— 发丝描边白卡、等宽数字、极浅虚线网格、
 * 单一品牌蓝压场，多色只出现在「需要区分数据」的地方。图表配置全部抽到
 * `dashboardChartOptions.js`，本文件只负责取数、摆版和交互。
 *
 * 图表时序：数据回来 -> nextTick（DOM 就绪）-> init + setOption。
 * 自适应：window.resize + ResizeObserver（侧栏折叠、栅格换行都不会把图画歪）。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { Calendar, ChatLineSquare, Document, OfficeBuilding, Refresh } from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  GraphicComponent,
  GridComponent,
  MarkLineComponent,
  TooltipComponent,
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

import {
  getHotRooms,
  getPostCategoryStats,
  getRoomCategoryStats,
  getStats,
  getTimeSlotPreference,
  getTrends,
} from '@/api/admin/dashboard'
import { now } from '@/utils/time'
import {
  STATUS_COLORS,
  PALETTE,
  donutOption,
  hotRoomOption,
  postCategoryOption,
  trendOption,
} from './dashboardChartOptions'

echarts.use([
  LineChart,
  PieChart,
  BarChart,
  GridComponent,
  TooltipComponent,
  GraphicComponent,
  MarkLineComponent,
  CanvasRenderer,
])

/* ==========================================================================
   状态
   ========================================================================== */

const stats = ref(null)
const trendPoints = ref([])
const roomCategoryStats = ref([])
const postCategoryStats = ref([])
const hotRoomStats = ref([])
const slotStats = ref([])

const loading = reactive({ stats: false, trend: false, pie: false, bar: false, hot: false, slot: false })
const trendType = ref('create')
const updatedAt = ref('')
const bootError = ref(false)

const trendEl = ref(null)
const roomPieEl = ref(null)
const slotPieEl = ref(null)
const hotEl = ref(null)
const postEl = ref(null)

/** @type {echarts.ECharts | null} */
let trendChart = null
/** @type {echarts.ECharts | null} */
let roomPieChart = null
/** @type {echarts.ECharts | null} */
let slotPieChart = null
/** @type {echarts.ECharts | null} */
let hotChart = null
/** @type {echarts.ECharts | null} */
let postChart = null
let observer = null
let rafId = 0

/* ==========================================================================
   派生展示值
   ========================================================================== */

const iconMap = { room: OfficeBuilding, reservation: Calendar, news: Document, post: ChatLineSquare }

/** 顶部 4 张卡片：字段与单位严格对应 B48 */
const cards = computed(() => {
  const data = stats.value || {}
  return [
    { key: 'room', tone: 'blue', label: '在营自习室', value: data.roomCount, unit: '间' },
    { key: 'reservation', tone: 'green', label: '有效预约', value: data.effectiveCount, unit: '次' },
    { key: 'news', tone: 'amber', label: '资讯总量', value: data.newsCount, unit: '篇' },
    { key: 'post', tone: 'violet', label: '帖子总量', value: data.postCount, unit: '条' },
  ]
})

/**
 * 预约状态构成：把 B48 的五个计数摊成一条比例条
 *
 * 五个状态互斥且并集为全量，所以比例条加起来正好 100% —— 这比五个并排数字
 * 更容易看出「待使用 / 已签到 / 已完成 / 已取消 / 已释放」的相对体量。
 */
const statusSegments = computed(() => {
  const data = stats.value
  if (!data) return []
  const raw = [
    { key: 'pending', label: '待使用', value: Number(data.pendingCount || 0), color: STATUS_COLORS.pending },
    { key: 'checkedIn', label: '已签到', value: Number(data.checkedInCount || 0), color: STATUS_COLORS.checkedIn },
    { key: 'completed', label: '已完成', value: Number(data.completedCount || 0), color: STATUS_COLORS.completed },
    { key: 'cancelled', label: '已取消', value: Number(data.cancelCount || 0), color: STATUS_COLORS.cancelled },
    { key: 'released', label: '已释放', value: Number(data.releasedCount || 0), color: STATUS_COLORS.released },
  ]
  const total = raw.reduce((sum, item) => sum + item.value, 0)
  return raw.map((item) => ({
    ...item,
    percent: total ? (item.value / total) * 100 : 0,
  }))
})

const cancelRateText = computed(() => {
  const rate = Number(stats.value?.cancelRate || 0)
  return `${(rate * 100).toFixed(1)}%`
})

const roomTotal = computed(() =>
  roomCategoryStats.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
)

const postTotal = computed(() =>
  postCategoryStats.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
)

const slotTotal = computed(() =>
  slotStats.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
)

/** 环形图切片：自习室分类 */
const roomSlices = computed(() =>
  roomCategoryStats.value.map((item) => ({
    name: item.categoryName,
    value: Number(item.count || 0),
  })),
)

/** 环形图切片：时段偏好（顺序即字典 code 顺序：上午 / 下午 / 晚间） */
const slotSlices = computed(() =>
  slotStats.value.map((item) => ({
    name: item.slotName,
    value: Number(item.count || 0),
  })),
)

/**
 * 图例：HTML 而不是 ECharts legend
 *
 * 报表里图例要承担「数值 + 占比」的信息，ECharts legend 的富文本要拼 formatter，
 * 排版还固定在图表内部；换成 HTML 后可以跟卡片宽度自适应换行，
 * 也能做 hover 高亮联动（见 highlightSlice）。
 */
const roomLegend = computed(() => {
  const total = roomTotal.value
  return roomCategoryStats.value.map((item, index) => {
    const value = Number(item.count || 0)
    return {
      name: item.categoryName,
      value,
      percent: total ? Math.round((value / total) * 1000) / 10 : 0,
      color: PALETTE[index % PALETTE.length],
    }
  })
})

const slotLegend = computed(() => {
  const total = slotTotal.value
  return slotStats.value.map((item, index) => {
    const value = Number(item.count || 0)
    return {
      name: item.slotName,
      range: `${item.startTime}–${item.endTime}`,
      value,
      percent: total ? Math.round((value / total) * 1000) / 10 : 0,
      color: PALETTE[index % PALETTE.length],
    }
  })
})

/**
 * 数字展示：空值用破折号，避免 0 和「没加载到」看起来一样
 * @param {number|undefined|null} value
 * @returns {string}
 */
function displayNumber(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) return '—'
  return Number(value).toLocaleString('zh-CN')
}

/* ==========================================================================
   图表实例
   ========================================================================== */

/** 首次进入时按容器初始化，之后只 setOption 复用实例 */
function ensureCharts() {
  if (!trendChart && trendEl.value) trendChart = echarts.init(trendEl.value)
  if (!roomPieChart && roomPieEl.value) roomPieChart = echarts.init(roomPieEl.value)
  if (!slotPieChart && slotPieEl.value) slotPieChart = echarts.init(slotPieEl.value)
  if (!hotChart && hotEl.value) hotChart = echarts.init(hotEl.value)
  if (!postChart && postEl.value) postChart = echarts.init(postEl.value)
}

/** 单图重绘：各自数据到达就画自己的，互不等待 */
function renderTrend() {
  trendChart?.setOption(trendOption(trendPoints.value, trendType.value), true)
}
function renderRoomPie() {
  roomPieChart?.setOption(
    donutOption(roomSlices.value, { centerLabel: '自习室总数', unit: '间' }),
    true,
  )
}
function renderSlotPie() {
  slotPieChart?.setOption(
    donutOption(slotSlices.value, { centerLabel: '预约总量', unit: '单' }),
    true,
  )
}
function renderHot() {
  hotChart?.setOption(hotRoomOption(hotRoomStats.value), true)
}
function renderPost() {
  postChart?.setOption(postCategoryOption(postCategoryStats.value), true)
}

/** 窗口缩放：rAF 合并高频事件，避免连续 resize 卡顿 */
function handleResize() {
  if (rafId) return
  rafId = requestAnimationFrame(() => {
    rafId = 0
    trendChart?.resize()
    roomPieChart?.resize()
    slotPieChart?.resize()
    hotChart?.resize()
    postChart?.resize()
  })
}

/** 图例悬停 / 聚焦时高亮对应扇形，松开即还原 */
function highlightSlice(chart, index) {
  chart?.dispatchAction({ type: 'highlight', seriesIndex: 0, dataIndex: index })
}
function downplaySlice(chart, index) {
  chart?.dispatchAction({ type: 'downplay', seriesIndex: 0, dataIndex: index })
}

/* ==========================================================================
   数据加载
   ========================================================================== */

async function loadStats() {
  loading.stats = true
  try {
    stats.value = await getStats()
    updatedAt.value = now().format('MM-DD HH:mm')
  } catch {
    stats.value = null
    bootError.value = true
  } finally {
    loading.stats = false
  }
}

async function loadTrends() {
  loading.trend = true
  try {
    const data = await getTrends({ type: trendType.value })
    trendPoints.value = Array.isArray(data?.points) ? data.points : []
  } catch {
    trendPoints.value = []
  } finally {
    loading.trend = false
    await nextTick()
    ensureCharts()
    renderTrend()
  }
}

async function loadRoomCategory() {
  loading.pie = true
  try {
    const list = await getRoomCategoryStats()
    roomCategoryStats.value = Array.isArray(list) ? list : []
  } catch {
    roomCategoryStats.value = []
  } finally {
    loading.pie = false
    await nextTick()
    ensureCharts()
    renderRoomPie()
  }
}

async function loadPostCategory() {
  loading.bar = true
  try {
    const list = await getPostCategoryStats()
    postCategoryStats.value = Array.isArray(list) ? list : []
  } catch {
    postCategoryStats.value = []
  } finally {
    loading.bar = false
    await nextTick()
    ensureCharts()
    renderPost()
  }
}

async function loadHotRooms() {
  loading.hot = true
  try {
    const list = await getHotRooms()
    hotRoomStats.value = Array.isArray(list) ? list : []
  } catch {
    hotRoomStats.value = []
  } finally {
    loading.hot = false
    await nextTick()
    ensureCharts()
    renderHot()
  }
}

async function loadSlotPreference() {
  loading.slot = true
  try {
    const list = await getTimeSlotPreference()
    slotStats.value = Array.isArray(list) ? list : []
  } catch {
    slotStats.value = []
  } finally {
    loading.slot = false
    await nextTick()
    ensureCharts()
    renderSlotPie()
  }
}

/** 首屏：六接口并行，先让数字出来，图表各自就绪后单独重绘 */
async function loadAll() {
  bootError.value = false
  await Promise.all([
    loadStats(),
    loadTrends(),
    loadRoomCategory(),
    loadPostCategory(),
    loadHotRooms(),
    loadSlotPreference(),
  ])
  await nextTick()
  ensureCharts()
}

/** 手动刷新（右上角） */
async function refresh() {
  await loadAll()
}

/** 切换趋势口径：create 按创建时间 / used 按完成时间 */
async function onTrendTypeChange() {
  await loadTrends()
}

onMounted(() => {
  loadAll()
  window.addEventListener('resize', handleResize)
  observer = new ResizeObserver(handleResize)
  ;[trendEl.value, roomPieEl.value, slotPieEl.value, hotEl.value, postEl.value].forEach(
    (el) => el && observer.observe(el),
  )
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (rafId) cancelAnimationFrame(rafId)
  observer?.disconnect()
  ;[trendChart, roomPieChart, slotPieChart, hotChart, postChart].forEach((chart) => chart?.dispose())
  trendChart = null
  roomPieChart = null
  slotPieChart = null
  hotChart = null
  postChart = null
})
</script>

<template>
  <section class="dash">
    <header class="dash__head reveal" style="--i: 0">
      <div>
        <p class="dash__eyebrow">OPS REPORT</p>
        <h1 class="dash__title">运营概览</h1>
      </div>
      <div class="dash__meta">
        <span v-if="updatedAt" class="dash__time">更新于 {{ updatedAt }}</span>
        <el-button
          class="dash__refresh"
          :icon="Refresh"
          size="small"
          text
          type="primary"
          :loading="loading.stats"
          @click="refresh"
        >
          刷新
        </el-button>
      </div>
    </header>

    <!-- 统计卡片：B48 -->
    <div class="stats">
      <article
        v-for="(item, index) in cards"
        :key="item.key"
        class="stat reveal"
        :style="{ '--i': index + 1 }"
      >
        <span class="stat__icon" :class="`stat__icon--${item.tone}`">
          <el-icon><component :is="iconMap[item.key]" /></el-icon>
        </span>
        <div class="stat__body">
          <p class="stat__label">{{ item.label }}</p>
          <p class="stat__value">
            <el-skeleton v-if="loading.stats && !stats" animated>
              <template #template>
                <el-skeleton-item variant="h3" style="width: 68px; height: 28px" />
              </template>
            </el-skeleton>
            <template v-else>
              {{ displayNumber(item.value) }}<em>{{ item.unit }}</em>
            </template>
          </p>
        </div>
      </article>
    </div>

    <!-- 状态构成：把五个状态摊成一条比例条，比五个并排数字更好读 -->
    <section v-if="statusSegments.length" class="statuscard reveal" style="--i: 5">
      <header class="statuscard__head">
        <div>
          <h2>预约状态构成</h2>
        </div>
        <p class="statuscard__rate">
          取消率<b>{{ cancelRateText }}</b>
        </p>
      </header>

      <div
        class="statusbar"
        role="img"
        :aria-label="statusSegments.map((seg) => `${seg.label} ${seg.value} 单`).join('，')"
      >
        <span
          v-for="seg in statusSegments"
          v-show="seg.percent > 0"
          :key="seg.key"
          class="statusbar__seg"
          :style="{ width: `${seg.percent}%`, background: seg.color }"
          :title="`${seg.label} ${seg.value} 单 · ${seg.percent.toFixed(1)}%`"
        />
      </div>

      <ul class="statuslegend">
        <li v-for="seg in statusSegments" :key="seg.key">
          <i :style="{ background: seg.color }" />
          <span>{{ seg.label }}</span>
          <b>{{ displayNumber(seg.value) }}</b>
        </li>
      </ul>
    </section>

    <div class="charts">
      <!-- 趋势：折线 + 淡渐变面积 -->
      <article v-loading="loading.trend" class="chartcard col-8 reveal" style="--i: 6">
        <header class="chartcard__head">
          <div>
            <h2>近 7 天预约趋势</h2>
          </div>
          <el-radio-group v-model="trendType" size="small" @change="onTrendTypeChange">
            <el-radio-button value="create">新增</el-radio-button>
            <el-radio-button value="used">完成</el-radio-button>
          </el-radio-group>
        </header>
        <div class="chart-wrap">
          <div ref="trendEl" class="chart" />
          <div v-if="!loading.trend && !trendPoints.length" class="chart-empty">暂无趋势数据</div>
        </div>
      </article>

      <!-- 自习室分类：环形 + 中心总计 -->
      <article v-loading="loading.pie" class="chartcard col-4 reveal" style="--i: 7">
        <header class="chartcard__head">
          <div>
            <h2>自习室分类分布</h2>
          </div>
          <span v-if="roomTotal" class="chartcard__badge">{{ roomTotal }} 间</span>
        </header>
        <div class="chart-wrap">
          <div ref="roomPieEl" class="chart" />
          <div v-if="!loading.pie && !roomTotal" class="chart-empty">暂无分类数据</div>
        </div>
        <ul v-if="roomLegend.length" class="chart-legend">
          <li
            v-for="(item, index) in roomLegend"
            :key="item.name"
            class="chart-legend__item"
            tabindex="0"
            @mouseenter="highlightSlice(roomPieChart, index)"
            @mouseleave="downplaySlice(roomPieChart, index)"
            @focus="highlightSlice(roomPieChart, index)"
            @blur="downplaySlice(roomPieChart, index)"
          >
            <i class="chart-legend__dot" :style="{ background: item.color }" />
            <span class="chart-legend__name">{{ item.name }}</span>
            <b class="chart-legend__value">{{ item.value }}</b>
            <span class="chart-legend__pct">{{ item.percent }}%</span>
          </li>
        </ul>
      </article>

      <!-- 热门自习室 TOP5：横向条形 -->
      <article v-loading="loading.hot" class="chartcard col-4 reveal" style="--i: 8">
        <header class="chartcard__head">
          <div>
            <h2>热门自习室 TOP5</h2>
          </div>
          <span v-if="hotRoomStats.length" class="chartcard__badge">{{ hotRoomStats.length }} 间上榜</span>
        </header>
        <div class="chart-wrap">
          <div ref="hotEl" class="chart" />
          <div v-if="!loading.hot && !hotRoomStats.length" class="chart-empty">暂无预约数据</div>
        </div>
      </article>

      <!-- 时段偏好：环形 + 中心总计 -->
      <article v-loading="loading.slot" class="chartcard col-4 reveal" style="--i: 9">
        <header class="chartcard__head">
          <div>
            <h2>用户时段偏好</h2>
          </div>
          <span v-if="slotTotal" class="chartcard__badge">{{ slotTotal }} 单</span>
        </header>
        <div class="chart-wrap">
          <div ref="slotPieEl" class="chart" />
          <div v-if="!loading.slot && !slotTotal" class="chart-empty">暂无预约数据</div>
        </div>
        <ul v-if="slotLegend.length" class="chart-legend">
          <li
            v-for="(item, index) in slotLegend"
            :key="item.name"
            class="chart-legend__item"
            tabindex="0"
            @mouseenter="highlightSlice(slotPieChart, index)"
            @mouseleave="downplaySlice(slotPieChart, index)"
            @focus="highlightSlice(slotPieChart, index)"
            @blur="downplaySlice(slotPieChart, index)"
          >
            <i class="chart-legend__dot" :style="{ background: item.color }" />
            <span class="chart-legend__name">{{ item.name }}</span>
            <span class="chart-legend__range">{{ item.range }}</span>
            <b class="chart-legend__value">{{ item.value }}</b>
          </li>
        </ul>
      </article>

      <!-- 帖子分类：圆角柱 -->
      <article v-loading="loading.bar" class="chartcard col-4 reveal" style="--i: 10">
        <header class="chartcard__head">
          <div>
            <h2>帖子分类分布</h2>
          </div>
          <span v-if="postTotal" class="chartcard__badge">{{ postTotal }} 条</span>
        </header>
        <div class="chart-wrap">
          <div ref="postEl" class="chart" />
          <div v-if="!loading.bar && !postTotal" class="chart-empty">暂无帖子数据</div>
        </div>
      </article>
    </div>

    <p v-if="bootError" class="dash__error">部分数据加载失败，可点击右上角「刷新」重试。</p>
  </section>
</template>

<style scoped>
/* ==========================================================================
   版式与氛围
   ========================================================================== */

.dash {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 16px;
  /* 让 ::before 的负 z-index 只压在本区块底下，不会漏到侧边栏后面 */
  isolation: isolate;
}

/* 右上角一团极淡的品牌蓝雾：白底不再是一片死平，但不影响读数 */
.dash::before {
  position: absolute;
  top: -140px;
  right: -100px;
  z-index: -1;
  width: 560px;
  height: 340px;
  pointer-events: none;
  content: '';
  background: radial-gradient(closest-side, rgba(22, 119, 255, 0.1), rgba(22, 119, 255, 0));
}

.dash__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}

.dash__eyebrow {
  font-family: var(--font-mono);
  font-size: 12px;
  letter-spacing: 0.18em;
  color: #a4b0c2;
  text-transform: uppercase;
}

.dash__title {
  margin-top: 4px;
  font-size: var(--font-size-xl);
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.01em;
  color: var(--text-main);
}



.dash__meta {
  display: flex;
  align-items: center;
  gap: 12px;
}

.dash__time {
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
  letter-spacing: 0.02em;
  font-variant-numeric: tabular-nums;
}

/* 刷新：轻量文字按钮，悬停才出现淡蓝底，不与主操作抢注意力 */
.dash__refresh {
  padding: 4px 9px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 6px;
}

.dash__refresh:hover {
  background-color: var(--color-primary-soft);
}

.dash__error {
  font-size: 14px;
  color: var(--color-danger);
}

/* 卡片统一语言：白底 + 发丝描边 + 一层几乎看不见的投影。
   报表的「贵」来自克制：不加渐变边框、不加彩色阴影、不加左侧色条 */
.stat,
.statuscard,
.chartcard {
  background-color: var(--card-bg);
  border: 1px solid #edf0f5;
  border-radius: var(--radius);
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
}

/* ==========================================================================
   入场编排：一次错峰上浮，不是每个元素各动一下
   ========================================================================== */

@keyframes dash-in {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

.reveal {
  animation: dash-in 520ms var(--ease-out) both;
  animation-delay: calc(var(--i, 0) * 60ms);
}

/* ==========================================================================
   指标卡
   ========================================================================== */

.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.stat {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 20px;
  transition:
    transform 200ms var(--ease-out),
    box-shadow 200ms var(--ease-out),
    border-color 200ms var(--ease-out);
}

.stat:hover {
  border-color: #dbe6fb;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.07);
  transform: translateY(-2px);
}

.stat__icon {
  display: grid;
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  font-size: 18px;
  border-radius: 10px;
  place-items: center;
}

.stat__icon--blue {
  color: #1677ff;
  background-color: #eaf2ff;
}

.stat__icon--green {
  color: #0f9d76;
  background-color: #e7f8f1;
}

.stat__icon--amber {
  color: #d9930a;
  background-color: #fdf3e3;
}

.stat__icon--violet {
  color: #6d5bd0;
  background-color: #f1edff;
}

.stat__body {
  min-width: 0;
}

/* 数字用等宽字体：四个数字上下对齐，读数时眼睛不用重新找位 */
.stat__value {
  display: flex;
  align-items: baseline;
  gap: 3px;
  font-family: var(--font-mono);
  font-size: var(--font-size-3xl);
  font-weight: 700;
  line-height: 1.1;
  color: var(--text-main);
  letter-spacing: -0.01em;
  font-variant-numeric: tabular-nums;
}

.stat__value em {
  font-size: var(--font-size-sm);
  font-style: normal;
  font-weight: 400;
  color: #9ca3af;
}

.stat__label {
  margin-bottom: 4px;
  font-size: 14px;
  color: var(--text-muted);
}

/* ==========================================================================
   状态构成
   ========================================================================== */

.statuscard {
  padding: 20px;
}

.statuscard__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.statuscard__head h2 {
  font-size: var(--font-size-base);
  font-weight: 600;
  color: var(--text-main);
}


.statuscard__rate {
  display: flex;
  align-items: baseline;
  gap: 6px;
  font-size: 12px;
  color: var(--text-muted);
  white-space: nowrap;
}

.statuscard__rate b {
  font-family: var(--font-mono);
  font-size: var(--font-size-xl);
  font-weight: 600;
  color: var(--text-main);
  font-variant-numeric: tabular-nums;
}

.statusbar {
  display: flex;
  gap: 2px;
  height: 10px;
  margin: 14px 0 12px;
  overflow: hidden;
  background-color: #f4f7fc;
  border-radius: var(--radius-pill);
}

.statusbar__seg {
  height: 100%;
  min-width: 3px;
  transition: width 480ms var(--ease-out);
}

.statuslegend {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.statuslegend li {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: var(--font-size-sm);
  color: var(--text-muted);
}

.statuslegend i {
  width: 7px;
  height: 7px;
  border-radius: 2px;
}

.statuslegend b {
  font-family: var(--font-mono);
  font-size: var(--font-size-base);
  font-weight: 600;
  color: var(--text-main);
  font-variant-numeric: tabular-nums;
}

/* ==========================================================================
   图表栅格
   ========================================================================== */

.charts {
  display: grid;
  grid-template-columns: repeat(12, minmax(0, 1fr));
  gap: 16px;
}

.col-8 {
  grid-column: span 8;
}

.col-4 {
  grid-column: span 4;
}

.chartcard {
  display: flex;
  flex-direction: column;
  padding: 20px;
}

.chartcard__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.chartcard__head h2 {
  font-size: var(--font-size-base);
  font-weight: 600;
  color: var(--text-main);
}


.chartcard__badge {
  padding: 2px 8px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-pill);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

/* 绘制区撑满剩余高度：同一行的卡片高度自然对齐，不会出现「高卡里的图贴顶，
   矮卡底下空一块」；ECharts 通过 ResizeObserver 跟随尺寸变化 */
.chart-wrap {
  position: relative;
  flex: 1;
  min-height: 260px;
  margin-top: 6px;
}

.chart {
  position: absolute;
  inset: 0;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: grid;
  font-size: 14px;
  color: #9ca3af;
  pointer-events: none;
  place-items: center;
}

/* ==========================================================================
   图表下方图例（HTML，不是 ECharts legend）
   ========================================================================== */

.chart-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 14px;
  padding: 6px 0 0;
  margin: 0;
  list-style: none;
  border-top: 1px dashed #f0f3f8;
}

.chart-legend__item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 3px 4px;
  font-size: var(--font-size-sm);
  color: var(--text-muted);
  border-radius: 4px;
  transition: background-color 160ms ease-out;
}

.chart-legend__item:hover,
.chart-legend__item:focus-visible {
  background-color: #f6f9fd;
}

.chart-legend__item:focus-visible {
  outline: 2px solid var(--color-primary);
  outline-offset: 1px;
}

.chart-legend__dot {
  width: 7px;
  height: 7px;
  border-radius: 2px;
}

.chart-legend__name {
  color: var(--text-main);
}

.chart-legend__range {
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}

.chart-legend__value {
  font-family: var(--font-mono);
  font-size: var(--font-size-sm);
  font-weight: 600;
  color: var(--text-main);
  font-variant-numeric: tabular-nums;
}

.chart-legend__pct {
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
  font-variant-numeric: tabular-nums;
}

/* ==========================================================================
   响应式
   ========================================================================== */

@media (max-width: 1180px) {
  .col-8 {
    grid-column: span 12;
  }

  .col-4 {
    grid-column: span 6;
  }

  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 820px) {
  .col-4 {
    grid-column: span 12;
  }

  .chart-wrap {
    min-height: 280px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .reveal {
    animation: none;
  }

  .stat,
  .statusbar__seg {
    transition: none;
  }

  .stat:hover {
    transform: none;
  }
}
</style>
