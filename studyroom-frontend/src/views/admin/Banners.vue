<script setup>
/**
 * 轮播图管理（B34~B37）
 *
 * imageUrl 走 C31 上传（FileUpload），排序决定 C 端展示顺序（升序）。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

import { createBanner, deleteBanner, getBanners, updateBanner } from '@/api/admin/banners'
import FileUpload from '@/components/FileUpload.vue'
import { usePagedList } from '@/composables/usePagedList'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const { rows, total, loading, page, pageSize, load, onPageChange, onSizeChange, afterDelete } =
  usePagedList({
    fetcher: getBanners,
    sort: 'sort',
    order: 'asc',
  })

/* ==========================================================================
   新增 / 编辑
   ========================================================================== */

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref(null)
const form = reactive({ id: null, imageUrl: '', linkUrl: '', sort: 1 })

const rules = {
  imageUrl: [{ required: true, message: '请上传轮播图片', trigger: 'change' }],
  sort: [{ required: true, message: '请填写排序值', trigger: 'blur' }],
}

function openCreate() {
  dialogMode.value = 'create'
  // 默认接在当前最大值之后，避免与已有排序撞号
  const maxSort = rows.value.reduce((max, row) => Math.max(max, Number(row.sort) || 0), 0)
  Object.assign(form, { id: null, imageUrl: '', linkUrl: '', sort: maxSort + 1 })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, {
    id: row.id,
    imageUrl: row.imageUrl || '',
    linkUrl: row.linkUrl || '',
    sort: row.sort ?? 1,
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

  const payload = {
    imageUrl: form.imageUrl,
    linkUrl: form.linkUrl.trim(),
    sort: Number(form.sort),
  }

  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createBanner(payload)
      ElMessage.success('轮播图已新增')
      page.value = 1
    } else {
      await updateBanner(form.id, payload)
      ElMessage.success('轮播图已更新')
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
   删除
   ========================================================================== */

const deletingId = ref(null)

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `删除后该图片会立即从 C 端首页轮播中移除，且不可恢复。确定继续？`,
      '删除轮播图',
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
    await deleteBanner(row.id, { silent: true })
    ElMessage.success('轮播图已删除')
    await afterDelete(1)
  } catch (error) {
    if (bizCodeOf(error) === 0) ElMessage.error('轮播图不存在或已被删除')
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
        <h1 class="ap__title">轮播图管理</h1>
        <p class="ap__desc">C 端首页轮播位，按排序值升序展示；建议尺寸 1200×420</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增轮播图</el-button>
    </header>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无轮播图，点击右上角新增" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="70" />

        <el-table-column label="预览" width="150">
          <template #default="{ row }">
            <span
              class="banner-thumb"
              :style="{ backgroundImage: `url(${row.imageUrl})` }"
              :title="row.imageUrl"
            />
          </template>
        </el-table-column>

        <el-table-column label="图片地址" min-width="260">
          <template #default="{ row }">
            <span class="url" :title="row.imageUrl">{{ row.imageUrl }}</span>
          </template>
        </el-table-column>

        <el-table-column label="跳转链接" min-width="200">
          <template #default="{ row }">
            <a
              v-if="row.linkUrl"
              class="link"
              :href="row.linkUrl"
              target="_blank"
              rel="noopener noreferrer"
              :title="row.linkUrl"
            >
              {{ row.linkUrl }}
            </a>
            <span v-else class="ap-muted">无跳转</span>
          </template>
        </el-table-column>

        <el-table-column label="排序" width="80" align="center">
          <template #default="{ row }">
            <span class="ap-mono">{{ row.sort ?? 0 }}</span>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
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
        <span class="ap-table__total">共 {{ total }} 张轮播图</span>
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
      :title="dialogMode === 'create' ? '新增轮播图' : '编辑轮播图'"
      width="560px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px" @submit.prevent="submit">
        <el-form-item label="图片" prop="imageUrl">
          <FileUpload v-model="form.imageUrl" :limit="1" tip="JPG/PNG，≤5MB；建议 1200×420 横图" />
        </el-form-item>

        <el-form-item label="跳转链接">
          <el-input v-model="form.linkUrl" placeholder="选填，例如 https://example.com/act" maxlength="200" />
        </el-form-item>

        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="999" :step="1" controls-position="right" />
          <span class="sorttip">数值越小越靠前</span>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.banner-thumb {
  display: block;
  width: 112px;
  height: 56px;
  background-color: #f1f5f9;
  background-position: center;
  background-size: cover;
  border: 1px solid var(--border-color);
  border-radius: 6px;
}

.url {
  display: block;
  overflow: hidden;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.link {
  display: block;
  overflow: hidden;
  font-size: 12px;
  color: var(--color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sorttip {
  margin-left: 10px;
  font-size: 12px;
  color: var(--text-muted);
}
</style>
