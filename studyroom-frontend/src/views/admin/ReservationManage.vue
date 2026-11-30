<script setup>
/**
 * 预约管理
 *
 * B26 GET /admin/reservations                分页 + 用户 / 自习室 / 状态 / 日期 / 时段筛选
 * B27 PUT /admin/reservations/{id}/cancel    强制取消（人不来 / 需立即释放座位）
 * B52 PUT /admin/reservations/{id}/check-in  代核销（人到了但无法自助签到）
 *
 * 两个动作都只对 reserveStatus=0 开放，但**用途不可互换**：
 *   代核销 0→4，座位继续占用到时段结束，窗口 [startTime, endTime]；
 *   强制取消 0→2，座位立即释放，无时间窗。
 * 窗口外的按钮置灰并给出 tooltip，避免管理员点了才撞 2008/2009。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleCheck, CircleClose, Refresh, Search } from '@element-plus/icons-vue'

import { forceCancelReservation, forceCheckInReservation, getReservations } from '@/api/admin/reservations'
import { useSystemStore } from '@/stores/system'
import { optionsOf, reserveStatus, timeSlot } from '@/utils/constants'
import { forceCheckInAvailability } from '@/utils/reservation'
import { reserveTagClass } from '@/utils/tag'
import { dateTimeFormat, now as serverNow } from '@/utils/time'

const systemStore = useSystemStore()

/* ==========================================================================
   列表
   ========================================================================== */

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const page = ref(1)
const pageSize = ref(10)

const filters = reactive({
  username: '',
  roomName: '',
  reserveStatus: '',
  reserveDate: '',
  timeSlot: '',
})

const statusOptions = optionsOf(reserveStatus)
const slotOptions = optionsOf(timeSlot)

const hasFilter = computed(() =>
  Boolean(
    filters.username.trim() ||
      filters.roomName.trim() ||
      filters.reserveStatus !== '' ||
      filters.reserveDate ||
      filters.timeSlot !== '',
  ),
)

/** 空格条件不下发，日期为空串会被后端当非法日期解析 */
function buildParams() {
  const params = {
    page: page.value,
    pageSize: pageSize.value,
    sort: 'createTime',
    order: 'desc',
  }
  const username = filters.username.trim()
  const roomName = filters.roomName.trim()
  if (username) params.username = username
  if (roomName) params.roomName = roomName
  if (filters.reserveStatus !== '' && filters.reserveStatus !== null) {
    params.reserveStatus = filters.reserveStatus
  }
  if (filters.reserveDate) params.reserveDate = filters.reserveDate
  if (filters.timeSlot !== '' && filters.timeSlot !== null) params.timeSlot = filters.timeSlot
  return params
}

/** B26 */
async function loadReservations() {
  loading.value = true
  try {
    const data = await getReservations(buildParams())
    rows.value = Array.isArray(data?.rows) ? data.rows : []
    total.value = Number(data?.total || 0)
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadReservations()
}

function reset() {
  filters.username = ''
  filters.roomName = ''
  filters.reserveStatus = ''
  filters.reserveDate = ''
  filters.timeSlot = ''
  search()
}

function onPageChange() {
  loadReservations()
}

function onSizeChange() {
  page.value = 1
  loadReservations()
}

/** 时段名：优先后端派生 slotName，退回本地字典 */
function slotName(row) {
  return row.slotName || systemStore.timeSlotMap?.[row.timeSlot]?.name || timeSlot[row.timeSlot] || '—'
}

/* ==========================================================================
   时间窗（代核销）
   ========================================================================== */

/**
 * 时钟脉冲：管理员把页面搁在那儿，13:00 / 17:00 一到按钮要自己切换可用状态。
 * 每 30 秒推进一次；时段字典是响应式的，晚到也会自动重算。
 */
const clockTick = ref(0)
let clockTimer = null

/**
 * 每行算一次代核销时间窗状态（B52 口径：闭区间 [startTime, endTime]）
 * 与 C32 的区别只有上界：C32 到 startTime+30min 就截止，B52 放宽到 endTime。
 */
const checkInStates = computed(() => {
  clockTick.value
  const nowValue = serverNow()
  const map = {}
  for (const row of rows.value) {
    map[row.id] = forceCheckInAvailability(row, { timeSlots: systemStore.timeSlots, now: nowValue })
  }
  return map
})

/** @param {object} row @returns {{ state:string, startTime?:string, endTime?:string }} */
function checkInOf(row) {
  return checkInStates.value[row?.id] || { state: 'inactive' }
}

/** 只有「待使用 + 落在 [startTime, endTime] 内」才允许点 */
function canForceCheckIn(row) {
  return row?.reserveStatus === 0 && checkInOf(row).state === 'open'
}

/**
 * 按钮置灰的原因，同时也是 tooltip 文案
 * @param {object} row
 * @returns {string} 空串表示可用，不弹 tooltip
 */
function checkInTip(row) {
  const info = checkInOf(row)
  if (info.state === 'open' || info.state === 'inactive') return ''
  if (info.state === 'early') return `未到时段开始（${info.startTime}），不能提前代核销`
  if (info.state === 'late') return `已过时段结束（${info.endTime}），不可补签`
  if (info.state === 'end-missing') return '时段字典缺少结束时刻，无法判断时间窗'
  if (info.state === 'dictionary-missing') return '时段字典未加载，请刷新页面'
  return '预约日期或时段异常，无法判断时间窗'
}

/* ==========================================================================
   强制取消
   ========================================================================== */

const cancelingId = ref(null)

/**
 * 强制取消：二次确认 -> B27 -> 刷新
 * 2002 用专属文案，静默请求避免与拦截器文案重复
 * @param {object} row
 */
async function cancel(row) {
  if (row.reserveStatus !== 0) return

  try {
    await ElMessageBox.confirm(
      `将取消「${row.username}」在「${row.roomName}」${row.reserveDate} ${slotName(row)} 的预约，座位时段立即释放且不写结单时间。确定继续？`,
      '强制取消预约',
      {
        type: 'warning',
        confirmButtonText: '确认取消',
        cancelButtonText: '再想想',
        confirmButtonClass: 'el-button--danger',
        closeOnClickModal: false,
      },
    )
  } catch {
    return
  }

  cancelingId.value = row.id
  try {
    await forceCancelReservation(row.id, { silent: true })
    ElMessage.success('已强制取消，座位时段已释放')
    await loadReservations()
  } catch (error) {
    // 业务码在 BizError.code（HTTP 200 业务失败）或 AxiosError.bizCode（HTTP 4xx/5xx）上
    const code = error?.code ?? error?.bizCode
    if (code === 2002) {
      ElMessage.warning('该预约不可取消')
      // 状态可能已被定时任务结单，刷新让列表回到真实状态
      await loadReservations()
    } else if (code) {
      ElMessage.error(error.bizMessage || error.message || '取消失败')
    }
  } finally {
    cancelingId.value = null
  }
}

/* ==========================================================================
   代核销（B52）
   ========================================================================== */

const forceCheckingId = ref(null)

/**
 * 代核销：二次确认 -> B52 -> 刷新列表
 *
 * 与「强制取消」是两个方向的操作，确认弹窗必须把后果说清：
 * 代核销后座位占用到时段结束、不释放，因此文案里带出 endTime。
 * 请求 silent，2002/2008/2009 用各自文案，避免与拦截器重复弹。
 *
 * @param {object} row
 */
async function forceCheckIn(row) {
  if (!canForceCheckIn(row)) return

  const { endTime } = checkInOf(row)
  try {
    await ElMessageBox.confirm(
      `确认已核实「${row.username || '该用户'}」到场，并代为核销「${row.roomName} ${row.seatNo}」${row.reserveDate} ${slotName(row)} 的预约吗？` +
        `代核销后座位将占用至 ${endTime || '时段结束'}，不可撤销。`,
      '代核销预约',
      {
        type: 'warning',
        confirmButtonText: '确认代签',
        cancelButtonText: '再想想',
        closeOnClickModal: false,
      },
    )
  } catch {
    return
  }

  forceCheckingId.value = row.id
  try {
    await forceCheckInReservation(row.id, { silent: true })
    ElMessage.success('代签成功，操作已记录审计')
    await loadReservations()
  } catch (error) {
    // 业务码在 BizError.code（HTTP 200 业务失败）或 AxiosError.bizCode（HTTP 4xx/5xx）上
    const code = error?.code ?? error?.bizCode
    if (code === 2002) {
      ElMessage.warning('该预约已不可核销')
      // 状态可能已被定时任务结单/释放，刷新让列表回到真实状态
      await loadReservations()
    } else if (code === 2008) {
      ElMessage.warning('未到签到时间，时段开始前不能代核销')
    } else if (code === 2009) {
      ElMessage.warning('已过签到时间，时段结束后不可补签')
      await loadReservations()
    } else {
      ElMessage.error(error?.bizMessage || error?.message || '代核销失败')
    }
  } finally {
    forceCheckingId.value = null
  }
}

onMounted(() => {
  systemStore.fetchTimeSlots()
  loadReservations()
  // 时间窗到达/关闭时按钮要自动切换
  clockTimer = window.setInterval(() => {
    clockTick.value += 1
  }, 30_000)
})

onBeforeUnmount(() => {
  if (clockTimer) window.clearInterval(clockTimer)
  clockTimer = null
})
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">预约管理</h1>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadReservations">刷新</el-button>
    </header>

    <!-- 筛选 -->
    <div class="ap-filter">
      <el-input
        v-model="filters.username"
        class="ap-filter__input"
        placeholder="按用户名筛选"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-input
        v-model="filters.roomName"
        class="ap-filter__input"
        placeholder="按自习室筛选"
        clearable
        @keyup.enter="search"
        @clear="search"
      />
      <el-date-picker
        v-model="filters.reserveDate"
        class="ap-filter__date"
        type="date"
        placeholder="预约日期"
        value-format="YYYY-MM-DD"
        clearable
        @change="search"
      />
      <el-select
        v-model="filters.reserveStatus"
        class="ap-filter__select"
        placeholder="全部状态"
        clearable
        @change="search"
      >
        <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select
        v-model="filters.timeSlot"
        class="ap-filter__select"
        placeholder="全部时段"
        clearable
        @change="search"
      >
        <el-option v-for="item in slotOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button :disabled="!hasFilter" @click="reset">重置</el-button>
    </div>

    <!-- 表格 -->
    <div class="ap-table">
      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        empty-text="没有符合条件的预约记录，试试放宽筛选条件"
      >
        <el-table-column prop="id" label="ID" width="68" />

        <el-table-column label="用户" min-width="150">
          <template #default="{ row }">
            <div class="user">
              <span class="user__avatar">{{ (row.username || '?').slice(0, 1).toUpperCase() }}</span>
              <div class="user__text">
                <p class="user__name">{{ row.username || '—' }}</p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="自习室" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="ap-room">{{ row.roomName || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="座位" width="90">
          <template #default="{ row }">
            <span class="seat">{{ row.seatNo || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="日期 / 时段" width="150">
          <template #default="{ row }">
            <p class="ap-mono">{{ row.reserveDate }} {{ slotName(row) }}</p>
            <!-- <p class="slot">{{ slotName(row) }}</p> -->
          </template>
        </el-table-column>

        <el-table-column label="状态" width="102" align="center">
          <template #default="{ row }">
            <el-tag size="small" :class="reserveTagClass(row.reserveStatus)">
              {{ row.reserveStatusName || reserveStatus[row.reserveStatus] || '—' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" width="140">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
            <p v-if="row.checkinTime" class="checkinat">
              签到 {{ dateTimeFormat(row.checkinTime, 'MM-DD HH:mm') }}
            </p>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="198" align="center" fixed="right">
          <template #default="{ row }">
            <div class="ops">
              <!-- 代核销：仅「待使用」显示；窗口外（未开始 / 已过时段结束）置灰并说明原因 -->
              <el-tooltip v-if="row.reserveStatus === 0" :disabled="!checkInTip(row)" :content="checkInTip(row)" placement="top">
                <span>
                  <el-button
                    type="primary"
                    link
                    size="small"
                    :icon="CircleCheck"
                    :disabled="!canForceCheckIn(row)"
                    :loading="forceCheckingId === row.id"
                    @click="forceCheckIn(row)"
                  >
                    代核销
                  </el-button>
                </span>
              </el-tooltip>

              <el-tooltip
                :disabled="row.reserveStatus === 0"
                content="仅「待使用」预约可强制取消"
                placement="top"
              >
                <span>
                  <el-button
                    type="danger"
                    link
                    size="small"
                    :icon="CircleClose"
                    :disabled="row.reserveStatus !== 0"
                    :loading="cancelingId === row.id"
                    @click="cancel(row)"
                  >
                    强制取消
                  </el-button>
                </span>
              </el-tooltip>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <footer class="ap-table__foot">
        <span class="ap-table__total">共 {{ total }} 条记录</span>
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next, jumper"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </footer>
    </div>
  </section>
</template>

<style scoped>
/* 版式统一走全局 .ap-*（见 styles/admin-pages.css），这里只保留本页特有的单元格样式 */

/* 5 个筛选字段比通用列表页多，收窄一点让 1440 宽下能排成一行 */
.ap-filter__input {
  width: 178px;
}

.ap-filter__select {
  width: 132px;
}

.ap-filter__date {
  width: 148px !important;
}

/* ---------------- 用户单元格 ---------------- */
.user {
  display: flex;
  gap: 9px;
  align-items: center;
  min-width: 0;
}

.user__avatar {
  display: grid;
  flex-shrink: 0;
  width: 30px;
  height: 30px;
  font-size: 14px;
  font-weight: 600;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: 50%;
  place-items: center;
}

.user__text {
  min-width: 0;
  line-height: 1.25;
}

.user__name {
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  line-height: 1.3;
  line-height: 1.3;
  color: var(--table-cell-text);
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------------- 其他单元格 ---------------- */
/* 座位号：等宽 + 浅蓝胶囊。
   原来 #f5f7fa 的灰底和表头 #fafbfc 几乎同色，白表格里等于「没有背景」，
   一列扫下去抓不住座位号；换成 info 槽位后与状态列形成冷暖对比。 */
.seat {
  display: inline-block;
  padding: 0 7px;
  font-family: var(--font-mono);
  font-size: var(--font-size-caption);
  font-weight: 500;
  line-height: 20px;
  color: var(--tag-info-fg);
  background-color: var(--tag-info-bg);
  border-radius: 4px;
}

.slot {
  margin-top: 1px;
  font-size: 12px;
  color: var(--table-head-text);
}

/* 签到时刻：跟在提交时间下的第二行，绿色表示「已核销/已签到」 */
.checkinat {
  margin-top: 1px;
  font-family: var(--font-mono);
  font-size: 12px;
  line-height: 1.25;
  color: var(--color-success);
}

/* 操作列：两个 link 按钮并排，10px 间距让「代核销 / 强制取消」读作两个独立动作，
   2px 会粘成一串文字，反而弱化了可点感 */
.ops {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-content: center;
}
</style>
