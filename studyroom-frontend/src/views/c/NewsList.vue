<script setup>
/**
 * 资讯列表（C20 GET /news，仅已发布）
 * 首页「更多」与详情页「全部资讯」都落在这里；列表默认按发布时间倒序。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Search, View } from '@element-plus/icons-vue'

import { getNewsList } from '@/api/community'
import { excerpt } from '@/utils/display'
import { dateTimeFormat } from '@/utils/time'

const router = useRouter()

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const keyword = ref('')

/** C20 */
async function load() {
  loading.value = true
  try {
    const params = { page: page.value, pageSize: pageSize.value, sort: 'publishTime', order: 'desc' }
    const title = keyword.value.trim()
    if (title) params.title = title
    const data = await getNewsList(params)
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
  router.push(`/news/${item.id}`)
}

/** 封面加载失败（脏 URL / 已删除文件）时退回占位块，避免出现破图 */
const brokenCovers = ref(new Set())

function coverOf(item) {
  return item.coverImage && !brokenCovers.value.has(item.id) ? item.coverImage : ''
}

function markCoverBroken(id) {
  brokenCovers.value = new Set(brokenCovers.value).add(id)
}

/** 摘要：最多喂给 CSS 两行，正文空时不渲染空段落 */
function summaryOf(item) {
  return excerpt(item.content, 140)
}

onMounted(load)
</script>

<template>
  <section class="nlist">
    <header class="c-page-head">
      <div class="c-page-head__text">
        <h1 class="c-page-title">自习室动态</h1>
      </div>
    </header>

    <div class="toolbar c-card">
      <el-input
        v-model="keyword"
        class="toolbar__input"
        placeholder="搜索资讯标题"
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
          <div class="item__body">
            <h2 class="item__title" :title="item.title">{{ item.title }}</h2>
            <p v-if="summaryOf(item)" class="item__excerpt">{{ summaryOf(item) }}</p>
            <div class="item__meta c-meta">
              <span>{{ dateTimeFormat(item.publishTime || item.createTime, 'YYYY-MM-DD') }}</span>
              <span class="c-meta__item">
                <el-icon><View /></el-icon>{{ item.viewCount ?? 0 }} 次阅读
              </span>
            </div>
          </div>

          <!-- 封面：固定 3:2，无图时用浅灰底 + 线条图标，不再上蓝色渐变块 -->
          <div class="item__thumb" :class="{ 'is-empty': !coverOf(item) }" aria-hidden="true">
            <img
              v-if="coverOf(item)"
              class="item__img"
              :src="coverOf(item)"
              alt=""
              loading="lazy"
              @error="markCoverBroken(item.id)"
            />
            <svg v-else class="item__ph" viewBox="0 0 40 40" fill="none">
              <rect
                x="6.5"
                y="10.5"
                width="27"
                height="20"
                rx="3"
                stroke="currentColor"
                stroke-width="1.6"
              />
              <circle cx="14.5" cy="17.5" r="2.2" stroke="currentColor" stroke-width="1.6" />
              <path
                d="M8 28.5 16.5 20l5 5L27 19.5l5 5"
                stroke="currentColor"
                stroke-width="1.6"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
            </svg>
          </div>
        </li>
      </ul>

      <el-empty v-else-if="!loading" description="没有找到资讯" :image-size="88" />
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
   资讯列表
   分隔线上下各 24px（列表项 padding），列表项内部 8px 递进，
   标题、摘要、元信息三行高度固定，10 条列表看起来像一张表格。
   ========================================================================== */

.nlist {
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

.toolbar :deep(.el-input__wrapper) {
  min-height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.toolbar :deep(.el-button) {
  height: var(--c-control-h);
  border-radius: var(--c-radius-control);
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
/* 与公告页同规则：容器只保 120px 给加载态兜底，内容有几条卡片就多高，
   筛选后只剩一条也不会在卡底留出半屏白 */
.listbox {
  min-height: 120px;
  overflow: hidden;
}

.listbox :deep(.el-empty) {
  padding: var(--c-space-5) 0;
}

.items {
  padding: 0 var(--c-card-pad);
}

.item {
  display: flex;
  gap: var(--c-gap);
  align-items: flex-start;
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

/* 文本区：吃掉剩余宽度；min-width:0 防长串英文撑破。
   固定 min-height 与封面同高（112）并垂直居中，摘要只有一行时
   上下均分留白，而不是把时间戳单独拽到底部留一个大洞。 */
.item__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  justify-content: center;
  min-width: 0;
  min-height: 112px;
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

/* 元信息紧跟摘要，8px —— 与标题→摘要同一档，三行形成 27/8/46/8/18 的固定节奏 */
.item__meta {
  margin-top: var(--c-space-1);
}

/* 封面：固定 176×112（11:7），圆角 8，任何内容都撑不大 */
.item__thumb {
  display: grid;
  flex-shrink: 0;
  width: 176px;
  height: 112px;
  overflow: hidden;
  color: #d1d5db;
  background-color: var(--c-surface-sunken);
  border-radius: var(--c-radius-control);
  place-items: center;
}

.item__thumb.is-empty {
  /* 极淡的对角纹理 + 内描边：白卡上给出一个「空框」的体积，而不是发灰的白块 */
  background-image: linear-gradient(135deg, rgba(255, 255, 255, 0.7) 0%, rgba(243, 244, 246, 0) 60%);
  box-shadow: inset 0 0 0 1px rgba(17, 24, 39, 0.04);
}

.item__ph {
  width: 40px;
  height: 40px;
}

.item__img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform var(--duration-base) var(--ease-out);
}

.item:hover .item__img {
  transform: scale(1.04);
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

  .item__body {
    min-height: 0;
  }

  .item__title {
    display: -webkit-box;
    overflow: hidden;
    font-size: var(--c-font-card-sm);
    white-space: normal;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }

  .item__excerpt {
    -webkit-line-clamp: 2;
  }

  /* 手机端保留小图，但宽高比与桌面端一致（11:7），不出现两套比例 */
  .item__thumb {
    width: 88px;
    height: 56px;
  }

  .item__ph {
    width: 28px;
    height: 28px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .item__img {
    transition: none;
  }

  .item:hover .item__img {
    transform: none;
  }
}
</style>
