<script setup>
/**
 * 资讯管理（B43~B47）
 *
 * 新建即草稿；可上传封面（C31，FileUpload），发布后 C 端资讯列表可见。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'

import {
  createNews,
  deleteNews,
  getNews,
  publishNews,
  updateNews,
} from '@/api/admin/news'
import FileUpload from '@/components/FileUpload.vue'
import { usePagedList } from '@/composables/usePagedList'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const filters = reactive({ title: '', publishStatus: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange, afterDelete } =
  usePagedList({
    fetcher: getNews,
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
const form = reactive({ id: null, title: '', content: '', coverImage: '' })

const rules = {
  title: [
    { required: true, message: '请输入资讯标题', trigger: 'blur' },
    { max: 100, message: '标题不超过 100 个字符', trigger: 'blur' },
  ],
  content: [{ required: true, message: '请输入资讯正文', trigger: 'blur' }],
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, { id: null, title: '', content: '', coverImage: '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    title: row.title || '',
    content: row.content || '',
    coverImage: row.coverImage || '',
  })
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
    const payload = {
      title: form.title.trim(),
      content: form.content.trim(),
      coverImage: form.coverImage || '',
    }
    if (dialogMode.value === 'create') {
      await createNews(payload)
      ElMessage.success('资讯已保存为草稿，发布后 C 端可见')
      page.value = 1
    } else {
      await updateNews(form.id, payload)
      ElMessage.success('资讯已更新')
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

async function publish(row) {
  try {
    await ElMessageBox.confirm(
      `发布后「${row.title}」会立即出现在 C 端资讯列表，且无法撤回为草稿。确定发布？`,
      '发布资讯',
      { type: 'info', confirmButtonText: '确认发布', cancelButtonText: '再检查一下' },
    )
  } catch {
    return
  }

  publishingId.value = row.id
  try {
    await publishNews(row.id, { silent: true })
    ElMessage.success('资讯已发布')
    await load()
  } catch (error) {
    ElMessage.error(error?.bizMessage || '发布失败，请稍后重试')
  } finally {
    publishingId.value = null
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `将永久删除资讯「${row.title}」，物理删除后不可恢复。确定继续？`,
      '删除资讯',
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
    await deleteNews(row.id, { silent: true })
    ElMessage.success('资讯已删除')
    await afterDelete(1)
  } catch (error) {
    if (bizCodeOf(error) === 0) ElMessage.error('资讯不存在或已被删除')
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
        <h1 class="ap__title">资讯管理</h1>
        <p class="ap__desc">面向 C 端的内容运营位；草稿发布后才对外可见</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新建资讯</el-button>
    </header>

    <div class="ap-filter">
      <el-input
        v-model="filters.title"
        class="ap-filter__input"
        placeholder="搜索资讯标题"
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
          <el-empty description="暂无资讯，点击右上角新建" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="70" />

        <el-table-column label="资讯" min-width="360">
          <template #default="{ row }">
            <div class="ap-cell">
              <span
                class="ap-thumb ap-thumb--lg"
                :style="row.coverImage ? { backgroundImage: `url(${row.coverImage})` } : null"
                aria-hidden="true"
              >
                {{ row.coverImage ? '' : 'NEWS' }}
              </span>
              <div class="ap-cell__text">
                <p class="newscell__title" :title="row.title">{{ row.title }}</p>
                <p class="newscell__text" :title="row.content">{{ row.content }}</p>
              </div>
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

        <el-table-column label="浏览" width="84" align="center">
          <template #default="{ row }">
            <span class="ap-mono">{{ row.viewCount ?? 0 }}</span>
          </template>
        </el-table-column>

        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">
            <span v-if="row.publishTime" class="ap-mono">{{ dateTimeFormat(row.publishTime) }}</span>
            <span v-else class="ap-muted">未发布</span>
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
        <span class="ap-table__total">共 {{ total }} 条资讯</span>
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
      :title="dialogMode === 'create' ? '新建资讯（草稿）' : '编辑资讯'"
      width="680px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="70px" @submit.prevent="submit">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" placeholder="例如：期末冲刺开放时间调整" maxlength="100" show-word-limit />
        </el-form-item>

        <el-form-item label="封面">
          <FileUpload v-model="form.coverImage" :limit="1" tip="选填；建议 4:3 横图，JPG/PNG，≤5MB" />
        </el-form-item>

        <el-form-item label="正文" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="8"
            maxlength="5000"
            show-word-limit
            placeholder="资讯正文内容"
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
.newscell__title {
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.newscell__text {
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
