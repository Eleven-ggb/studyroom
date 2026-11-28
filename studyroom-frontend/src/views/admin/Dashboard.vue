<script setup>
/**
 * 数据看板
 *
 * B48 GET /admin/dashboard/stats          统计卡片（存量快照）
 * B49 GET /admin/dashboard/trends         近 7 天趋势（type=create / used）
 * B50 GET /admin/dashboard/room-category  自习室分类分布
 * B51 GET /admin/dashboard/post-category  帖子分类分布
 *
 * 图表时序：数据回来 -> nextTick（DOM 就绪）-> init + setOption。
 * 自适应：window.resize + ResizeObserver（侧栏折叠、内容区宽度变化都不会变形）。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { Calendar, ChatLineSquare, Document, OfficeBuilding, Refresh } from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

import {
  getPostCategoryStats,
  getRoomCategoryStats,
  getStats,
  getTrends,
} from '@/api/admin/dashboard'
import { now } from '@/utils/time'

echarts.use([
  LineChart,
  PieChart,
  BarChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  CanvasRenderer,
])

/**
 * 图表配色：主蓝打头，其余走「蓝绿 / 蓝橙」低饱和辅助色。
 * 不用荧光色（#00F0FF 一类），保证同一屏里主角永远是主蓝。
 */
const PALETTE = ['#1677FF', '#13C2C2', '#FAAD14', '#722ED1', '#FF7A45', '#52C41A']

const axisLabel = { color: '#6B7280', fontSize: 11 }
const axisLine = { lineStyle: { color: '#E5E7EB' } }
const splitLine = { lineStyle: { color: '#F0F2F5', type: 'dashed' } }
const tooltipBase = {
  backgroundColor: '#fff',
  borderColor: '#E5E7EB',
  borderWidth: 1,
  padding: [8, 12],
  textStyle: { color: '#1F2937', fontSize: 12 },
  extraCssText: 'box-shadow: 0 8px 24px rgba(0,0,0,0.12); border-radius: 6px;',
}

/* ==========================================================================
   状态
   ========================================================================== */

const stats = ref(null)
const trendPoints = ref([])
const roomCategoryStats = ref([])
const postCategoryStats = ref([])

const loading = reactive({ stats: false, trend: false, pie: false, bar: false })
const trendType = ref('create')
const updatedAt = ref('')
const bootError = ref(false)

const trendEl = ref(null)
const pieEl = ref(null)
const barEl = ref(null)

/** @type {echarts.ECharts | null} */
let trendChart = null
/** @type {echarts.ECharts | null} */
let pieChart = null
/** @type {echarts.ECharts | null} */
let barChart = null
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
    { key: 'reservation', tone: 'green', label: '有效预约', value: data.effectiveCount, unit: '单' },
    { key: 'news', tone: 'amber', label: '资讯总量', value: data.newsCount, unit: '篇' },
    { key: 'post', tone: 'violet', label: '帖子总量', value: data.postCount, unit: '条' },
  ]
})

/** 次级指标：同一份 B48 数据的其余字段，避免再打一次接口 */
const subStats = computed(() => {
  const data = stats.value
  if (!data) return []
  const rate = Number(data.cancelRate || 0)
  return [
    { label: '待使用', value: data.pendingCount ?? 0, unit: '单' },
    { label: '已完成', value: data.completedCount ?? 0, unit: '单' },
    { label: '已取消', value: data.cancelCount ?? 0, unit: '单' },
    { label: '已释放', value: data.releasedCount ?? 0, unit: '单' },
    { label: '取消率', value: `${(rate * 100).toFixed(1)}`, unit: '%' },
  ]
})

const roomTotal = computed(() =>
  roomCategoryStats.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
)

const postTotal = computed(() =>
  postCategoryStats.value.reduce((sum, item) => sum + Number(item.count || 0), 0),
)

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
   图表配置
   ========================================================================== */

function trendOption() {
  const points = trendPoints.value
  return {
    grid: { left: 4, right: 16, top: 24, bottom: 4, containLabel: true },
    tooltip: {
      ...tooltipBase,
      trigger: 'axis',
      axisPointer: { type: 'line', lineStyle: { color: '#C7D2E0', type: 'dashed' } },
      formatter: (params) => {
        const item = params?.[0]
        if (!item) return ''
        const raw = points[item.dataIndex]?.date || item.axisValue
        return `${raw}<br/>${item.marker}${trendType.value === 'create' ? '新增预约' : '结单量'} <b>${item.value}</b> 单`
      },
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      // xAxis.data 直接取接口返回的 date，展示时只截短，不改数据口径
      data: points.map((item) => item.date),
      axisLabel: { ...axisLabel, formatter: (value) => String(value).slice(5) },
      axisLine,
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { ...axisLabel, color: '#9CA3AF' },
      splitLine,
    },
    series: [
      {
        name: trendType.value === 'create' ? '新增预约' : '结单量',
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 6,
        showSymbol: points.length <= 14,
        data: points.map((item) => item.count),
        lineStyle: { width: 2, color: PALETTE[0] },
        itemStyle: { color: PALETTE[0], borderColor: '#fff', borderWidth: 2 },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(22, 119, 255, 0.18)' },
            { offset: 1, color: 'rgba(22, 119, 255, 0)' },
          ]),
        },
      },
    ],
  }
}

function pieOption() {
  return {
    tooltip: {
      ...tooltipBase,
      trigger: 'item',
      formatter: (params) => `${params.marker}${params.name}<br/><b>${params.value}</b> 间 · ${params.percent}%`,
    },
    legend: {
      bottom: 0,
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      itemGap: 14,
      textStyle: { color: '#6B7280', fontSize: 11 },
    },
    series: [
      {
        name: '自习室分类',
        type: 'pie',
        radius: ['46%', '68%'],
        center: ['50%', '42%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { show: false },
        emphasis: { scale: true, scaleSize: 4 },
        data: roomCategoryStats.value.map((item, index) => ({
          name: item.categoryName,
          value: Number(item.count || 0),
          itemStyle: { color: PALETTE[index % PALETTE.length] },
        })),
      },
    ],
  }
}

function barOption() {
  return {
    grid: { left: 4, right: 16, top: 20, bottom: 4, containLabel: true },
    tooltip: {
      ...tooltipBase,
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(22, 119, 255, 0.06)' } },
      formatter: (params) => {
        const item = params?.[0]
        return item ? `${item.marker}${item.name}<br/><b>${item.value}</b> 条` : ''
      },
    },
    xAxis: {
      type: 'category',
      data: postCategoryStats.value.map((item) => item.categoryName),
      axisLabel,
      axisLine,
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { ...axisLabel, color: '#9CA3AF' },
      splitLine,
    },
    series: [
      {
        name: '帖子数',
        type: 'bar',
        barWidth: postCategoryStats.value.length > 6 ? '46%' : '30%',
        data: postCategoryStats.value.map((item, index) => ({
          value: Number(item.count || 0),
          itemStyle: {
            color: index === 0 ? PALETTE[0] : 'rgba(22, 119, 255, 0.42)',
            borderRadius: [4, 4, 0, 0],
          },
        })),
      },
    ],
  }
}

/* ==========================================================================
   图表实例
   ========================================================================== */

/** 首次进入时按容器初始化，之后只 setOption 复用实例 */
function ensureCharts() {
  if (!trendChart && trendEl.value) trendChart = echarts.init(trendEl.value)
  if (!pieChart && pieEl.value) pieChart = echarts.init(pieEl.value)
  if (!barChart && barEl.value) barChart = echarts.init(barEl.value)
}

/** 用 notMerge=true 重绘，避免切换 type 后残留旧系列 */
function renderCharts() {
  trendChart?.setOption(trendOption(), true)
  pieChart?.setOption(pieOption(), true)
  barChart?.setOption(barOption(), true)
}

/** 窗口缩放：rAF 合并高频事件，避免连续 resize 卡顿 */
function handleResize() {
  if (rafId) return
  rafId = requestAnimationFrame(() => {
    rafId = 0
    trendChart?.resize()
    pieChart?.resize()
    barChart?.resize()
  })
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
    trendChart?.setOption(trendOption(), true)
  }
}

async function loadPie() {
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
    pieChart?.setOption(pieOption(), true)
  }
}

async function loadBar() {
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
    barChart?.setOption(barOption(), true)
  }
}

/** 首屏：四接口并行，先让数字出来，图表各自就绪后单独重绘 */
async function loadAll() {
  bootError.value = false
  await Promise.all([loadStats(), loadTrends(), loadPie(), loadBar()])
  await nextTick()
  ensureCharts()
  renderCharts()
}

/** 手动刷新（右上角） */
async function refresh() {
  await loadAll()
}

/** 切换趋势口径：create 按创建时间 / used 按结单时间 */
async function onTrendTypeChange() {
  await loadTrends()
}

onMounted(() => {
  loadAll()
  window.addEventListener('resize', handleResize)
  observer = new ResizeObserver(handleResize)
  ;[trendEl.value, pieEl.value, barEl.value].forEach((el) => el && observer.observe(el))
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (rafId) cancelAnimationFrame(rafId)
  observer?.disconnect()
  trendChart?.dispose()
  pieChart?.dispose()
  barChart?.dispose()
  trendChart = null
  pieChart = null
  barChart = null
})
</script>

<template>
  <section class="dash">
    <header class="dash__head">
      <div>
        <h1 class="dash__title">运营概览</h1>
        <p class="dash__sub">存量快照 · 取消率分母为全部预约</p>
      </div>
      <div class="dash__meta">
        <span v-if="updatedAt" class="dash__time">数据截至 {{ updatedAt }}</span>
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
      <article v-for="item in cards" :key="item.key" class="stat">
        <span class="stat__icon" :class="`stat__icon--${item.tone}`">
          <el-icon><component :is="iconMap[item.key]" /></el-icon>
        </span>
        <div class="stat__body">
          <p class="stat__value">
            <el-skeleton v-if="loading.stats && !stats" animated>
              <template #template>
                <el-skeleton-item variant="h3" style="width: 64px; height: 26px" />
              </template>
            </el-skeleton>
            <template v-else>
              {{ displayNumber(item.value) }}<em>{{ item.unit }}</em>
            </template>
          </p>
          <p class="stat__label">{{ item.label }}</p>
        </div>
      </article>
    </div>

    <!-- 次级指标：与卡片同源，不额外请求 -->
    <div v-if="subStats.length" class="substats">
      <div v-for="item in subStats" :key="item.label" class="substat">
        <span class="substat__label">{{ item.label }}</span>
        <span class="substat__value">
          {{ displayNumber(item.value) }}<i>{{ item.unit }}</i>
        </span>
      </div>
    </div>

    <!-- 折线 + 环形 -->
    <div class="charts">
      <article v-loading="loading.trend" class="chartcard">
        <header class="chartcard__head">
          <div>
            <h2>近 7 天预约趋势</h2>
            <p class="chartcard__hint">
              {{ trendType === 'create' ? '按创建时间统计每日新增预约' : '按结单时间统计每日完成量' }}
            </p>
          </div>
          <el-radio-group v-model="trendType" size="small" @change="onTrendTypeChange">
            <el-radio-button value="create">新增</el-radio-button>
            <el-radio-button value="used">结单</el-radio-button>
          </el-radio-group>
        </header>
        <div class="chart-wrap">
          <div ref="trendEl" class="chart chart--line"></div>
          <div v-if="!loading.trend && !trendPoints.length" class="chart-empty">暂无趋势数据</div>
        </div>
      </article>

      <article v-loading="loading.pie" class="chartcard">
        <header class="chartcard__head">
          <div>
            <h2>自习室分类分布</h2>
            <p class="chartcard__hint">含 0 数量分类</p>
          </div>
          <span v-if="roomTotal" class="chartcard__badge">{{ roomTotal }} 间</span>
        </header>
        <div class="chart-wrap">
          <div ref="pieEl" class="chart chart--pie"></div>
          <div v-if="!loading.pie && !roomTotal" class="chart-empty">暂无分类数据</div>
        </div>
      </article>
    </div>

    <!-- 柱状 -->
    <article v-loading="loading.bar" class="chartcard">
      <header class="chartcard__head">
        <div>
          <h2>帖子分类分布</h2>
          <p class="chartcard__hint">按帖子所属分类统计现存帖子</p>
        </div>
        <span v-if="postTotal" class="chartcard__badge">{{ postTotal }} 条</span>
      </header>
      <div class="chart-wrap">
        <div ref="barEl" class="chart chart--bar"></div>
        <div v-if="!loading.bar && !postTotal" class="chart-empty">暂无帖子数据</div>
      </div>
    </article>

    <p v-if="bootError" class="dash__error">部分数据加载失败，可点击右上角「刷新」重试。</p>
  </section>
</template>

<style scoped>
.dash {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dash__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}

.dash__title {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-main);
}

.dash__sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

.dash__meta {
  display: flex;
  align-items: center;
  gap: 12px;
}

.dash__time {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.02em;
  color: #9ca3af;
  font-variant-numeric: tabular-nums;
}

/* 刷新：轻量文字按钮，悬停才出现淡蓝底，不与主操作抢注意力 */
.dash__refresh {
  padding: 4px 9px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 6px;
}

.dash__refresh:hover {
  background-color: var(--color-primary-soft);
}

.dash__error {
  font-size: 12px;
  color: var(--color-danger);
}

/* ---------------- 指标卡 ---------------- */
.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.stat {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 20px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.stat__icon {
  display: grid;
  flex-shrink: 0;
  width: 42px;
  height: 42px;
  font-size: 19px;
  border-radius: var(--radius);
  place-items: center;
}

.stat__icon--blue {
  color: #1677ff;
  background-color: #e8f1ff;
}

.stat__icon--green {
  color: #0f9d76;
  background-color: #e8f8f1;
}

.stat__icon--amber {
  color: #d9930a;
  background-color: #fdf4e4;
}

.stat__icon--violet {
  color: #6d5bd0;
  background-color: #f0edff;
}

.stat__body {
  min-width: 0;
}

.stat__value {
  display: flex;
  align-items: baseline;
  font-family: var(--font-mono);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.15;
  color: var(--text-main);
  font-variant-numeric: tabular-nums;
}

.stat__value em {
  margin-left: 3px;
  font-size: 11px;
  font-style: normal;
  font-weight: 400;
  color: #9ca3af;
}

.stat__label {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

/* ---------------- 次级指标条 ---------------- */
.substats {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  padding: 12px 20px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.substat {
  display: flex;
  flex: 1;
  align-items: baseline;
  gap: 8px;
  padding: 0 16px;
  border-left: 1px solid #f1f3f6;
}

.substat:first-child {
  padding-left: 0;
  border-left: none;
}

.substat__label {
  font-size: 12px;
  color: var(--text-muted);
  white-space: nowrap;
}

.substat__value {
  font-family: var(--font-mono);
  font-size: 15px;
  font-weight: 600;
  color: var(--text-main);
  font-variant-numeric: tabular-nums;
}

.substat__value i {
  margin-left: 2px;
  font-size: 10px;
  font-style: normal;
  font-weight: 400;
  color: #9ca3af;
}

/* ---------------- 图表 ---------------- */
.charts {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: 16px;
}

.chartcard {
  padding: 16px 20px 12px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.chartcard__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.chartcard__head h2 {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.chartcard__hint {
  margin-top: 2px;
  font-size: 11px;
  color: #9ca3af;
}

.chartcard__badge {
  padding: 2px 8px;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-pill);
  white-space: nowrap;
}

.chart-wrap {
  position: relative;
  width: 100%;
}

.chart {
  width: 100%;
}

.chart--line,
.chart--pie {
  height: 300px;
}

.chart--bar {
  height: 280px;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: grid;
  font-size: 12px;
  color: #9ca3af;
  pointer-events: none;
  place-items: center;
}

@media (max-width: 1280px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .charts {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
