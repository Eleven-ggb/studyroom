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
import { categoryTagClass } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

const systemStore = useSystemStore()

const filters = reactive({ title: '', categoryId: '', author: '' })

const { rows, total, loading, page, pageSize, load, search, onPageChange, onSizeChange, afterDelete } =
  usePagedList({
    fetcher: getPosts,
    params: () => {
      const params = {}
      const title = filters.title.trim()
      if (title) params.title = title
      if (filters.categoryId) params.categoryId = filters.categoryId
      // 作者列显示的是账号名，筛选框就吃同一份输入；是 ID 还是名字由后端判断
      const author = filters.author.trim()
      if (author) params.author = author
      return params
    },
  })

const categories = computed(() => systemStore.postCategories || [])

/**
 * 分类 id → { name, tag }
 *
 * 颜色由分类名决定（categoryTagClass），不是 id——分类是运营随时可改名的字典，
 * 名称才是语义，改名后颜色自动跟着语义走。
 * 用 Map 预建索引而不是模板里反复 find：翻页 20 行 × 2 次调用也只是一次 O(1) 查找。
 */
const UNKNOWN_CATEGORY = { name: '未分类', tag: categoryTagClass('未分类') }

const categoryIndex = computed(() => {
  const map = new Map()
  categories.value.forEach((item) => {
    map.set(item.id, { name: item.name, tag: categoryTagClass(item.name) })
  })
  return map
})

const categoryOf = (id) => categoryIndex.value.get(id) || UNKNOWN_CATEGORY

function reset() {
  filters.title = ''
  filters.categoryId = ''
  filters.author = ''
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
      <el-input
        v-model="filters.author"
        class="ap-filter__input"
        placeholder="按作者 ID / 账号名筛选"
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

        <el-table-column label="分类" width="124" align="center">
          <template #default="{ row }">
            <el-tag size="small" class="cate" :class="categoryOf(row.categoryId).tag">
              {{ categoryOf(row.categoryId).name }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="作者" width="100">
          <template #default="{ row }">
            <!-- authorName 由后端随 PostVO 一起返回；作者已被清理时回落 ID。
                 两种形态都保留「用户 ID: x」提示，方便去用户管理里核对。 -->
            <el-tooltip :content="`用户 ID: ${row.authorId}`" placement="top" :show-after="150">
              <span class="ap-author" :class="{ 'ap-author--id': !row.authorName }">{{ row.authorName || row.authorId || '—' }}</span>
            </el-tooltip>
          </template>
        </el-table-column>

        <el-table-column label="数据" width="150">
          <template #default="{ row }">
            <div class="metrics">
              <span class="metric" title="浏览"><b>{{ row.viewCount ?? 0 }}</b>阅</span>
              <i class="metrics__sep" aria-hidden="true">·</i>
              <span class="metric" title="点赞"><b>{{ row.likeCount ?? 0 }}</b>赞</span>
              <i class="metrics__sep" aria-hidden="true">·</i>
              <span class="metric" title="评论"><b>{{ row.commentCount ?? 0 }}</b>评</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="发布时间" width="160">
          <template #default="{ row }">
            <span class="ap-mono">{{ dateTimeFormat(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="150" align="center" fixed="right">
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
/* 分类名由运营自拟，长名字用省略号收住，不让标签把列撑变形 */
.cate {
  max-width: 100%;
}

.cate :deep(.el-tag__content) {
  /* flex 子项默认 min-width:auto，不加这行会撑破列而不省略 */
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.postcell {
  min-width: 0;
}

.postcell__title {
  overflow: hidden;
  /* 1.35 而不是继承 1.6：标题是单行加粗，行间距留太多会和摘要「断开」 */
  font-size: 14px;
  font-weight: 500;
  line-height: 1.35;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.postcell__text {
  display: -webkit-box;
  /* 4px 让标题与摘要之间有一道可见的呼吸缝；
     两行合计 18.9 + 4 + 16.9 = 39.8，配 14px 上下内边距仍在 56px 行高内 */
  margin-top: 4px;
  overflow: hidden;
  font-size: var(--font-size-sm);
  line-height: 1.3;
  color: var(--text-muted);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}

/* 数据列：数字深、单位浅，中间用 3px 圆点分隔。
   整块原来是 12px 浅灰单色，扫读时三个数字会糊成一条线。 */
.metrics {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: var(--font-size-xs);
  color: var(--table-head-text);
  white-space: nowrap;
}

.metric {
  display: inline-flex;
  align-items: baseline;
  gap: 3px;
}

.metric b {
  font-family: var(--font-mono);
  font-weight: 600;
  color: var(--table-cell-text);
}

.metrics__sep {
  font-style: normal;
  color: #c9cdd4;
}
</style>
