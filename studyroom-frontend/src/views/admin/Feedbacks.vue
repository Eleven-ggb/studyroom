<script setup>
/**
 * 反馈处理（B32 / B33）
 *
 * 未处理反馈可填写回复并置为已处理；已处理记录只读展示官方回复。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { getFeedbacks, handleFeedback } from '@/api/admin/feedbacks'
import { usePagedList } from '@/composables/usePagedList'
import { bizCodeOf } from '@/utils/biz'
import { handleTagClass, tagClass } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

const filters = reactive({ handleStatus: '', type: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange } =
  usePagedList({
    fetcher: getFeedbacks,
    params: () => {
      const params = {}
      if (filters.handleStatus !== '') params.handleStatus = filters.handleStatus
      if (filters.type !== '') params.type = filters.type
      return params
    },
  })

function reset() {
  filters.handleStatus = ''
  filters.type = ''
  search()
}

/* ==========================================================================
   处理弹窗
   ========================================================================== */

const dialogVisible = ref(false)
const current = ref(null)
const reply = ref('')
const submitting = ref(false)
const replyRef = ref(null)

const readOnly = ref(false)

function openHandle(row) {
  current.value = row
  reply.value = row.reply || ''
  readOnly.value = row.handleStatus === 1
  dialogVisible.value = true
}

/**
 * @returns {Promise<void>}
 */
async function submit() {
  if (submitting.value || readOnly.value) return
  const text = reply.value.trim()
  if (!text) {
    ElMessage.warning('请填写回复内容')
    return
  }

  submitting.value = true
  try {
    await handleFeedback(current.value.id, { handleStatus: 1, reply: text }, { silent: true })
    ElMessage.success('反馈已处理，回复会同步给用户')
    dialogVisible.value = false
    await load()
  } catch (error) {
    if (bizCodeOf(error) === 0) ElMessage.error('反馈不存在或已被处理')
    else ElMessage.error(error?.bizMessage || '处理失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">用户反馈</h1>
      </div>
    </header>

    <div class="ap-filter">
      <el-select
        v-model="filters.handleStatus"
        class="ap-filter__select"
        placeholder="全部处理状态"
        clearable
        @change="search"
      >
        <el-option label="未处理" :value="0" />
        <el-option label="已处理" :value="1" />
      </el-select>
      <el-select
        v-model="filters.type"
        class="ap-filter__select"
        placeholder="全部类型"
        clearable
        @change="search"
      >
        <el-option label="系统问题" :value="1" />
        <el-option label="环境建议" :value="2" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无反馈" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="70" />

        <el-table-column label="用户" width="110">
          <template #default="{ row }">
            <span class="ap-mono">#{{ row.userId }}</span>
          </template>
        </el-table-column>

        <el-table-column label="反馈内容" min-width="340">
          <template #default="{ row }">
            <p class="fb-text" :title="row.content">{{ row.content }}</p>
            <p v-if="row.reply" class="fb-reply" :title="row.reply">官方回复：{{ row.reply }}</p>
          </template>
        </el-table-column>

        <el-table-column label="类型" width="110">
          <template #default="{ row }">
            <el-tag size="small" :class="tagClass(row.type === 1 ? 'danger' : 'info', { dot: false, flat: true })">
              {{ row.type === 1 ? '系统问题' : '环境建议' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="联系方式" width="150">
          <template #default="{ row }">
            <span class="ap-mono">{{ row.contact || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :class="handleTagClass(row.handleStatus)">
              {{ row.handleStatus === 1 ? '已处理' : '未处理' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" width="160">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="110" align="center" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link size="small" @click="openHandle(row)">
              {{ row.handleStatus === 1 ? '查看回复' : '处理' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <footer class="ap-table__foot">
        <span class="ap-table__total">共 {{ total }} 条反馈</span>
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
      :title="readOnly ? '反馈详情' : '处理反馈'"
      width="560px"
      :close-on-click-modal="false"
      class="ap-dialog"
    >
      <div v-if="current" class="quote">
        <div class="quote__head">
          <span class="quote__user">用户 #{{ current.userId }}</span>
          <el-tag size="small" :class="tagClass(current.type === 1 ? 'danger' : 'info', { dot: false, flat: true })">
            {{ current.type === 1 ? '系统问题' : '环境建议' }}
          </el-tag>
          <span class="quote__time">{{ dateTimeFormat(current.createTime) }}</span>
        </div>
        <p class="quote__text">{{ current.content }}</p>
        <p v-if="current.contact" class="quote__contact">联系方式：{{ current.contact }}</p>
      </div>

      <el-input
        ref="replyRef"
        v-model="reply"
        type="textarea"
        :rows="5"
        maxlength="500"
        show-word-limit
        :disabled="readOnly"
        class="reply"
        placeholder="填写给用户的处理说明，提交后会同步到用户端"
      />

      <p class="ap-tip">
        {{ readOnly ? '该反馈已处理，回复内容不可再修改。' : '提交后反馈状态将变为「已处理」，写审计 handleFeedback。' }}
      </p>

      <template #footer>
        <el-button @click="dialogVisible = false">{{ readOnly ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!readOnly" type="primary" :loading="submitting" @click="submit">
          提交处理
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.fb-text {
  display: -webkit-box;
  overflow: hidden;
  font-size: 14px;
  line-height: 1.55;
  color: var(--color-text-secondary);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  word-break: break-word;
}

.fb-reply {
  display: -webkit-box;
  margin-top: 4px;
  overflow: hidden;
  font-size: 14px;
  line-height: 1.5;
  color: var(--color-primary-deep);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}

.quote {
  padding: 12px 14px;
  margin-bottom: 14px;
  background-color: #fafbfc;
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
}

.quote__head {
  display: flex;
  gap: 8px;
  align-items: center;
}

.quote__user {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.quote__time {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}

.quote__text {
  margin-top: 8px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--color-text-secondary);
  word-break: break-word;
}

.quote__contact {
  margin-top: 6px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-muted);
}

.reply :deep(.el-textarea__inner) {
  font-size: 14px;
  line-height: 1.7;
}
</style>
