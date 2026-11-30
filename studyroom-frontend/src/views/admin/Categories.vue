<script setup>
/**
 * 分类管理（自习室分类 + 帖子分类）
 *
 * B09~B12 自习室分类：列表 / 新增 / 修改 / 删除
 * B13~B16 帖子分类：同上
 *
 * 两个分类共用 CategoryVO，name 全表唯一：
 *   4007 名称已存在；4003 自习室分类下仍有自习室；4006 帖子分类下仍有内容。
 * 字典是全量非分页接口，因此这里没有分页器。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

import {
  createPostCategory,
  createRoomCategory,
  deletePostCategory,
  deleteRoomCategory,
  getPostCategories,
  getRoomCategories,
  updatePostCategory,
  updateRoomCategory,
} from '@/api/admin/categories'
import { categoryTint } from '@/utils/tag'
import { useSystemStore } from '@/stores/system'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const systemStore = useSystemStore()

const activeTab = ref('room')
const rows = ref([])
const loading = ref(false)

const isRoom = computed(() => activeTab.value === 'room')
const tabLabel = computed(() => (isRoom.value ? '自习室分类' : '帖子分类'))

/* ==========================================================================
   列表
   ========================================================================== */

/** B09 / B13（返回全量数组） */
async function loadCategories() {
  loading.value = true
  try {
    const data = isRoom.value ? await getRoomCategories() : await getPostCategories()
    rows.value = Array.isArray(data) ? data : []
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  loadCategories()
}

/** 分类变更后同步 system store，避免自习室 / 发帖页还拿着旧字典 */
function refreshDictionary() {
  if (isRoom.value) systemStore.fetchRoomCategories(true)
  else systemStore.fetchPostCategories(true)
}

/* ==========================================================================
   新增 / 编辑
   ========================================================================== */

const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref(null)
const form = reactive({ id: null, name: '' })

const rules = {
  name: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    { max: 20, message: '名称不超过 20 个字符', trigger: 'blur' },
  ],
}

function openCreate() {
  dialogMode.value = 'create'
  Object.assign(form, { id: null, name: '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  Object.assign(form, { id: row.id, name: row.name || '' })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

/**
 * 提交：4007 用固定文案，避免后端 msg 与页面提示重复
 * @returns {Promise<void>}
 */
async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || submitting.value) return

  const payload = { name: form.name.trim() }
  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      if (isRoom.value) await createRoomCategory(payload, { silent: true })
      else await createPostCategory(payload, { silent: true })
      ElMessage.success(`已新增${tabLabel.value}`)
    } else {
      if (isRoom.value) await updateRoomCategory(form.id, payload, { silent: true })
      else await updatePostCategory(form.id, payload, { silent: true })
      ElMessage.success('分类已更新')
    }
    dialogVisible.value = false
    await loadCategories()
    refreshDictionary()
  } catch (error) {
    const code = bizCodeOf(error)
    if (code === 4007) ElMessage.warning('该分类名称已存在，请换一个')
    else ElMessage.error(error?.bizMessage || '保存失败，请稍后重试')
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
      `确定删除${tabLabel.value}「${row.name}」？分类下仍有资源时后端会拒绝删除。`,
      '删除分类',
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
    if (isRoom.value) await deleteRoomCategory(row.id, { silent: true })
    else await deletePostCategory(row.id, { silent: true })
    ElMessage.success('分类已删除')
    await loadCategories()
    refreshDictionary()
  } catch (error) {
    const code = bizCodeOf(error)
    if (code === 4003) ElMessage.warning('该分类下仍有自习室，请先移除或调整自习室分类')
    else if (code === 4006) ElMessage.warning('该分类下仍有帖子，请先处理相关内容')
    else ElMessage.error(error?.bizMessage || '删除失败，请稍后重试')
  } finally {
    deletingId.value = null
  }
}

onMounted(loadCategories)
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">分类管理</h1>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增{{ tabLabel }}</el-button>
    </header>

    <div class="ap-tabs">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane label="自习室分类" name="room" />
        <el-tab-pane label="帖子分类" name="post" />
      </el-tabs>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty :description="`还没有${tabLabel}，点击右上角新增`" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="76" />

        <el-table-column label="分类名称" min-width="220">
          <template #default="{ row }">
            <div class="ap-cell">
              <span
                class="catmark"
                :class="categoryTint(row.name)"
                aria-hidden="true"
              >
                {{ (row.name || '?').slice(0, 1) }}
              </span>
              <span class="ap-strong">{{ row.name }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" min-width="170">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="140" align="center" fixed="right">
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
        <span class="ap-table__total">共 {{ rows.length }} 个{{ tabLabel }}</span>
      </footer>
    </div>

    <el-dialog
      append-to-body
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? `新增${tabLabel}` : `编辑${tabLabel}`"
      width="420px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px" @submit.prevent="submit">
        <el-form-item label="名称" prop="name">
          <el-input
            v-model="form.name"
            placeholder="例如：静音区 / 经验分享"
            maxlength="20"
            show-word-limit
            @keyup.enter="submit"
          />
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
.catmark {
  display: grid;
  flex-shrink: 0;
  width: 26px;
  height: 26px;
  font-size: 14px;
  font-weight: 600;
  /* 两个 tab 走同一套映射：自习室分类（自习区/研讨区/静音区）也在 CATEGORY_TONE 里，
     未命中的自定义分类退成 neutral 灰 —— 品牌蓝只留给「没有背景色」的最后兜底 */
  color: var(--tag-fg, var(--color-primary));
  background-color: var(--tag-bg, var(--color-primary-soft));
  border-radius: 6px;
  place-items: center;
}
</style>
