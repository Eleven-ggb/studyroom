<script setup>
/**
 * 自习室详情 / 选座
 *
 * 接口：
 *   C13 GET /rooms/{id}              头部信息
 *   C09 GET /time-slots              时段字典（不硬编码）
 *   C14 GET /rooms/{id}/seats        座位图（日期 + 时段）
 *   C15 POST /reservations           提交预约（seatId，不是 seatNo）
 *
 * 业务码：2001 座位被抢 → 自定义文案 + 静默刷新座位图；2004 同段已约 → 自定义文案。
 * 这两类请求带 silent，避免拦截器再弹一条重复提示。
 */
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Clock, Grid, Location } from '@element-plus/icons-vue'

import { getRoomDetail, getSeatMap } from '@/api/room'
import { createReservation } from '@/api/reservation'
import RoomCover from '@/components/RoomCover.vue'
import SeatMap from '@/components/SeatMap.vue'
import { useSystemStore } from '@/stores/system'
import { useUserStore } from '@/stores/user'
import { categoryTone } from '@/utils/display'
import { tagClass } from '@/utils/tag'
import { DATE_FORMAT, isBeforeNow, now } from '@/utils/time'

const route = useRoute()
const router = useRouter()
const systemStore = useSystemStore()
const userStore = useUserStore()

const roomId = computed(() => Number(route.params.id))
const room = ref(null)
const roomLoading = ref(true)
const roomError = ref(false)

/** 时段字典来自 C09 */
const slots = computed(() => systemStore.timeSlots)
const slotLoading = ref(true)

/** 选中的日期（YYYY-MM-DD）与时段 code */
const selectedDate = ref('')
const selectedSlot = ref(null)

const seats = ref([])
const seatLoading = ref(false)
const selectedSeatId = ref(null)
const booking = ref(false)

const WEEK = ['日', '一', '二', '三', '四', '五', '六']

/**
 * 日期选项：以服务端时间为基准的 7 天（D0~D6）
 * 前三天用「今天 / 明天 / 后天」，其余用星期 + 日期
 */
const dateOptions = computed(() => {
  // 显式依赖服务端时间：收到 serverTime 后重新生成，避免用本机时钟算日期
  void systemStore.serverTime
  const base = now()
  const fixed = ['今天', '明天', '后天']
  return Array.from({ length: 7 }, (_, index) => {
    const date = base.add(index, 'day')
    const weekday = `周${WEEK[date.day()]}`
    return {
      value: date.format(DATE_FORMAT),
      label: fixed[index] || weekday,
      sub: fixed[index] ? `${weekday} ${date.format('MM-DD')}` : date.format('MM-DD'),
    }
  })
})

const currentSlot = computed(() => slots.value.find((item) => item.code === selectedSlot.value) || null)
const currentDate = computed(() => dateOptions.value.find((item) => item.value === selectedDate.value) || null)
const selectedSeat = computed(() => seats.value.find((seat) => seat.id === selectedSeatId.value) || null)
const availableCount = computed(
  () => seats.value.filter((seat) => seat.seatVisualStatus === 'available').length,
)

/** 今天的日期串，用于判断「今天已经过去的时段」 */
const todayValue = computed(() => {
  void systemStore.serverTime
  return now().format(DATE_FORMAT)
})

/**
 * 时段是否不可选
 *   1. 自习室未开放
 *   2. 今天且已过开始时刻（当前时间 > startTime）
 *   3. 超出自习室营业时间（后端会返回 2006，这里提前拦掉）
 * @param {{code:number,startTime:string,endTime:string}} slot
 * @returns {boolean}
 */
function slotDisabled(slot) {
  if (!room.value || room.value.roomStatus !== 1) return true
  if (selectedDate.value === todayValue.value && !isBeforeNow(selectedDate.value, slot.startTime)) {
    return true
  }
  if (room.value.openTime && slot.startTime < room.value.openTime) return true
  if (room.value.closeTime && slot.endTime > room.value.closeTime) return true
  return false
}

/** 默认选中第一个可选时段 */
function pickDefaultSlot() {
  const candidate = slots.value.find((slot) => !slotDisabled(slot))
  selectedSlot.value = candidate ? candidate.code : null
}

/** C13 */
async function fetchRoom() {
  roomLoading.value = true
  roomError.value = false
  try {
    room.value = await getRoomDetail(roomId.value)
  } catch {
    room.value = null
    roomError.value = true
  } finally {
    roomLoading.value = false
  }
}

/**
 * C14 座位图
 * 同一「日期 + 时段」不重复请求：切换日期时 pickDefaultSlot 可能连带触发时段 watcher，
 * 用 lastKey 去重；2001 抢座后传 force=true 强制重拉。
 * @param {boolean} [force=false] 忽略去重
 */
let lastSeatKey = ''
async function fetchSeats(force = false) {
  if (!selectedSlot.value) {
    seats.value = []
    lastSeatKey = ''
    return
  }
  const key = `${selectedDate.value}#${selectedSlot.value}`
  if (!force && key === lastSeatKey) return
  lastSeatKey = key

  seatLoading.value = true
  try {
    const data = await getSeatMap(roomId.value, {
      reserveDate: selectedDate.value,
      timeSlot: selectedSlot.value,
    })
    // 快速切换日期时丢弃过期响应
    if (key !== lastSeatKey) return
    seats.value = data?.seats || []
    // 刷新后原选中座位若已被占，取消选中
    if (
      selectedSeatId.value &&
      !seats.value.some((seat) => seat.id === selectedSeatId.value && seat.seatVisualStatus === 'available')
    ) {
      selectedSeatId.value = null
    }
  } catch {
    seats.value = []
    selectedSeatId.value = null
  } finally {
    if (key === lastSeatKey) seatLoading.value = false
  }
}

/** 切换日期：重选时段（可能全部不可选），并重新拉座位 */
watch(selectedDate, () => {
  selectedSeatId.value = null
  pickDefaultSlot()
  fetchSeats()
})

/** 切换时段：清空已选座位并重新拉座位 */
watch(selectedSlot, () => {
  selectedSeatId.value = null
  fetchSeats()
})

/** 服务端时间展示 */
const clockText = computed(() => {
  void systemStore.serverTime
  return now().format('MM-DD HH:mm')
})

const summary = computed(() => {
  if (!currentSlot.value) return '当前日期暂无可选时段'
  const date = currentDate.value?.label || ''
  const time = `${currentSlot.value.startTime}–${currentSlot.value.endTime}`
  return `${date} ${currentSlot.value.name} ${time}`
})

function back() {
  router.push('/rooms')
}

/** C15 提交预约 */
async function confirmBooking() {
  if (!selectedSlot.value) {
    ElMessage.warning('请选择可预约的时段')
    return
  }
  if (!selectedSeat.value) {
    ElMessage.warning('请先选择一个座位')
    return
  }
  // 未登录：直接去登录，登录后回到本页继续选座
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }

  booking.value = true
  try {
    await createReservation(
      {
        roomId: roomId.value,
        seatId: selectedSeat.value.id, // 必须是座位 id，不是 seatNo
        reserveDate: selectedDate.value,
        timeSlot: selectedSlot.value,
      },
      { silent: true },
    )
    ElMessage.success('预约成功，请按时到馆使用')
    router.push({ path: '/profile', query: { tab: 'reservation' } })
  } catch (error) {
    const code = error?.code ?? error?.bizCode
    if (code === 2001) {
      // 座位被抢：提示 + 静默重拉座位图，让用户看到最新占用状态
      ElMessage.warning('手慢了，座位被抢走啦')
      selectedSeatId.value = null
      fetchSeats(true)
    } else if (code === 2004) {
      ElMessage.warning('同时间段您只能预约一个座位哦')
    } else {
      ElMessage.error(error?.friendlyMessage || error?.bizMessage || '预约失败，请稍后重试')
    }
  } finally {
    booking.value = false
  }
}

onMounted(async () => {
  await Promise.all([fetchRoom(), systemStore.fetchTimeSlots()])
  slotLoading.value = false
  if (!selectedDate.value) selectedDate.value = dateOptions.value[0].value
  pickDefaultSlot()
  if (selectedSlot.value) await fetchSeats()
})
</script>

<template>
  <section v-loading="roomLoading" class="detail">
    <button class="detail__back" type="button" @click="back">
      <el-icon><ArrowLeft /></el-icon>
      返回自习室列表
    </button>

    <!-- 自习室不存在 / 已关闭 -->
    <div v-if="roomError" class="card-empty">
      <el-empty description="自习室不存在或已下线">
        <el-button type="primary" @click="back">返回列表</el-button>
      </el-empty>
    </div>

    <template v-else-if="room">
      <!-- 自习室信息 C13 -->
      <header class="room">
        <div class="room__cover">
          <RoomCover :tone="categoryTone(room.categoryId)" :alt="`${room.name} 封面`" />
        </div>

        <div class="room__body">
          <div class="room__titleline">
            <h1 class="room__name">{{ room.name }}</h1>
            <el-tag v-if="room.roomStatus === 1" size="small" :class="tagClass('success')">
              开放预约
            </el-tag>
            <el-tag v-else size="small" :class="tagClass('neutral')">已关闭</el-tag>
            <el-tag v-if="room.isNew" size="small" :class="tagClass('info', { dot: false, flat: true })">NEW</el-tag>
          </div>

          <div class="room__tags">
            <span class="room__tag room__tag--primary">{{ room.categoryName }}</span>
          </div>

          <p class="room__desc">{{ room.description || '暂无简介' }}</p>

          <ul class="room__meta">
            <li><el-icon><Location /></el-icon>{{ room.location }}</li>
            <li><el-icon><Clock /></el-icon>{{ room.openTime }} – {{ room.closeTime }}</li>
            <li><el-icon><Grid /></el-icon>{{ room.totalSeats }} 个座位</li>
          </ul>
        </div>
      </header>

      <!-- 选座 -->
      <section class="booking">
        <div class="booking__head">
          <h2 class="booking__title">选择座位</h2>
          <span class="booking__clock">服务端时间 {{ clockText }}</span>
        </div>

        <!-- 日期：今天起 7 天 -->
        <div class="dates">
          <button
            v-for="item in dateOptions"
            :key="item.value"
            type="button"
            class="date"
            :class="{ 'is-active': selectedDate === item.value }"
            @click="selectedDate = item.value"
          >
            <strong>{{ item.label }}</strong>
            <span>{{ item.sub }}</span>
          </button>
        </div>

        <!-- 时段：来自 C09，已过的置灰 -->
        <div v-if="slotLoading" class="slots slots--loading">
          <span v-for="i in 3" :key="i" class="slot-skeleton"></span>
        </div>
        <div v-else-if="slots.length" class="slots">
          <button
            v-for="slot in slots"
            :key="slot.code"
            type="button"
            class="slot"
            :class="{ 'is-active': selectedSlot === slot.code }"
            :disabled="slotDisabled(slot)"
            :title="slotDisabled(slot) ? '该时段已不可预约' : ''"
            @click="selectedSlot = slot.code"
          >
            <span class="slot__name">{{ slot.name }}</span>
            <span class="slot__time">{{ slot.startTime }} – {{ slot.endTime }}</span>
          </button>
        </div>
        <p v-else class="slots-empty">时段字典加载失败，请刷新重试</p>

        <!-- 图例 -->
        <div class="legend">
          <span><i class="legend__dot legend__dot--free"></i>可选</span>
          <span><i class="legend__dot legend__dot--mine"></i>已选</span>
          <span><i class="legend__dot legend__dot--taken"></i>已预约</span>
          <span class="legend__stat">可预约 {{ availableCount }} / {{ seats.length }}</span>
        </div>

        <div v-loading="seatLoading" element-loading-text="正在加载座位…" class="booking__mapwrap">
          <SeatMap v-if="seats.length" v-model="selectedSeatId" :seats="seats" class="booking__map" />
          <el-empty
            v-else-if="!seatLoading"
            :description="selectedSlot ? '该时段暂无可预约座位' : '当前日期暂无可选时段'"
            :image-size="80"
          />
        </div>

        <footer class="booking__foot">
          <div class="booking__summary">
            <p class="booking__picked">
              已选
              <strong>{{ selectedSeat ? selectedSeat.seatNo : '—' }}</strong>
              <em v-if="selectedSeat">座位 id {{ selectedSeat.id }}</em>
            </p>
            <p class="booking__when">{{ summary }}</p>
          </div>
          <el-button
            type="primary"
            class="booking__submit"
            :disabled="!selectedSeat || room.roomStatus !== 1"
            :loading="booking"
            @click="confirmBooking"
          >
            确认预约
          </el-button>
        </footer>
      </section>
    </template>
  </section>
</template>

<style scoped>
.detail {
  display: flex;
  flex-direction: column;
  gap: var(--c-space-2);
  min-height: 300px;
}

.detail__back {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  align-self: flex-start;
  font-size: var(--c-font-body);
  color: var(--c-text-sub);
  background: none;
  border: none;
  cursor: pointer;
  transition: color var(--duration-fast) ease;
}

.detail__back:hover {
  color: var(--c-primary);
}

.card-empty {
  padding: var(--c-space-5) 0;
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

/* ---------------- 自习室信息 ---------------- */
.room {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr);
  gap: var(--c-space-3);
  padding: var(--c-card-pad);
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

.room__cover {
  overflow: hidden;
  border-radius: var(--c-radius-control);
}

/* 桌面端让封面撑满信息卡高度，避免图片下方留白 */
@media (min-width: 769px) {
  .room__cover :deep(.room-cover) {
    height: 100%;
    aspect-ratio: auto;
  }
}

.room__body {
  display: flex;
  flex-direction: column;
  justify-content: center;
  min-width: 0;
}

.room__titleline {
  display: flex;
  align-items: center;
  gap: var(--c-space-1);
  flex-wrap: wrap;
}

.room__name {
  font-size: var(--c-font-h1);
  font-weight: 700;
  line-height: var(--c-lh-h1);
  letter-spacing: -0.02em;
  color: var(--c-text-h1);
}

.room__tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--c-space-1);
  margin-top: var(--c-space-1);
}

.room__tag {
  display: inline-flex;
  align-items: center;
  height: 20px;
  padding: 0 var(--c-space-1);
  font-size: var(--c-font-tag);
  font-weight: 500;
  color: var(--c-tag-fg);
  background-color: var(--c-tag-bg);
  border-radius: var(--c-radius-tag);
}

.room__tag--primary {
  color: var(--c-primary);
  background-color: var(--c-primary-soft);
}

.room__desc {
  margin-top: var(--c-space-2);
  font-size: var(--c-font-body);
  line-height: 1.7;
  color: var(--c-text-body);
}

.room__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--c-space-1) var(--c-space-3);
  margin-top: var(--c-space-2);
  padding-top: var(--c-space-2);
  border-top: 1px solid var(--c-border-soft);
}

.room__meta li {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: var(--c-font-meta);
  line-height: var(--c-lh-meta);
  color: var(--c-text-meta);
}

.room__meta .el-icon {
  font-size: 13px;
  color: var(--c-text-meta);
}

/* ---------------- 选座面板 ---------------- */
.booking {
  margin-top: var(--c-space-1);
  padding: var(--c-card-pad);
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

.booking__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--c-space-2);
}

.booking__title {
  font-size: var(--c-font-card-sm);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
}

.booking__clock {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

/* 日期 */
.dates {
  display: flex;
  gap: 12px;
  margin-top: var(--c-space-2);
  padding-bottom: var(--c-space-2);
  border-bottom: 1px solid var(--c-border-soft);
}

.date {
  display: flex;
  flex: 0 0 122px;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
  min-height: 56px;
  padding: var(--c-space-1) 12px;
  background-color: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--c-radius-control);
  cursor: pointer;
  transition: border-color var(--duration-fast) ease, background-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

.date strong {
  font-size: var(--c-font-body);
  font-weight: 600;
  color: var(--c-text-card);
}

.date span {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

.date:hover {
  border-color: var(--c-primary);
}

.date.is-active {
  background-color: var(--c-primary-soft);
  border-color: var(--c-primary);
}

.date.is-active strong,
.date.is-active span {
  color: var(--c-primary);
}

/* 时段 */
.slots {
  display: flex;
  gap: 12px;
  margin-top: var(--c-space-2);
}

.slots--loading {
  gap: 12px;
}

.slot-skeleton {
  flex: 0 0 140px;
  height: var(--c-control-h);
  background-color: var(--c-surface-sunken);
  border-radius: var(--c-radius-pill);
  animation: slot-pulse 1.2s ease-in-out infinite;
}

@keyframes slot-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.55;
  }
}

.slot {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: var(--c-space-1);
  height: var(--c-control-h);
  padding: 0 var(--c-space-2);
  background-color: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--c-radius-pill);
  cursor: pointer;
  transition: border-color var(--duration-fast) ease, background-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

.slot__name {
  font-size: var(--c-font-body);
  font-weight: 500;
  color: var(--c-text-card);
}

.slot__time {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

.slot:hover:not(:disabled) {
  border-color: var(--c-primary);
}

.slot.is-active {
  background-color: var(--c-primary-soft);
  border-color: var(--c-primary);
}

.slot.is-active .slot__name,
.slot.is-active .slot__time {
  color: var(--c-primary);
}

.slot:disabled {
  background-color: var(--c-surface-sunken);
  cursor: not-allowed;
  opacity: 0.6;
}

.slots-empty {
  margin-top: var(--c-space-2);
  font-size: var(--c-font-body);
  color: var(--c-danger);
}

/* 图例 */
.legend {
  display: flex;
  align-items: center;
  gap: var(--c-space-2);
  max-width: 760px;
  margin: var(--c-space-3) auto 0;
  font-size: var(--c-font-meta);
  color: var(--c-text-sub);
}

.legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.legend__stat {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

.legend__dot {
  width: 12px;
  height: 12px;
  border-radius: 3px;
  border: 1px solid transparent;
}

.legend__dot--free {
  background-color: #fff;
  border-color: #b9d6ff;
}

.legend__dot--mine {
  background-color: var(--c-primary);
  border-color: var(--c-primary);
}

.legend__dot--taken {
  background-color: var(--c-surface-sunken);
  border-color: var(--c-border);
}

.booking__mapwrap {
  min-height: 220px;
}

.booking__map {
  max-width: 760px;
  margin: var(--c-space-2) auto 0;
}

/* 底部操作条 */
.booking__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--c-space-2);
  margin-top: var(--c-space-3);
  padding-top: var(--c-space-2);
  border-top: 1px solid var(--c-border-soft);
}

.booking__picked {
  font-size: var(--c-font-body);
  color: var(--c-text-sub);
}

.booking__picked strong {
  margin-left: 4px;
  font-family: var(--font-mono);
  font-size: var(--c-font-card-sm);
  font-weight: 600;
  color: var(--c-text-card);
}

.booking__picked em {
  margin-left: var(--c-space-1);
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-style: normal;
  color: var(--c-text-meta);
}

.booking__when {
  margin-top: 2px;
  font-size: var(--c-font-body);
  color: var(--c-primary);
}

.booking__submit {
  min-width: 128px;
  height: var(--c-control-h);
  font-weight: 600;
  border-radius: var(--c-radius-control);
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 900px) {
  .room {
    grid-template-columns: 220px minmax(0, 1fr);
    gap: var(--c-space-3);
  }
}

@media (max-width: 768px) {
  .detail {
    gap: var(--c-space-2);
  }

  .room {
    grid-template-columns: minmax(0, 1fr);
    gap: var(--c-space-2);
    padding: var(--c-card-pad);
  }

  .room__cover :deep(.room-cover) {
    aspect-ratio: 16 / 7;
  }

  .room__name {
    font-size: var(--c-font-h1);
  }

  .room__desc {
    margin-top: var(--c-space-1);
    font-size: var(--c-font-body);
    line-height: var(--c-lh-body);
  }

  .room__meta {
    gap: var(--c-space-1);
    margin-top: var(--c-space-2);
    padding-top: var(--c-space-2);
  }

  .booking {
    margin-top: 0;
    padding: var(--c-card-pad);
  }

  .booking__clock {
    font-size: var(--c-font-meta);
  }

  /* 7 天横向滚动，不做压缩变形 */
  .dates {
    gap: var(--c-space-1);
    margin-top: var(--c-space-2);
    padding-bottom: var(--c-space-2);
    overflow-x: auto;
    scrollbar-width: none;
  }

  .dates::-webkit-scrollbar {
    display: none;
  }

  .date {
    flex: 0 0 88px;
    align-items: center;
    padding: var(--c-space-1);
    text-align: center;
  }

  .date strong {
    font-size: var(--c-font-body);
  }

  .date span {
    font-size: var(--c-font-meta);
  }

  .slots {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 8px;
  }

  .slot-skeleton {
    flex: 1;
    height: 52px;
    border-radius: var(--c-radius-control);
  }

  .slot {
    flex-direction: column;
    gap: 2px;
    height: auto;
    min-height: 52px;
    padding: var(--c-space-1) 4px;
    border-radius: var(--c-radius-control);
  }

  .slot__name {
    font-size: var(--c-font-body);
  }

  .slot__time {
    font-size: var(--c-font-meta);
    letter-spacing: -0.02em;
  }

  .legend {
    gap: var(--c-space-2);
    max-width: none;
    margin-top: var(--c-space-2);
    font-size: var(--c-font-meta);
  }

  .booking__map {
    max-width: none;
    margin-top: var(--c-space-2);
  }

  .booking__foot {
    flex-direction: column;
    align-items: stretch;
    gap: var(--c-space-2);
    margin-top: var(--c-space-3);
    padding-top: var(--c-space-2);
  }

  .booking__picked strong {
    font-size: var(--c-font-card-sm);
  }

  .booking__submit {
    width: 100%;
    height: 44px;
  }
}
</style>
