<script setup>
/**
 * 公告列表（C18 GET /announcements，仅已发布）
 * 首页「查看全部」与详情页「全部公告」都落在这里。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Search } from '@element-plus/icons-vue'

import { getAnnouncements } from '@/api/community'
import { excerpt } from '@/utils/display'
import { dateTimeFormat } from '@/utils/time'

const router = useRouter()

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const keyword = ref('')

/** C18 */
async function load() {
  loading.value = true
  try {
    const params = { page: page.value, pageSize: pageSize.value, sort: 'publishTime', order: 'desc' }
    const title = keyword.value.trim()
    if (title) params.title = title
    const data = await getAnnouncements(params)
    rows.value = Array.isArray(data?.rows) ? data.rows : []
    total.value = Number(data?.total || 0)
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  keyword.value = ''
  search()
}

function onPageChange() {
  load()
}

function open(item) {
  router.push(`/announcements/${item.id}`)
}

onMounted(load)
</script>

<template>
  <section class="alist">
    <header class="c-page-head">
      <div class="c-page-head__text">
        <h1 class="c-page-title">公告与通知</h1>
      </div>
    </header>

    <div class="toolbar c-card">
      <el-input
        v-model="keyword"
        class="toolbar__input"
        placeholder="搜索公告标题"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" @click="search">搜索</el-button>
      <el-button v-if="keyword" @click="reset">重置</el-button>
      <span class="toolbar__count">共 <b class="c-num">{{ total }}</b> 条</span>
    </div>

    <div v-loading="loading" class="listbox c-card">
      <ul v-if="rows.length" class="items">
        <li
          v-for="item in rows"
          :key="item.id"
          class="item"
          tabindex="0"
          role="link"
          @click="open(item)"
          @keyup.enter="open(item)"
        >
          <!-- 日期贴片：上「日」下「年-月」，等宽数字对齐，纵向看像一列时间轴 -->
          <div class="item__date">
            <strong>{{ dateTimeFormat(item.publishTime || item.createTime, 'DD') }}</strong>
            <span>{{ dateTimeFormat(item.publishTime || item.createTime, 'YYYY-MM') }}</span>
          </div>

          <div class="item__body">
            <h2 class="item__title" :title="item.title">{{ item.title }}</h2>
            <p class="item__excerpt">{{ excerpt(item.content, 110) }}</p>
          </div>

          <el-icon class="item__arrow"><ArrowRight /></el-icon>
        </li>
      </ul>

      <el-empty v-else-if="!loading" description="没有找到公告" :image-size="88" />
    </div>

    <div v-if="total > pageSize" class="pager">
      <el-pagination
        :current-page="page"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="onPageChange"
      />
    </div>
  </section>
</template>

<style scoped>
/* ==========================================================================
   公告列表
   与资讯列表共用同一套节奏：容器 gap 24 / 卡片内边距 24 / 列表项上下 24 /
   标题 18、摘要 14、辅助 12。日期贴片是本页唯一的差异化元素。
   ========================================================================== */

.alist {
  display: flex;
  flex-direction: column;
  gap: var(--c-gap);
}

/* ---------------- 工具栏 ---------------- */
.toolbar {
  --el-component-size: var(--c-control-h);

  display: flex;
  flex-wrap: wrap;
  gap: var(--c-gap-tight);
  align-items: center;
  padding: var(--c-space-2) var(--c-card-pad);
}

/* Element 的 button 不吃 --el-component-size，显式拉齐 40 高 */
.toolbar :deep(.el-input__wrapper) {
  min-height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.toolbar :deep(.el-button) {
  height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.toolbar :deep(.el-button + .el-button) {
  margin-left: 0;
}

.toolbar__input {
  width: 280px;
}

.toolbar__count {
  margin-left: auto;
  font-size: var(--c-font-meta);
  line-height: var(--c-lh-meta);
  color: var(--c-text-meta);
}

.toolbar__count b {
  font-size: var(--c-font-body);
  font-weight: 600;
  color: var(--c-text-card);
}

/* ---------------- 列表 ---------------- */
/* 不再用 280px 撑高：公告通常只有两三条，撑高会在卡底留一大片空白。
   120px 只服务于「加载中」时给 spinner 一个落点，内容一进来就贴着实高走。 */
.listbox {
  min-height: 120px;
  overflow: hidden;
}

/* 空态自己撑起高度，不依赖容器 min-height */
.listbox :deep(.el-empty) {
  padding: var(--c-space-5) 0;
}

.items {
  padding: 0 var(--c-card-pad);
  list-style: none;
}

.item {
  display: flex;
  gap: var(--c-gap);
  align-items: center;
  padding: var(--c-card-pad) 0;
  cursor: pointer;
  border-bottom: 1px solid var(--c-border);
  transition: background-color var(--duration-fast) ease;
}

.item:last-child {
  border-bottom: none;
}

.item:focus-visible {
  outline: 2px solid rgba(22, 119, 255, 0.45);
  outline-offset: -2px;
  border-radius: var(--c-radius-control);
}

/* 日期贴片：64×64 固定，任何标题长度都不会压变形 */
.item__date {
  display: flex;
  flex-shrink: 0;
  flex-direction: column;
  gap: 2px;
  align-items: center;
  justify-content: center;
  width: 64px;
  height: 64px;
  background-color: var(--c-surface-sunken);
  border-radius: var(--c-radius-control);
}

.item__date strong {
  font-family: var(--font-mono);
  font-size: var(--c-font-card);
  font-weight: 600;
  line-height: 1.1;
  color: var(--c-text-card);
  font-variant-numeric: tabular-nums;
}

.item__date span {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  line-height: 1.2;
  color: var(--c-text-meta);
}

.item__body {
  min-width: 0;
  flex: 1;
}

.item__title {
  overflow: hidden;
  font-size: var(--c-font-card);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
  white-space: nowrap;
  text-overflow: ellipsis;
  transition: color var(--duration-fast) ease;
}

.item:hover .item__title {
  color: var(--c-primary);
}

.item__excerpt {
  display: -webkit-box;
  margin-top: var(--c-space-1);
  overflow: hidden;
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  color: var(--c-text-body);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.item__arrow {
  flex-shrink: 0;
  font-size: 16px;
  color: #cbd5e1;
  transition:
    color var(--duration-fast) ease,
    transform var(--duration-fast) ease;
}

.item:hover .item__arrow {
  color: var(--c-primary);
  transform: translateX(2px);
}

/* ---------------- 分页 ---------------- */
.pager {
  display: flex;
  justify-content: center;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 768px) {
  .toolbar {
    gap: var(--c-space-1);
    padding: var(--c-space-2);
  }

  .toolbar__input {
    flex: 1 1 auto;
    width: auto;
    min-width: 0;
  }

  .toolbar__count {
    display: none;
  }

  .items {
    padding: 0 var(--c-space-2);
  }

  .item {
    gap: var(--c-space-2);
    padding: var(--c-space-2) 0;
  }

  /* 标题两行、摘要两行，日期贴片收一档，避免正文被挤成一列字 */
  .item__title {
    display: -webkit-box;
    overflow: hidden;
    font-size: var(--c-font-card-sm);
    white-space: normal;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }

  .item__date {
    width: 56px;
    height: 56px;
  }

  .item__date strong {
    font-size: var(--c-font-card-sm);
  }

  .item__arrow {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .item,
  .item__arrow {
    transition: none;
  }

  .item:hover .item__arrow {
    transform: none;
  }
}
</style>
