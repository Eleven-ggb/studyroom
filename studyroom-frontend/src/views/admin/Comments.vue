<script setup>
/**
 * 评论审核（B30 / B31）
 *
 * 支持按帖子 ID、作者 ID 定位；删除为物理删除，帖子 commentCount 同事务 -1。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { deleteComment, getComments } from '@/api/admin/comments'
import { usePagedList } from '@/composables/usePagedList'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const filters = reactive({ postId: '', authorId: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange, afterDelete } =
  usePagedList({
    fetcher: getComments,
    params: () => {
      const params = {}
      if (filters.postId !== '' && filters.postId !== null) params.postId = filters.postId
      if (filters.authorId !== '' && filters.authorId !== null) params.authorId = filters.authorId
      return params
    },
  })

function reset() {
  filters.postId = ''
  filters.authorId = ''
  search()
}

/* ==========================================================================
   删除
   ========================================================================== */

const deletingId = ref(null)

/**
 * @param {object} row
 * @returns {Promise<void>}
 */
async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `将永久删除这条评论，并同步把帖子 #${row.postId} 的评论数减一。\n\n物理删除后不可恢复，确定继续？`,
      '删除评论',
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
    await deleteComment(row.id, { silent: true })
    ElMessage.success('评论已永久删除')
    await afterDelete(1)
  } catch (error) {
    if (bizCodeOf(error) === 0) ElMessage.error('评论不存在或已被删除')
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
        <h1 class="ap__title">评论管理</h1>
        <p class="ap__desc">按帖子或作者定位评论，删除后帖子评论数同步更新</p>
      </div>
    </header>

    <div class="ap-filter">
      <el-input
        v-model="filters.postId"
        class="ap-filter__input"
        placeholder="按帖子 ID 筛选"
        clearable
        @keyup.enter="search"
        @clear="search"
      />
      <el-input
        v-model="filters.authorId"
        class="ap-filter__input"
        placeholder="按作者 ID 筛选"
        clearable
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无评论" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="80" />

        <el-table-column label="所属帖子" width="140">
          <template #default="{ row }">
            <span class="postref">POST-{{ String(row.postId).padStart(4, '0') }}</span>
          </template>
        </el-table-column>

        <el-table-column label="评论内容" min-width="380">
          <template #default="{ row }">
            <p class="comment-text" :title="row.content">{{ row.content }}</p>
          </template>
        </el-table-column>

        <el-table-column label="作者" width="110">
          <template #default="{ row }">
            <span class="ap-mono">#{{ row.authorId }}</span>
          </template>
        </el-table-column>

        <el-table-column label="评论时间" width="170">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              type="danger"
              link
              size="small"
              :loading="deletingId === row.id"
              @click="remove(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <footer class="ap-table__foot">
        <span class="ap-table__total">共 {{ total }} 条评论</span>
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
.postref {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--color-primary);
}

.comment-text {
  display: -webkit-box;
  overflow: hidden;
  font-size: 12.5px;
  line-height: 1.55;
  color: var(--color-text-secondary);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  word-break: break-word;
}
</style>
