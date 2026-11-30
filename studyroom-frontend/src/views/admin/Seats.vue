<script setup>
/**
 * 座位管理（B21~B25）
 *
 * B21 GET    /admin/rooms/{roomId}/seats        座位列表（非分页）
 * B22 POST   /admin/rooms/{roomId}/seats/generate  按行列批量生成
 * B23 POST   /admin/rooms/{roomId}/seats/import    CSV 导入
 * B24 PUT    /admin/seats/{id}                  编辑（seatId 不可变）
 * B25 DELETE /admin/seats/{id}                  软删除（4004 存在未完成预约）
 *
 * 设计要点：
 *   1. 列表一次取全量，前端不做分页——单个自习室座位规模有限，且「布局预览」需要完整数据；
 *   2. 生成与导入都可能「复活」已软删座位，后端返回的是实际生效条数，提示直接用它；
 *   3. 座位编号在自习室内唯一，改号冲突由后端给 400 + 具体文案，页面原样透出。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Download, Plus, Refresh, Upload } from '@element-plus/icons-vue'

import { deleteSeat, generateSeats, getSeats, importSeats, updateSeat } from '@/api/admin/seats'
import { bizCodeOf, bizMessageOf } from '@/utils/biz'
import { tagClass } from '@/utils/tag'

const props = defineProps({
  roomId: { type: [String, Number], required: true },
})

const route = useRoute()
const router = useRouter()

const roomId = computed(() => Number(props.roomId))
/** 名称从列表页 query 带过来，省一次详情请求；直接访问时退回编号 */
const roomName = computed(() =>
  typeof route.query.name === 'string' && route.query.name.trim()
    ? route.query.name.trim()
    : `自习室 #${roomId.value}`,
)

/* ==========================================================================
   列表
   ========================================================================== */

const seats = ref([])
const loading = ref(false)
const loadError = ref('')

/** B21 */
async function loadSeats() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await getSeats(roomId.value)
    seats.value = Array.isArray(data) ? data : []
  } catch (error) {
    seats.value = []
    // 2003 自习室不存在：给整页错误态，避免用户以为「还没排座位」
    loadError.value =
      bizCodeOf(error) === 2003 ? '自习室不存在或已被删除' : '座位列表加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

const stats = computed(() => {
  let lecture = 0
  let entrance = 0
  let maxRow = 0
  let maxCol = 0
  for (const seat of seats.value) {
    if (seat.landmark === 1) lecture += 1
    else if (seat.landmark === 2) entrance += 1
    maxRow = Math.max(maxRow, Number(seat.row) || 0)
    maxCol = Math.max(maxCol, Number(seat.col) || 0)
  }
  return { total: seats.value.length, lecture, entrance, maxRow, maxCol }
})

/** 布局预览：座位过多时关掉，避免一次渲染上千个格子把页面拖慢 */
const showPreview = computed(() => seats.value.length > 0 && seats.value.length <= 400)

const gridStyle = computed(() => ({
  gridTemplateColumns: `repeat(${Math.max(1, stats.value.maxCol)}, 44px)`,
  gridTemplateRows: `repeat(${Math.max(1, stats.value.maxRow)}, 34px)`,
}))

/** landmark：0 普通 / 1 讲台 / 2 入口 */
const landmarkOptions = [
  { value: 0, label: '普通' },
  { value: 1, label: '讲台' },
  { value: 2, label: '入口' },
]

function landmarkLabel(value) {
  return landmarkOptions.find((item) => item.value === (value ?? 0))?.label || '普通'
}

/** 地标 -> 马卡龙槽位：讲台暖橙、入口清新绿，普通座位退到浅灰 */
const LANDMARK_TONE = { 0: 'neutral', 1: 'warning', 2: 'success' }
const landmarkTag = (value) => LANDMARK_TONE[value] || 'neutral'

/* ==========================================================================
   批量生成（B22）
   ========================================================================== */

const genVisible = ref(false)
const generating = ref(false)
const genFormRef = ref(null)

const genForm = reactive({
  rows: 5,
  cols: 8,
  prefix: 'A',
  skip: '',
  lecture: '',
  entrance: '',
})

const genRules = {
  rows: [{ required: true, message: '请输入行数', trigger: 'blur' }],
  cols: [{ required: true, message: '请输入列数', trigger: 'blur' }],
}

/** 把「1,3,5」这类输入解析成正整数数组，非法项直接丢弃（提交前还会再校验一次范围） */
function parseIndexList(text) {
  return String(text || '')
    .split(/[,，\s]+/)
    .map((item) => item.trim())
    .filter(Boolean)
    .map(Number)
    .filter((num) => Number.isInteger(num) && num > 0)
}

const genTotal = computed(() => Number(genForm.rows || 0) * Number(genForm.cols || 0))

const genPreview = computed(() => {
  const total = genTotal.value
  if (!total) return { count: 0, sample: '—' }
  const skipCount = parseIndexList(genForm.skip).filter((num) => num <= total).length
  const width = Math.max(2, String(total).length)
  const prefix = (genForm.prefix || '').trim()
  return {
    count: Math.max(0, total - skipCount),
    sample: `${prefix}${'1'.padStart(width, '0')} ~ ${prefix}${String(total).padStart(width, '0')}`,
  }
})

function openGenerate() {
  Object.assign(genForm, { rows: 5, cols: 8, prefix: 'A', skip: '', lecture: '', entrance: '' })
  genFormRef.value?.clearValidate()
  genVisible.value = true
}

/**
 * 提交生成：序号越界时先在前端拦下，避免后端整批拒绝后用户不知道哪一项错了
 * @returns {Promise<void>}
 */
async function submitGenerate() {
  const valid = await genFormRef.value?.validate().catch(() => false)
  if (!valid || generating.value) return

  const total = genTotal.value
  const skipSeats = parseIndexList(genForm.skip).filter((num) => num <= total)
  const lectureArea = parseIndexList(genForm.lecture).filter((num) => num <= total)
  const entranceArea = parseIndexList(genForm.entrance).filter((num) => num <= total)

  if (parseIndexList(genForm.skip).some((num) => num > total)) {
    ElMessage.warning(`跳过序号不能超过 ${total}`)
    return
  }
  if (lectureArea.some((num) => skipSeats.includes(num)) || entranceArea.some((num) => skipSeats.includes(num))) {
    ElMessage.warning('讲台 / 入口区不能同时被跳过')
    return
  }
  if (lectureArea.some((num) => entranceArea.includes(num))) {
    ElMessage.warning('同一座位不能既是讲台又是入口')
    return
  }

  const payload = { rows: Number(genForm.rows), cols: Number(genForm.cols) }
  const prefix = (genForm.prefix || '').trim()
  if (prefix) payload.prefix = prefix
  if (skipSeats.length) payload.skipSeats = skipSeats
  if (lectureArea.length) payload.lectureArea = lectureArea
  if (entranceArea.length) payload.entranceArea = entranceArea

  generating.value = true
  try {
    const data = await generateSeats(roomId.value, payload)
    ElMessage.success(`已生成 ${data?.generated ?? 0} 个座位`)
    genVisible.value = false
    await loadSeats()
  } catch (error) {
    if (bizCodeOf(error) || error?.response) ElMessage.error(bizMessageOf(error, '生成失败'))
  } finally {
    generating.value = false
  }
}

/* ==========================================================================
   CSV 导入（B23）
   ========================================================================== */

const importVisible = ref(false)
const importing = ref(false)
const importResult = ref(null)

/** 模板：UTF-8 BOM + 表头，Excel 打开中文不乱码；landmark 0/1/2 */
function downloadTemplate() {
  const lines = [
    'seatNo,row,col,landmark',
    'A01,1,1,0',
    'A02,1,2,0',
    'A03,1,3,1',
    'B01,2,1,2',
  ]
  const blob = new Blob([`\uFEFF${lines.join('\r\n')}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = '座位导入模板.csv'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

function openImport() {
  importResult.value = null
  importVisible.value = true
}

/** 只做轻量前置校验，字段合法性以后端为准 */
function beforeImport(file) {
  const isCsv = /\.csv$/i.test(file.name || '')
  if (!isCsv) {
    ElMessage.warning('请选择 .csv 文件')
    return false
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.warning('CSV 文件不能超过 2MB')
    return false
  }
  return true
}

/**
 * @param {{ file: File, onSuccess: Function, onError: Function }} options
 */
async function doImport(options) {
  importing.value = true
  importResult.value = null
  try {
    const data = await importSeats(roomId.value, options.file)
    importResult.value = data || { imported: 0, failed: 0 }
    ElMessage.success(`导入完成：成功 ${importResult.value.imported} 条，失败 ${importResult.value.failed} 条`)
    options.onSuccess?.(data)
    await loadSeats()
  } catch (error) {
    if (bizCodeOf(error) || error?.response) ElMessage.error(bizMessageOf(error, '导入失败'))
    options.onError?.(error)
  } finally {
    importing.value = false
  }
}

/* ==========================================================================
   编辑（B24）
   ========================================================================== */

const editVisible = ref(false)
const editSubmitting = ref(false)
const editFormRef = ref(null)
const editForm = reactive({ id: null, seatNo: '', row: 1, col: 1, landmark: 0 })

const editRules = {
  seatNo: [
    { required: true, message: '请输入座位编号', trigger: 'blur' },
    { max: 20, message: '编号不超过 20 个字符', trigger: 'blur' },
  ],
  row: [{ required: true, message: '请输入行号', trigger: 'blur' }],
  col: [{ required: true, message: '请输入列号', trigger: 'blur' }],
}

function openEdit(seat) {
  Object.assign(editForm, {
    id: seat.id,
    seatNo: seat.seatNo || '',
    row: seat.row ?? 1,
    col: seat.col ?? 1,
    landmark: seat.landmark ?? 0,
  })
  editFormRef.value?.clearValidate()
  editVisible.value = true
}

/** @returns {Promise<void>} */
async function submitEdit() {
  const valid = await editFormRef.value?.validate().catch(() => false)
  if (!valid || editSubmitting.value) return

  editSubmitting.value = true
  try {
    await updateSeat(editForm.id, {
      seatNo: editForm.seatNo.trim(),
      row: Number(editForm.row),
      col: Number(editForm.col),
      landmark: Number(editForm.landmark),
    })
    ElMessage.success('座位已更新')
    editVisible.value = false
    await loadSeats()
  } catch (error) {
    // 编号冲突等由后端给具体文案（HTTP 400, code=0）
    if (bizCodeOf(error) || error?.response) ElMessage.error(bizMessageOf(error, '保存失败'))
  } finally {
    editSubmitting.value = false
  }
}

/* ==========================================================================
   删除（B25）
   ========================================================================== */

const deletingId = ref(null)

/**
 * @param {object} seat
 * @returns {Promise<void>}
 */
async function remove(seat) {
  try {
    await ElMessageBox.confirm(
      `删除后座位「${seat.seatNo}」将从该自习室移除，C 端不可再预约，且不可恢复。确定继续？`,
      '删除座位',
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

  deletingId.value = seat.id
  try {
    await deleteSeat(seat.id, { silent: true })
    ElMessage.success('座位已删除')
    await loadSeats()
  } catch (error) {
    const code = bizCodeOf(error)
    if (code === 4004) ElMessage.warning('该座位存在未完成预约，禁止删除')
    else if (code || error?.response) ElMessage.error(bizMessageOf(error, '删除失败'))
  } finally {
    deletingId.value = null
  }
}

onMounted(loadSeats)
</script>

<template>
  <section class="ap seats">
    <header class="ap__head">
      <div>
        <button class="back" type="button" @click="router.push('/admin/rooms')">
          <el-icon><ArrowLeft /></el-icon>
          自习室管理
        </button>
        <h1 class="ap__title">座位管理</h1>
        <p class="ap__desc">{{ roomName }} · 自习室 #{{ roomId }}</p>
      </div>
      <div class="ap__head-actions">
        <el-button :icon="Refresh" :loading="loading" @click="loadSeats">刷新</el-button>
        <el-button :icon="Upload" @click="openImport">导入 CSV</el-button>
        <el-button type="primary" :icon="Plus" @click="openGenerate">批量生成</el-button>
      </div>
    </header>

    <!-- 指标条 -->
    <div class="stats">
      <div class="stats__item">
        <span>座位总数</span>
        <strong>{{ stats.total }}</strong>
      </div>
      <div class="stats__item">
        <span>布局</span>
        <strong v-if="stats.total" class="stats__pair">
          {{ stats.maxRow }} <em>行</em> × {{ stats.maxCol }} <em>列</em>
        </strong>
        <strong v-else class="stats__pair">—</strong>
      </div>
      <div class="stats__item">
        <span>讲台区</span>
        <strong>{{ stats.lecture }}</strong>
      </div>
      <div class="stats__item">
        <span>入口区</span>
        <strong>{{ stats.entrance }}</strong>
      </div>
    </div>

    <!-- 布局预览 -->
    <section v-if="showPreview" class="preview">
      <header class="preview__head">
        <h2>布局预览</h2>
        <div class="legend">
          <span class="legend__dot legend__dot--0" />普通
          <span class="legend__dot legend__dot--1" />讲台
          <span class="legend__dot legend__dot--2" />入口
        </div>
      </header>
      <div class="preview__scroll">
        <div class="grid" :style="gridStyle">
          <span
            v-for="seat in seats"
            :key="`p-${seat.id}`"
            class="cell"
            :class="`cell--${seat.landmark ?? 0}`"
            :style="{ gridRow: seat.row, gridColumn: seat.col }"
            :title="`${seat.seatNo} · 第 ${seat.row} 行 第 ${seat.col} 列`"
          >
            {{ seat.seatNo }}
          </span>
        </div>
      </div>
    </section>

    <!-- 列表 -->
    <div class="ap-table">
      <el-empty v-if="loadError" :description="loadError" :image-size="96">
        <el-button @click="loadSeats">重新加载</el-button>
        <el-button type="primary" @click="router.push('/admin/rooms')">返回列表</el-button>
      </el-empty>

      <template v-else>
        <el-table v-loading="loading" :data="seats" row-key="id">
          <template #empty>
            <el-empty description="该自习室还没有座位，先用「批量生成」铺一排吧" :image-size="88">
              <el-button type="primary" :icon="Plus" @click="openGenerate">批量生成</el-button>
              <el-button :icon="Upload" @click="openImport">导入 CSV</el-button>
            </el-empty>
          </template>

          <el-table-column label="座位编号" min-width="140">
            <template #default="{ row }">
              <span class="seatno">{{ row.seatNo }}</span>
            </template>
          </el-table-column>

          <el-table-column label="行" width="80" align="center">
            <template #default="{ row }">
              <span class="ap-mono">{{ row.row }}</span>
            </template>
          </el-table-column>

          <el-table-column label="列" width="80" align="center">
            <template #default="{ row }">
              <span class="ap-mono">{{ row.col }}</span>
            </template>
          </el-table-column>

          <el-table-column label="标识" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" :class="tagClass(landmarkTag(row.landmark), { dot: false, flat: true })">
                {{ landmarkLabel(row.landmark) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="坐标" min-width="120">
            <template #default="{ row }">
              <span class="ap-muted">R{{ row.row }} · C{{ row.col }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="id" label="座位 ID" width="96">
            <template #default="{ row }">
              <span class="ap-mono">#{{ row.id }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="130" align="center" fixed="right">
            <template #default="{ row }">
              <div class="ap-actions">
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

        <footer class="ap-table__foot">
          <span class="ap-table__total">
            共 {{ stats.total }} 个座位
            <template v-if="seats.length > 400">（超过 400 个，已关闭布局预览）</template>
          </span>
          <span class="ap-muted">编号在自习室内唯一，历史预约不受编辑影响</span>
        </footer>
      </template>
    </div>

    <!-- 批量生成 -->
    <el-dialog
      append-to-body
      v-model="genVisible"
      title="批量生成座位"
      width="560px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="genFormRef" :model="genForm" :rules="genRules" label-width="96px">
        <el-form-item label="行数" prop="rows">
          <el-input-number v-model="genForm.rows" :min="1" :max="200" controls-position="right" />
          <span class="inline-tip">1–200</span>
        </el-form-item>

        <el-form-item label="列数" prop="cols">
          <el-input-number v-model="genForm.cols" :min="1" :max="200" controls-position="right" />
          <span class="inline-tip">1–200</span>
        </el-form-item>

        <el-form-item label="编号前缀">
          <el-input v-model="genForm.prefix" maxlength="4" placeholder="选填，例如 A" class="ap-full" />
          <p class="ap-tip">编号按「从左到右、从上到下」递增，自动补零（40 个 → A01，100 个 → A001）。</p>
        </el-form-item>

        <el-form-item label="跳过序号">
          <el-input v-model="genForm.skip" placeholder="选填，例如 1,3,5（用于过道 / 柱子）" class="ap-full" />
        </el-form-item>

        <el-form-item label="讲台区序号">
          <el-input v-model="genForm.lecture" placeholder="选填，例如 1,2" class="ap-full" />
        </el-form-item>

        <el-form-item label="入口区序号">
          <el-input v-model="genForm.entrance" placeholder="选填，例如 40" class="ap-full" />
        </el-form-item>

        <div class="gen-preview">
          预计生成 <strong>{{ genPreview.count }}</strong> 个座位
          <span class="gen-preview__range">{{ genPreview.sample }}</span>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="genVisible = false">取消</el-button>
        <el-button type="primary" :loading="generating" :disabled="generating" @click="submitGenerate">
          开始生成
        </el-button>
      </template>
    </el-dialog>

    <!-- CSV 导入 -->
    <el-dialog
      append-to-body
      v-model="importVisible"
      title="导入座位 CSV"
      width="560px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <ol class="steps">
        <li>
          <div class="steps__text">
            <strong>下载模板</strong>
            <span>四列：seatNo / row / col / landmark（0 普通、1 讲台、2 入口）</span>
          </div>
          <el-button :icon="Download" @click="downloadTemplate">下载模板</el-button>
        </li>
        <li>
          <div class="steps__text">
            <strong>上传填写好的 CSV</strong>
            <span>支持 UTF-8 与 Excel 导出的 GBK；单次最多 5000 行，同编号已存在时计为失败</span>
          </div>
        </li>
      </ol>

      <el-upload
        drag
        class="importer"
        accept=".csv"
        :show-file-list="false"
        :disabled="importing"
        :before-upload="beforeImport"
        :http-request="doImport"
      >
        <el-icon class="importer__icon"><Upload /></el-icon>
        <p class="importer__text">
          {{ importing ? '正在导入…' : '拖拽 CSV 到此处，或点击选择文件' }}
        </p>
      </el-upload>

      <div v-if="importResult" class="import-result">
        <span class="import-result__ok">成功 {{ importResult.imported }} 条</span>
        <span class="import-result__fail">失败 {{ importResult.failed }} 条</span>
        <span class="ap-muted">失败行通常是编号重复或行列超出 200</span>
      </div>

      <template #footer>
        <el-button type="primary" @click="importVisible = false">完成</el-button>
      </template>
    </el-dialog>

    <!-- 编辑座位 -->
    <el-dialog
      append-to-body
      v-model="editVisible"
      title="编辑座位"
      width="480px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="88px">
        <el-form-item label="座位编号" prop="seatNo">
          <el-input v-model="editForm.seatNo" maxlength="20" placeholder="例如 A01" />
        </el-form-item>

        <el-form-item label="行 / 列">
          <div class="rowcol">
            <el-form-item prop="row" class="rowcol__item">
              <el-input-number v-model="editForm.row" :min="1" :max="200" controls-position="right" />
            </el-form-item>
            <span class="rowcol__sep">/</span>
            <el-form-item prop="col" class="rowcol__item">
              <el-input-number v-model="editForm.col" :min="1" :max="200" controls-position="right" />
            </el-form-item>
          </div>
        </el-form-item>

        <el-form-item label="标识">
          <el-radio-group v-model="editForm.landmark">
            <el-radio v-for="item in landmarkOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-radio>
          </el-radio-group>
        </el-form-item>

        <p class="ap-tip">
          座位 ID #{{ editForm.id }} 不可变；改动编号或坐标不会影响已有预约记录。
        </p>
      </el-form>

      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSubmitting" :disabled="editSubmitting" @click="submitEdit">
          保存
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.seats {
  min-width: 0;
}

.back {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  margin-bottom: 8px;
  padding: 0;
  font-size: 14px;
  color: var(--text-muted);
  background: none;
  border: none;
  cursor: pointer;
  transition: color var(--duration-fast) ease;
}

.back:hover {
  color: var(--color-primary);
}

/* ---------------- 指标条 ---------------- */
.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  padding: 8px 0;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.stats__item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px 24px;
  border-right: 1px solid #f1f3f6;
}

.stats__item:last-child {
  border-right: none;
}

.stats__item span {
  font-size: 12px;
  color: var(--text-muted);
}

.stats__item strong {
  font-family: var(--font-mono);
  font-size: var(--font-size-xl);
  font-weight: 600;
  line-height: 1.2;
  color: var(--text-main);
}

.stats__pair {
  font-size: var(--font-size-lg) !important;
}

.stats__pair em {
  font-family: var(--font-sans);
  font-size: 12px;
  font-style: normal;
  color: var(--text-muted);
}

/* ---------------- 布局预览 ---------------- */
.preview {
  padding: 20px 24px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.preview__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.preview__head h2 {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.legend {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  color: var(--text-muted);
}

.legend__dot {
  width: 8px;
  height: 8px;
  margin-left: 8px;
  border-radius: 2px;
}

.legend__dot--0 {
  background-color: #e8eef7;
  border: 1px solid #cbd5e1;
}

.legend__dot--1 {
  background-color: #fde8c8;
  border: 1px solid #f0b775;
}

.legend__dot--2 {
  background-color: #cdeee1;
  border: 1px solid #7fd0ae;
}

.preview__scroll {
  padding-bottom: 4px;
  overflow-x: auto;
}

.grid {
  display: grid;
  gap: 6px;
  width: max-content;
}

.cell {
  display: grid;
  overflow: hidden;
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-secondary);
  white-space: nowrap;
  background-color: #f4f7fb;
  border: 1px solid #dbe4f0;
  border-radius: 4px;
  place-items: center;
  transition: transform var(--duration-fast) var(--ease-out), box-shadow var(--duration-fast) ease;
}

.cell:hover {
  z-index: 1;
  box-shadow: var(--shadow-card-hover);
  transform: translateY(-1px);
}

.cell--1 {
  color: #9a5b00;
  background-color: #fff4e5;
  border-color: #f5cf9b;
}

.cell--2 {
  color: #0f7a5a;
  background-color: #e9faf3;
  border-color: #a9e3cc;
}

/* ---------------- 表格 ---------------- */
/* 与预约页的座位号同一套色：同一条数据在两页必须长得一样，
   否则运营在两边核对时会怀疑是不是不同字段 */
.seatno {
  display: inline-block;
  padding: 0 7px;
  font-family: var(--font-mono);
  font-size: var(--font-size-caption);
  font-weight: 600;
  line-height: 20px;
  color: var(--tag-info-fg);
  background-color: var(--tag-info-bg);
  border-radius: 4px;
}

/* ---------------- 弹窗 ---------------- */
.inline-tip {
  margin-left: 10px;
  font-size: 12px;
  color: #9ca3af;
}

.gen-preview {
  margin-top: 4px;
  padding: 10px 14px;
  font-size: 14px;
  color: var(--text-secondary);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-sm);
}

.gen-preview strong {
  font-family: var(--font-mono);
  font-size: 16px;
  color: var(--color-primary-deep);
}

.gen-preview__range {
  margin-left: 10px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #6b8cbe;
}

.steps {
  margin: 0 0 14px;
  padding: 0;
  list-style: none;
}

.steps li {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid #f1f3f6;
}

.steps li:last-child {
  border-bottom: none;
}

.steps__text {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.steps__text strong {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.steps__text span {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}

.importer :deep(.el-upload-dragger) {
  padding: 22px 16px;
  background-color: #fafbfc;
  border-color: var(--color-border-strong);
  border-radius: var(--radius);
}

.importer :deep(.el-upload-dragger:hover) {
  border-color: var(--color-primary);
}

.importer__icon {
  font-size: 26px;
  color: #9db4d4;
}

.importer__text {
  margin-top: 8px;
  font-size: 14px;
  color: var(--text-muted);
}

.import-result {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: baseline;
  margin-top: 12px;
  padding: 10px 14px;
  background-color: #f7f9fc;
  border-radius: var(--radius-sm);
}

.import-result__ok {
  font-family: var(--font-mono);
  font-size: 14px;
  font-weight: 600;
  color: var(--color-success);
}

.import-result__fail {
  font-family: var(--font-mono);
  font-size: 14px;
  font-weight: 600;
  color: var(--color-danger);
}

.rowcol {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
}

.rowcol__item {
  margin-bottom: 0;
}

.rowcol__sep {
  color: #c0c6d0;
}

@media (max-width: 1180px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .stats__item:nth-child(2) {
    border-right: none;
  }

  .stats__item:nth-child(-n + 2) {
    border-bottom: 1px solid #f1f3f6;
  }
}

/* 卡片悬浮：与全局一致的 300ms 阴影过渡 */
.stats,
.preview {
  transition: box-shadow 300ms var(--ease-out);
}

.stats:hover,
.preview:hover {
  box-shadow: var(--shadow-card-hover);
}
</style>
