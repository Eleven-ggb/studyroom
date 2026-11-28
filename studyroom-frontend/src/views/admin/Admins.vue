<script setup>
/**
 * 管理员管理
 *
 * B05 GET  /admin/admins        分页列表
 * B06 POST /admin/admins        新增（新账号 pwdChangeRequired=1）
 * B07 PUT  /admin/admins/{id}   改姓名 / 启停
 *
 * 无删除接口：停用替代删除，保留审计关联。
 * 停用当前登录账号会返回 1007，前端先禁用按钮、后端再兜一层。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

import { createAdmin, getAdmins, updateAdmin } from '@/api/admin/admins'
import { usePagedList } from '@/composables/usePagedList'
import { useAdminStore } from '@/stores/admin'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const adminStore = useAdminStore()

const { rows, total, loading, page, pageSize, load, onPageChange, onSizeChange } = usePagedList({
  fetcher: getAdmins,
})

const currentId = computed(() => adminStore.adminInfo?.id)

/* ==========================================================================
   新增 / 编辑
   ========================================================================== */

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref(null)

const form = reactive({ id: null, username: '', password: '', name: '' })

const rules = {
  username: [
    { required: true, message: '请输入登录用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '用户名长度为 3–20 个字符', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '仅支持字母、数字与下划线', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度为 6–20 个字符', trigger: 'blur' },
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, { id: null, username: '', password: '', name: '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, { id: row.id, username: row.username, password: '', name: row.name || '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

/**
 * 提交：新增后提示首登强制改密；1008 用户名重复
 * @returns {Promise<void>}
 */
async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || submitting.value) return

  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createAdmin(
        {
          username: form.username.trim(),
          password: form.password,
          name: form.name.trim(),
        },
        { silent: true },
      )
      ElMessage.success('管理员已创建，首次登录需修改初始密码')
      page.value = 1
    } else {
      await updateAdmin(form.id, { name: form.name.trim() }, { silent: true })
      ElMessage.success('管理员信息已更新')
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    const code = bizCodeOf(error)
    if (code === 1008) ElMessage.warning('该用户名已被占用，请换一个')
    else ElMessage.error(error?.bizMessage || '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ==========================================================================
   启用 / 停用
   ========================================================================== */

const togglingId = ref(null)

/**
 * @param {object} row
 * @returns {Promise<void>}
 */
async function toggleStatus(row) {
  const nextStatus = row.adminStatus === 1 ? 0 : 1
  const isSelf = row.id === currentId.value

  // 前端先拦一层，避免用户白点一次才看到 1007
  if (isSelf && nextStatus === 0) {
    ElMessageBox.alert('当前登录账号不能被停用，请使用其他管理员账号执行该操作。', '不能停用当前账号', {
      type: 'warning',
      confirmButtonText: '知道了',
    })
    return
  }

  if (nextStatus === 0) {
    try {
      await ElMessageBox.confirm(
        `停用后「${row.name || row.username}」将立即无法登录，已签发的令牌同时失效。确定继续？`,
        '停用管理员',
        {
          type: 'warning',
          confirmButtonText: '确认停用',
          cancelButtonText: '取消',
          confirmButtonClass: 'el-button--danger',
          closeOnClickModal: false,
        },
      )
    } catch {
      return
    }
  }

  togglingId.value = row.id
  try {
    await updateAdmin(row.id, { adminStatus: nextStatus }, { silent: true })
    ElMessage.success(nextStatus === 1 ? '已启用该管理员' : '已停用该管理员')
    await load()
  } catch (error) {
    const code = bizCodeOf(error)
    if (code === 1007) {
      ElMessageBox.alert('当前登录账号不能被停用，请使用其他管理员账号执行该操作。', '不能停用当前账号', {
        type: 'warning',
        confirmButtonText: '知道了',
      })
    } else {
      ElMessage.error(error?.bizMessage || '操作失败，请稍后重试')
    }
  } finally {
    togglingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">管理员管理</h1>
        <p class="ap__desc">新增账号默认强制首登改密；停用即回收登录权限，不提供物理删除</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增管理员</el-button>
    </header>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无管理员账号" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="70" />

        <el-table-column label="账号" min-width="200">
          <template #default="{ row }">
            <div class="ap-cell">
              <span class="ap-thumb">{{ (row.name || row.username || '?').slice(0, 1) }}</span>
              <div class="ap-cell__text">
                <div class="ap-cell__name">
                  {{ row.name || '未命名' }}
                  <span v-if="row.id === currentId" class="selfmark">当前账号</span>
                </div>
                <p class="ap-cell__sub">@{{ row.username }}</p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.adminStatus === 1 ? 'success' : 'info'" size="small" effect="light">
              {{ row.adminStatus === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="密码状态" width="130" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.pwdChangeRequired === 1" type="warning" size="small" effect="plain">
              待首次改密
            </el-tag>
            <span v-else class="ap-muted">已设置</span>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" width="170">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="160" align="center" fixed="right">
          <template #default="{ row }">
            <div class="ap-actions">
              <el-button type="primary" link size="small" @click="openEdit(row)">编辑</el-button>
              <el-button
                :type="row.adminStatus === 1 ? 'danger' : 'success'"
                link
                size="small"
                :loading="togglingId === row.id"
                :disabled="row.id === currentId && row.adminStatus === 1"
                @click="toggleStatus(row)"
              >
                {{ row.adminStatus === 1 ? '停用' : '启用' }}
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <footer class="ap-table__foot">
        <span class="ap-table__total">共 {{ total }} 位管理员</span>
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

    <el-dialog
      append-to-body
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增管理员' : '编辑管理员'"
      width="460px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px" @submit.prevent="submit">
        <el-form-item v-if="dialogMode === 'create'" label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="登录账号，字母 / 数字 / 下划线" maxlength="20" />
        </el-form-item>

        <el-form-item v-if="dialogMode === 'create'" label="初始密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="6–20 个字符"
            maxlength="20"
          />
        </el-form-item>

        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" placeholder="用于后台展示与审计记录" maxlength="20" />
        </el-form-item>
      </el-form>

      <p v-if="dialogMode === 'create'" class="ap-tip">
        新账号首次登录会被强制跳转到修改密码页，改密后才能进入控制台。
      </p>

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
.ap-cell__name {
  display: flex;
  gap: 6px;
  align-items: center;
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.selfmark {
  padding: 0 6px;
  font-size: 10px;
  font-weight: 500;
  line-height: 17px;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-pill);
}
</style>
