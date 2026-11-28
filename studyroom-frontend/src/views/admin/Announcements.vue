<script setup>
/**
 * 公告管理（B38~B42）
 *
 * 新建即草稿（publishStatus=0），只有「发布」后才对 C 端可见；
 * 发布接口写 publishTime 并记审计 publishContent。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'

import {
  createAnnouncement,
  deleteAnnouncement,
  getAnnouncements,
  publishAnnouncement,
  updateAnnouncement,
} from '@/api/admin/announcements'
import { usePagedList } from '@/composables/usePagedList'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const filters = reactive({ title: '', publishStatus: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange, afterDelete } =
  usePagedList({
    fetcher: getAnnouncements,
    sort: 'createTime',
    params: () => {
      const params = {}
      const title = filters.title.trim()
      if (title) params.title = title
      if (filters.publishStatus !== '') params.publishStatus = filters.publishStatus
      return params
    },
  })

function reset() {
  filters.title = ''
  filters.publishStatus = ''
  search()
}

/* ==========================================================================
   新增 / 编辑
   ========================================================================== */

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref(null)
const form = reactive({ id: null, title: '', content: '' })

const rules = {
  title: [
    { required: true, message: '请输入公告标题', trigger: 'blur' },
    { max: 100, message: '标题不超过 100 个字符', trigger: 'blur' },
  ],
  content: [{ required: true, message: '请输入公告正文', trigger: 'blur' }],
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, { id: null, title: '', content: '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, { id: row.id, title: row.title || '', content: row.content || '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

/**
 * @returns {Promise<void>}
 */
async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || submitting.value) return

  submitting.value = true
  try {
    const payload = { title: form.title.trim(), content: form.content.trim() }
    if (dialogMode.value === 'create') {
      await createAnnouncement(payload)
      ElMessage.success('公告已保存为草稿，发布后 C 端可见')
      page.value = 1
    } else {
      await updateAnnouncement(form.id, payload)
      ElMessage.success('公告已更新')
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(error?.bizMessage || '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ==========================================================================
   发布 / 删除
   ========================================================================== */

const publishingId = ref(null)
const deletingId = ref(null)

/**
 * @param {object} row
 * @returns {Promise<void>}
 */
async function publish(row) {
  try {
    await ElMessageBox.confirm(
      `发布后「${row.title}」会立即出现在 C 端公告栏，且无法撤回为草稿。确定发布？`,
      '发布公告',
      { type: 'info', confirmButtonText: '确认发布', cancelButtonText: '再检查一下' },
    )
  } catch {
    return
  }

  publishingId.value = row.id
  try {
    await publishAnnouncement(row.id, { silent: true })
    ElMessage.success('公告已发布')
    await load()
  } catch (error) {
    ElMessage.error(error?.bizMessage || '发布失败，请稍后重试')
  } finally {
    publishingId.value = null
  }
}

/**
 * @param {object} row
 * @returns {Promise<void>}
 */
async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `将永久删除公告「${row.title}」，物理删除后不可恢复。确定继续？`,
      '删除公告',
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
    await deleteAnnouncement(row.id, { silent: true })
    ElMessage.success('公告已删除')
    await afterDelete(1)
  } catch (error) {
    if (bizCodeOf(error) === 0) ElMessage.error('公告不存在或已被删除')
    else ElMessage.error(error?.bizMessage || '删除失败，请稍后重试')
  } finally {
    deletingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">公告管理</h1>
        <p class="ap__desc">新建即为草稿；发布后 C 端公告栏立即可见</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新建公告</el-button>
    </header>

    <div class="ap-filter">
      <el-input
        v-model="filters.title"
        class="ap-filter__input"
        placeholder="搜索公告标题"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select
        v-model="filters.publishStatus"
        class="ap-filter__select"
        placeholder="全部状态"
        clearable
        @change="search"
      >
        <el-option label="草稿" :value="0" />
        <el-option label="已发布" :value="1" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无公告，点击右上角新建" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="70" />

        <el-table-column label="公告" min-width="360">
          <template #default="{ row }">
            <div class="notecell">
              <p class="notecell__title" :title="row.title">{{ row.title }}</p>
              <p class="notecell__text" :title="row.content">{{ row.content }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.publishStatus === 1 ? 'success' : 'info'" size="small" effect="light">
              {{ row.publishStatus === 1 ? '已发布' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">
            <span v-if="row.publishTime" class="ap-mono">{{ dateTimeFormat(row.publishTime) }}</span>
            <span v-else class="ap-muted">未发布</span>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="170" align="center" fixed="right">
          <template #default="{ row }">
            <div class="ap-actions">
              <el-button type="primary" link size="small" @click="openEdit(row)">编辑</el-button>
              <el-button
                v-if="row.publishStatus !== 1"
                type="success"
                link
                size="small"
                :loading="publishingId === row.id"
                @click="publish(row)"
              >
                发布
              </el-button>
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
        <span class="ap-table__total">共 {{ total }} 条公告</span>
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
      :title="dialogMode === 'create' ? '新建公告（草稿）' : '编辑公告'"
      width="620px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="64px" @submit.prevent="submit">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" placeholder="例如：闭馆检修通知" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="正文" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="8"
            maxlength="2000"
            show-word-limit
            placeholder="写清时间、范围与对用户的影响"
          />
        </el-form-item>
      </el-form>

      <p class="ap-tip">保存后为草稿状态，需在列表中点击「发布」才会推送到 C 端。</p>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">
          {{ dialogMode === 'create' ? '保存草稿' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.notecell {
  min-width: 0;
}

.notecell__title {
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.notecell__text {
  display: -webkit-box;
  margin-top: 3px;
  overflow: hidden;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}
</style>
