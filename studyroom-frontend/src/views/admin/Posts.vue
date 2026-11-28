<script setup>
/**
 * 帖子审核（B28 / B29）
 *
 * 列表按标题、分类筛选；删除是物理删除，同事务级联评论 / 点赞 / 浏览记录，
 * 因此确认弹窗必须明确「不可恢复」，并给出二次警告色。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, View } from '@element-plus/icons-vue'

import { deletePost, getPosts } from '@/api/admin/posts'
import { usePagedList } from '@/composables/usePagedList'
import { useSystemStore } from '@/stores/system'
import { bizCodeOf } from '@/utils/biz'
import { dateTimeFormat } from '@/utils/time'

const systemStore = useSystemStore()

const filters = reactive({ title: '', categoryId: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange, afterDelete } =
  usePagedList({
    fetcher: getPosts,
    params: () => {
      const params = {}
      const title = filters.title.trim()
      if (title) params.title = title
      if (filters.categoryId) params.categoryId = filters.categoryId
      return params
    },
  })

const categories = computed(() => systemStore.postCategories || [])

function categoryName(id) {
  return categories.value.find((item) => item.id === id)?.name || '未分类'
}

function reset() {
  filters.title = ''
  filters.categoryId = ''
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
      `将永久删除帖子「${row.title}」，同时级联删除其下全部评论、点赞与浏览记录。\n\n物理删除后不可恢复，确定继续？`,
      '删除帖子',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
        closeOnClickModal: false,
        distinguishCancelAndClose: true,
      },
    )
  } catch {
    return
  }

  deletingId.value = row.id
  try {
    await deletePost(row.id, { silent: true })
    ElMessage.success('帖子已永久删除')
    await afterDelete(1)
  } catch (error) {
    if (bizCodeOf(error) === 0) ElMessage.error('帖子不存在或已被删除')
    else ElMessage.error(error?.bizMessage || '删除失败，请稍后重试')
  } finally {
    deletingId.value = null
  }
}

/** 到 C 端详情页核对内容（新标签打开，不打断审核列表） */
function openDetail(row) {
  const { href } = window.location
  const base = href.split('/admin')[0]
  window.open(`${base}/community/${row.id}`, '_blank', 'noopener')
}

onMounted(() => {
  systemStore.fetchPostCategories()
  load()
})
</script>

<template>
  <section class="ap">
    <header class="ap__head">
      <div>
        <h1 class="ap__title">帖子管理</h1>
        <p class="ap__desc">审核论坛内容，违规帖子可物理删除（级联评论与点赞，不可恢复）</p>
      </div>
    </header>

    <div class="ap-filter">
      <el-input
        v-model="filters.title"
        class="ap-filter__input"
        placeholder="搜索帖子标题"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select
        v-model="filters.categoryId"
        class="ap-filter__select"
        placeholder="全部分类"
        clearable
        @change="search"
      >
        <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="ap-table">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <template #empty>
          <el-empty description="暂无帖子" :image-size="80" />
        </template>

        <el-table-column prop="id" label="ID" width="70" />

        <el-table-column label="帖子" min-width="340">
          <template #default="{ row }">
            <div class="postcell">
              <p class="postcell__title" :title="row.title">{{ row.title }}</p>
              <p class="postcell__text" :title="row.content">{{ row.content }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="分类" width="110">
          <template #default="{ row }">
            <el-tag size="small" effect="plain" type="primary">{{ categoryName(row.categoryId) }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="作者" width="100">
          <template #default="{ row }">
            <span class="ap-mono">#{{ row.authorId }}</span>
          </template>
        </el-table-column>

        <el-table-column label="数据" width="150">
          <template #default="{ row }">
            <div class="metrics">
              <span title="浏览">{{ row.viewCount ?? 0 }} 阅</span>
              <span title="点赞">{{ row.likeCount ?? 0 }} 赞</span>
              <span title="评论">{{ row.commentCount ?? 0 }} 评</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="130" align="center" fixed="right">
          <template #default="{ row }">
            <div class="ap-actions">
              <el-button type="primary" link size="small" :icon="View" @click="openDetail(row)">
                查看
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
        <span class="ap-table__total">共 {{ total }} 篇帖子</span>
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
.postcell {
  min-width: 0;
}

.postcell__title {
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.postcell__text {
  display: -webkit-box;
  margin-top: 3px;
  overflow: hidden;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}

.metrics {
  display: flex;
  gap: 8px;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-muted);
}
</style>
