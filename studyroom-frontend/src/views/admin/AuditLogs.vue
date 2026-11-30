<script setup>
/**
 * 审计日志（B08）
 *
 * 只读列表：按动作枚举与操作人筛选。
 * 后端已把动作转成中文 actionName，target 是 JSON 字符串 {type,id,name}，这里解析成可读标签。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'

import { getAdmins } from '@/api/admin/admins'
import { getAuditLogs } from '@/api/admin/auditLogs'
import { usePagedList } from '@/composables/usePagedList'
import { targetTagClass } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

/** 动作枚举（接口文档附录 C） */
const ACTIONS = [
  { value: 'login', label: '管理员登录' },
  { value: 'changePassword', label: '修改密码' },
  { value: 'forceCancelReservation', label: '强制取消预约' },
  { value: 'banUser', label: '封禁用户' },
  { value: 'unbanUser', label: '解封用户' },
  { value: 'createAdmin', label: '新增管理员' },
  { value: 'updateAdmin', label: '修改 / 启停管理员' },
  { value: 'createRoom', label: '新增自习室' },
  { value: 'updateRoom', label: '修改自习室' },
  { value: 'deleteRoom', label: '删除自习室' },
  { value: 'generateSeats', label: '生成座位' },
  { value: 'updateSeat', label: '编辑座位' },
  { value: 'deleteSeat', label: '删除座位' },
  { value: 'createCategory', label: '新增分类' },
  { value: 'updateCategory', label: '修改分类' },
  { value: 'deleteCategory', label: '删除分类' },
  { value: 'publishContent', label: '发布内容' },
  { value: 'deleteContent', label: '删除内容' },
  { value: 'handleFeedback', label: '处理反馈' },
]

/** target.type -> 中文 */
const TARGET_TYPES = {
  room: '自习室',
  seat: '座位',
  post: '帖子',
  comment: '评论',
  banner: '轮播图',
  news: '资讯',
  announcement: '公告',
  category: '分类',
  admin: '管理员',
  user: '用户',
  feedback: '反馈',
  reservation: '预约',
}

const filters = reactive({ action: '', adminId: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange } =
  usePagedList({
    fetcher: getAuditLogs,
    params: () => {
      const params = {}
      if (filters.action) params.action = filters.action
      if (filters.adminId !== '') params.adminId = filters.adminId
      return params
    },
  })

const admins = ref([])

async function loadAdmins() {
  try {
    const data = await getAdmins({ page: 1, pageSize: 100, sort: 'createTime', order: 'asc' })
    admins.value = Array.isArray(data?.rows) ? data.rows : []
  } catch {
    ElMessage.warning('操作人列表加载失败，仍可按动作筛选')
  }
}

function reset() {
  filters.action = ''
  filters.adminId = ''
  search()
}

/**
 * 解析 target JSON，失败时原样返回，避免一条脏数据打断整页渲染
 * @param {string|null} raw
 * @returns {{ type:string, id:any, name:string } | null}
 */
function parseTarget(raw) {
  if (!raw) return null
  try {
    const data = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (!data || typeof data !== 'object') return null
    return {
      // key 保留原始英文，用来查马卡龙槽位；type 只负责展示
      key: data.type || '',
      type: TARGET_TYPES[data.type] || data.type || '对象',
      id: data.id,
      name: data.name || '',
    }
  } catch {
    return null
  }
}

/** 预先解析 target，避免模板里对同一行反复 JSON.parse */
const viewRows = computed(() =>
  rows.value.map((row) => ({ ...row, targetInfo: parseTarget(row.target) })),
)

onMounted(() => {
  load()
  loadAdmins()
})
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">审计日志</h1>
      </div>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
    </header>

    <div class="ap-filter">
      <el-select
        v-model="filters.action"
        class="ap-filter__select ap-filter__select--wide"
        placeholder="全部动作"
        clearable
        filterable
        @change="search"
      >
        <el-option v-for="item in ACTIONS" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>

      <el-select
        v-model="filters.adminId"
        class="ap-filter__select"
        placeholder="全部操作人"
        clearable
        @change="search"
      >
        <el-option
          v-for="item in admins"
          :key="item.id"
          :label="`${item.name || item.username}（#${item.id}）`"
          :value="item.id"
        />
      </el-select>

      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="viewRows" row-key="id">
        <template #empty>
          <el-empty description="暂无审计记录" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="80" />

        <el-table-column label="操作时间" width="170">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作人" width="180">
          <template #default="{ row }">
            <div class="admincell">
              <span class="admincell__name">{{ row.adminName || `管理员 #${row.adminId}` }}</span>
              <!-- <span class="ap-cell__sub">#{{ row.adminId }}</span> -->
            </div>
          </template>
        </el-table-column>

        <el-table-column label="动作" width="180">
          <template #default="{ row }">
            <div class="actioncell">
              <span class="actioncell__name">{{ row.actionName || row.action }}</span>
              <span class="actioncell__code">{{ row.action }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="操作对象" min-width="240">
          <template #default="{ row }">
            <span v-if="row.targetInfo" class="ap-target" :title="row.target || ''">
              <el-tag size="small" :class="targetTagClass(row.targetInfo.key)">
                {{ row.targetInfo.type }}
              </el-tag>
              <span class="ap-target__name">{{ row.targetInfo.name || `#${row.targetInfo.id ?? ''}` }}</span>
            </span>
            <span v-else class="ap-muted">{{ row.target || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="IP" width="140">
          <template #default="{ row }">
            <span class="ap-mono">{{ row.ip || '—' }}</span>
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
.ap-filter__select--wide {
  width: 200px;
}

.admincell {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.admincell__name {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-main);
}

.actioncell {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.actioncell__name {
  font-size: 14px;
  color: var(--text-main);
}

.actioncell__code {
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}
</style>
