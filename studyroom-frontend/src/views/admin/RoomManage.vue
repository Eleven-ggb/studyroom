<script setup>
/**
 * 自习室管理
 *
 * B17 GET    /admin/rooms            分页 + 名称模糊 + 分类 + 状态
 * B18 POST   /admin/rooms            新增
 * B19 PUT    /admin/rooms/{id}       编辑
 * B20 DELETE /admin/rooms/{id}       软删除（4002 存在未完成预约）
 *
 * 列表数据全部以服务端为准：筛选、分页都走后端，前端不再本地过滤切片。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'

import { createRoom, deleteRoom, getRooms, updateRoom } from '@/api/admin/rooms'
import { useSystemStore } from '@/stores/system'
import { optionsOf, roomStatus } from '@/utils/constants'

const router = useRouter()
const systemStore = useSystemStore()

/* ==========================================================================
   列表
   ========================================================================== */

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const page = ref(1)
const pageSize = ref(10)

const filters = reactive({ name: '', categoryId: '', roomStatus: '' })

const statusOptions = optionsOf(roomStatus)
const categories = computed(() => systemStore.roomCategories || [])

/**
 * 组装查询参数：空值不下发，避免后端收到 `name=` 之类的空条件
 * @returns {Record<string, unknown>}
 */
function buildParams() {
  const params = {
    page: page.value,
    pageSize: pageSize.value,
    sort: 'createTime',
    order: 'desc',
  }
  const name = filters.name.trim()
  if (name) params.name = name
  if (filters.categoryId !== '' && filters.categoryId !== null) params.categoryId = filters.categoryId
  if (filters.roomStatus !== '' && filters.roomStatus !== null) params.roomStatus = filters.roomStatus
  return params
}

/** B17 */
async function loadRooms() {
  loading.value = true
  try {
    const data = await getRooms(buildParams())
    rows.value = Array.isArray(data?.rows) ? data.rows : []
    total.value = Number(data?.total || 0)
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

/** 查询：条件变化必须回到第一页，否则会停在一个不存在的页码上 */
function search() {
  page.value = 1
  loadRooms()
}

function reset() {
  filters.name = ''
  filters.categoryId = ''
  filters.roomStatus = ''
  search()
}

function onPageChange() {
  loadRooms()
}

function onSizeChange() {
  page.value = 1
  loadRooms()
}

/* ==========================================================================
   新增 / 编辑
   ========================================================================== */

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref(null)

/** 与 B18 请求体一一对应（coverImage 选填） */
const blankForm = () => ({
  id: null,
  name: '',
  categoryId: '',
  location: '',
  openTime: '08:00',
  closeTime: '22:00',
  roomStatus: 1,
  description: '',
  coverImage: '',
})

const form = reactive(blankForm())

const rules = {
  name: [
    { required: true, message: '请输入自习室名称', trigger: 'blur' },
    { max: 30, message: '名称不超过 30 个字符', trigger: 'blur' },
  ],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  location: [{ required: true, message: '请输入位置', trigger: 'blur' }],
  openTime: [{ required: true, message: '请选择开放时间', trigger: 'change' }],
  closeTime: [{ required: true, message: '请选择关闭时间', trigger: 'change' }],
  description: [{ required: true, message: '请填写自习室介绍', trigger: 'blur' }],
}

function resetForm() {
  Object.assign(form, blankForm())
  formRef.value?.clearValidate()
}

function openCreate() {
  dialogMode.value = 'create'
  resetForm()
  dialogVisible.value = true
}

/**
 * 打开编辑：字段严格取自列表行（RoomVO），不做额外聚合
 * @param {object} row
 */
function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    name: row.name || '',
    categoryId: row.categoryId ?? '',
    location: row.location || '',
    openTime: row.openTime || '08:00',
    closeTime: row.closeTime || '22:00',
    roomStatus: row.roomStatus ?? 1,
    description: row.description || '',
    coverImage: row.coverImage || '',
  })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

/**
 * 跳转座位管理：带上名称，目标页头部可直接展示，省一次详情请求
 * @param {object} row
 */
function openSeats(row) {
  router.push({
    name: 'admin-seats',
    params: { roomId: row.id },
    query: { name: row.name },
  })
}

/**
 * 提交：成功后关闭弹窗 -> 提示 -> 刷新列表
 */
async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  if (form.openTime >= form.closeTime) {
    ElMessage.warning('开放时间需早于关闭时间')
    return
  }

  const payload = {
    name: form.name.trim(),
    categoryId: Number(form.categoryId),
    location: form.location.trim(),
    openTime: form.openTime,
    closeTime: form.closeTime,
    description: form.description.trim(),
    roomStatus: form.roomStatus,
    coverImage: form.coverImage.trim(),
  }

  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createRoom(payload)
      ElMessage.success('已新增自习室')
      dialogVisible.value = false
      page.value = 1
      await loadRooms()
    } else {
      await updateRoom(form.id, payload)
      ElMessage.success('已保存修改')
      dialogVisible.value = false
      await loadRooms()
    }
  } catch {
    // 400 / 403 / 500 已由拦截器提示，弹窗保留让用户改
  } finally {
    submitting.value = false
  }
}

/* ==========================================================================
   删除
   ========================================================================== */

const deletingId = ref(null)

/**
 * 删除：二次确认 -> B20 -> 刷新
 * 4002 单独提示，且静默请求避免拦截器再弹一条不同文案
 * @param {object} row
 */
async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `删除后「${row.name}」及其全部座位将被移除，且不可恢复。确定继续？`,
      '删除自习室',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
        closeOnClickModal: false,
      },
    )
  } catch {
    return
  }

  deletingId.value = row.id
  try {
    await deleteRoom(row.id, { silent: true })
    ElMessage.success('已删除自习室')
    // 删掉当前页最后一条时回退一页，避免停在空页
    const maxPage = Math.max(1, Math.ceil((total.value - 1) / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
    await loadRooms()
  } catch (error) {
    // 业务码在 BizError.code（HTTP 200 业务失败）或 AxiosError.bizCode（HTTP 4xx/5xx）上
    const code = error?.code ?? error?.bizCode
    if (code === 4002) {
      ElMessage.warning('存在未完成预约，禁止删除')
    } else if (code) {
      ElMessage.error(error.bizMessage || error.message || '删除失败')
    }
    // 网络类错误拦截器已提示，无需重复
  } finally {
    deletingId.value = null
  }
}

onMounted(async () => {
  // 分类字典与列表并行，字典失败不阻塞列表
  systemStore.fetchRoomCategories()
  await loadRooms()
})
</script>

<template>
  <section class="manage">
    <header class="manage__head">
      <div>
        <h1 class="manage__title">自习室管理</h1>
        <p class="manage__desc">维护自习室基础信息、开放状态与座位规模</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增自习室</el-button>
    </header>

    <!-- 筛选 -->
    <div class="filter">
      <el-input
        v-model="filters.name"
        class="filter__input"
        placeholder="搜索自习室名称"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select
        v-model="filters.categoryId"
        class="filter__select"
        placeholder="全部分类"
        clearable
        @change="search"
      >
        <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-select
        v-model="filters.roomStatus"
        class="filter__select"
        placeholder="全部状态"
        clearable
        @change="search"
      >
        <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <!-- 表格 -->
    <div class="tablebox">
      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        empty-text="暂无自习室，点击右上角「新增自习室」开始创建"
      >
        <el-table-column label="自习室" min-width="190">
          <template #default="{ row }">
            <div class="roomcell">
              <span
                class="roomcell__thumb"
                :class="{ 'roomcell__thumb--img': row.coverImage }"
                :style="row.coverImage ? { backgroundImage: `url(${row.coverImage})` } : null"
              >
                {{ row.coverImage ? '' : (row.name || '?').slice(0, 1) }}
              </span>
              <div class="roomcell__text">
                <p class="roomcell__name">{{ row.name }}</p>
                <p class="roomcell__id">
                  {{ row.categoryName }} · ROOM-{{ String(row.id).padStart(3, '0') }}
                </p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="location" label="位置" min-width="110" show-overflow-tooltip />

        <el-table-column label="开放时间" width="118">
          <template #default="{ row }">
            <span class="mono">{{ row.openTime }} – {{ row.closeTime }}</span>
          </template>
        </el-table-column>

        <el-table-column label="座位数" width="64" align="center">
          <template #default="{ row }">
            <span class="mono">{{ row.totalSeats ?? 0 }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="70" align="center">
          <template #default="{ row }">
            <el-tag :type="row.roomStatus === 1 ? 'success' : 'info'" size="small" effect="light">
              {{ roomStatus[row.roomStatus] }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="204" align="center" fixed="right">
          <template #default="{ row }">
            <div class="rowactions">
              <el-button type="primary" link size="small" @click="openSeats(row)">座位管理</el-button>
              <el-button type="primary" link size="small" @click="openEdit(row)">编辑</el-button>
              <el-button
                type="danger"
                link
                size="small"
                :loading="deletingId === row.id"
                @click="remove(row)"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <footer class="tablebox__foot">
        <span class="tablebox__total">共 {{ total }} 间</span>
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

    <!-- 新增 / 编辑 -->
    <el-dialog
      append-to-body
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增自习室' : '编辑自习室'"
      width="580px"
      :close-on-click-modal="false"
      class="room-dialog"
      @closed="resetForm"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="例如：明德楼静音二厅" maxlength="30" show-word-limit />
        </el-form-item>

        <el-form-item label="分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择分类" class="dialog__full">
            <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="位置" prop="location">
          <el-input v-model="form.location" placeholder="例如：明德楼二层 205 室" maxlength="60" />
        </el-form-item>

        <el-form-item label="开放时间" prop="openTime">
          <div class="dialog__time">
            <el-time-select
              v-model="form.openTime"
              start="06:00"
              end="23:00"
              step="00:30"
              placeholder="开始"
              class="dialog__timesel"
            />
            <span>至</span>
            <el-time-select
              v-model="form.closeTime"
              start="06:30"
              end="23:59"
              step="00:30"
              placeholder="结束"
              class="dialog__timesel"
            />
          </div>
        </el-form-item>

        <el-form-item label="状态">
          <el-radio-group v-model="form.roomStatus">
            <el-radio :value="1">开放</el-radio>
            <el-radio :value="0">关闭</el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="封面图" prop="coverImage">
          <div class="dialog__cover">
            <el-input v-model="form.coverImage" placeholder="选填，封面图 URL（先经上传接口取得）" clearable />
            <span
              v-if="form.coverImage"
              class="dialog__cover-preview"
              :style="{ backgroundImage: `url(${form.coverImage})` }"
            />
          </div>
        </el-form-item>

        <el-form-item label="介绍" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="一句话说明环境、设施或适合的学习场景"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">
          {{ dialogMode === 'create' ? '创建' : '保存' }}
        </el-button>
      </template>
    </el-dialog>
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
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.filter__input {
  width: 240px;
}

.filter__select {
  width: 150px;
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

.roomcell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.roomcell__thumb {
  display: grid;
  flex-shrink: 0;
  width: 34px;
  height: 34px;
  font-size: 14px;
  font-weight: 600;
  color: #64748b;
  background-color: #eef2f7;
  background-position: center;
  background-size: cover;
  border-radius: 6px;
  place-items: center;
}

.roomcell__thumb--img {
  color: transparent;
}

.roomcell__text {
  min-width: 0;
}

.roomcell__name {
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-main);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.roomcell__id {
  margin-top: 2px;
  overflow: hidden;
  font-size: 10.5px;
  color: #9ca3af;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.mono {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-secondary);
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

.rowactions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  align-items: center;
  justify-content: center;
}

/* ---------------- 弹窗 ---------------- */
.dialog__full {
  width: 100%;
}

.dialog__time {
  display: flex;
  align-items: center;
  gap: 10px;
}

.dialog__time span {
  font-size: 12px;
  color: var(--text-muted);
}

.dialog__timesel {
  width: 132px;
}

.dialog__cover {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.dialog__cover-preview {
  flex-shrink: 0;
  width: 44px;
  height: 34px;
  background-color: #f1f5f9;
  background-position: center;
  background-size: cover;
  border: 1px solid var(--border-color);
  border-radius: 6px;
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
