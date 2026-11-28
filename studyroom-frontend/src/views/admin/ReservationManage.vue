<script setup>
/**
 * 预约管理
 *
 * B26 GET /admin/reservations                分页 + 用户 / 自习室 / 状态 / 日期 / 时段筛选
 * B27 PUT /admin/reservations/{id}/cancel    强制取消（仅「待使用」可操作，2002 不可取消）
 *
 * 强制取消只对 reserveStatus=0 的预约开放，其余状态按钮置灰，避免让用户点了才报错。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'

import { forceCancelReservation, getReservations } from '@/api/admin/reservations'
import { useSystemStore } from '@/stores/system'
import { optionsOf, reserveStatus, timeSlot } from '@/utils/constants'
import { dateTimeFormat } from '@/utils/time'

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

/** 状态 -> el-tag 类型，与 C 端个人中心保持一致 */
const statusTagType = { 0: 'warning', 1: 'success', 2: 'info', 3: 'info' }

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

onMounted(() => {
  systemStore.fetchTimeSlots()
  loadReservations()
})
</script>

<template>
  <section class="manage">
    <header class="manage__head">
      <div>
        <h1 class="manage__title">预约管理</h1>
        <p class="manage__desc">查看全部用户的预约记录，对「待使用」预约执行强制取消</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadReservations">刷新</el-button>
    </header>

    <!-- 筛选 -->
    <div class="filter">
      <el-input
        v-model="filters.username"
        class="filter__input"
        placeholder="按用户名筛选"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-input
        v-model="filters.roomName"
        class="filter__input"
        placeholder="按自习室筛选"
        clearable
        @keyup.enter="search"
        @clear="search"
      />
      <el-date-picker
        v-model="filters.reserveDate"
        class="filter__date"
        type="date"
        placeholder="预约日期"
        value-format="YYYY-MM-DD"
        clearable
        @change="search"
      />
      <el-select
        v-model="filters.reserveStatus"
        class="filter__select"
        placeholder="全部状态"
        clearable
        @change="search"
      >
        <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select
        v-model="filters.timeSlot"
        class="filter__select"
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
    <div class="tablebox">
      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        empty-text="没有符合条件的预约记录，试试放宽筛选条件"
      >
        <el-table-column prop="id" label="ID" width="68" />

        <el-table-column label="用户" min-width="140">
          <template #default="{ row }">
            <div class="user">
              <span class="user__avatar">{{ (row.username || '?').slice(0, 1).toUpperCase() }}</span>
              <div class="user__text">
                <p class="user__name">{{ row.username || '—' }}</p>
                <p class="user__uid">UID {{ row.userId }}</p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="roomName" label="自习室" min-width="150" show-overflow-tooltip />

        <el-table-column label="座位" width="90">
          <template #default="{ row }">
            <span class="seat">{{ row.seatNo || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="日期 / 时段" width="150">
          <template #default="{ row }">
            <p class="mono">{{ row.reserveDate }}</p>
            <p class="slot">{{ slotName(row) }}</p>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="92" align="center">
          <template #default="{ row }">
            <el-tag
              :type="statusTagType[row.reserveStatus] || 'info'"
              size="small"
              effect="light"
            >
              {{ row.reserveStatusName || reserveStatus[row.reserveStatus] || '—' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" width="140">
          <template #default="{ row }">
            <span class="mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="112" align="center" fixed="right">
          <template #default="{ row }">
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
                  :disabled="row.reserveStatus !== 0"
                  :loading="cancelingId === row.id"
                  @click="cancel(row)"
                >
                  强制取消
                </el-button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>

      <footer class="tablebox__foot">
        <span class="tablebox__total">共 {{ total }} 条记录</span>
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
.manage {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.manage__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}

.manage__title {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-main);
}

.manage__desc {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

/* ---------------- 筛选 ---------------- */
.filter {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.filter__input {
  width: 170px;
}

.filter__select {
  width: 130px;
}

.filter__date {
  width: 150px !important;
}

/* ---------------- 表格 ---------------- */
.tablebox {
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.tablebox :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.tablebox :deep(.el-table th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
  background-color: #fafbfc;
}

.tablebox :deep(.el-table td.el-table__cell) {
  border-bottom: 1px solid #f1f3f6;
}

.user {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.user__avatar {
  display: grid;
  flex-shrink: 0;
  width: 28px;
  height: 28px;
  font-size: 12px;
  font-weight: 600;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: 50%;
  place-items: center;
}

.user__text {
  min-width: 0;
}

.user__name {
  overflow: hidden;
  font-size: 13px;
  color: var(--text-main);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user__uid {
  margin-top: 1px;
  font-family: var(--font-mono);
  font-size: 10px;
  color: #9ca3af;
}

.seat {
  display: inline-block;
  padding: 1px 7px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-secondary);
  background-color: #f5f7fa;
  border-radius: var(--radius-sm);
}

.mono {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-secondary);
}

.slot {
  margin-top: 1px;
  font-size: 11px;
  color: var(--text-muted);
}

.tablebox__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
}

.tablebox__total {
  font-size: 12px;
  color: var(--text-muted);
}

/* 卡片悬浮：与全局一致的 300ms 阴影过渡 */
.filter,
.tablebox {
  transition: box-shadow 300ms var(--ease-out);
}

.filter:hover,
.tablebox:hover {
  box-shadow: var(--shadow-card-hover);
}
</style>
