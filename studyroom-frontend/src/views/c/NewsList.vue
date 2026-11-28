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
    <header class="nlist__head">
      <p class="nlist__eyebrow">NEWS / 资讯</p>
      <h1 class="nlist__title">自习室动态</h1>
      <p class="nlist__desc">新馆开放、设施升级与学习方法，值得花几分钟读一读。</p>
    </header>

    <div class="toolbar">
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
      <span class="toolbar__count">共 {{ total }} 条</span>
    </div>

    <div v-loading="loading" class="listbox">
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
            <h2 class="item__title">{{ item.title }}</h2>
            <p v-if="summaryOf(item)" class="item__excerpt">{{ summaryOf(item) }}</p>
            <div class="item__meta">
              <span>{{ dateTimeFormat(item.publishTime || item.createTime, 'YYYY-MM-DD') }}</span>
              <span aria-hidden="true">·</span>
              <span class="item__views">
                <el-icon><View /></el-icon>{{ item.viewCount ?? 0 }} 次阅读
              </span>
            </div>
          </div>

          <div class="item__thumb" :class="{ 'is-empty': !coverOf(item) }" aria-hidden="true">
            <img
              v-if="coverOf(item)"
              class="item__img"
              :src="coverOf(item)"
              alt=""
              loading="lazy"
              @error="markCoverBroken(item.id)"
            />
            <span v-else class="item__ph">自习室</span>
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
.nlist {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.nlist__eyebrow {
  font-family: var(--font-mono);
  font-size: 10.5px;
  letter-spacing: 0.16em;
  color: var(--color-primary);
}

.nlist__title {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-main);
}

.nlist__desc {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-muted);
}

/* ---------------- 工具栏 ---------------- */
.toolbar {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 14px 16px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.toolbar__input {
  width: 260px;
}

.toolbar__count {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: 11.5px;
  color: #9ca3af;
}

/* ---------------- 列表：左文右图 ---------------- */
.listbox {
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.items {
  padding: 0 20px;
}

.item {
  display: flex;
  gap: 24px;
  align-items: flex-start;
  padding: 20px 0;
  border-bottom: 1px solid #e5e7eb;
  cursor: pointer;
}

.item:last-child {
  border-bottom: none;
}

.item:focus-visible {
  outline: 2px solid rgba(22, 119, 255, 0.45);
  outline-offset: -2px;
  border-radius: var(--radius-sm);
}

/* 文本区：吃掉剩余宽度，min-width: 0 防长串英文撑破 */
.item__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  /* 与封面同高，标题一行或两行的行高都一致 */
  min-height: 120px;
}

.item__title {
  display: -webkit-box;
  overflow: hidden;
  font-size: 18px;
  font-weight: 600;
  line-height: 1.45;
  color: #1f2937;
  transition: color var(--duration-fast) ease;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.item:hover .item__title {
  color: var(--color-primary);
}

.item__excerpt {
  display: -webkit-box;
  margin-top: 8px;
  overflow: hidden;
  font-size: 14px;
  line-height: 1.65;
  color: #6b7280;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

/* 元信息：固定间距紧跟摘要，行高由封面 120px 兜住，长短文都等高 */
.item__meta {
  display: flex;
  gap: 7px;
  align-items: center;
  margin-top: 12px;
  font-size: 12px;
  color: #9ca3af;
}

.item__views {
  display: inline-flex;
  gap: 4px;
  align-items: center;
}

.item__views .el-icon {
  font-size: 12px;
}

/* 封面区：固定 180×120，任何内容都撑不大 */
.item__thumb {
  display: grid;
  flex-shrink: 0;
  width: 180px;
  height: 120px;
  overflow: hidden;
  background-color: #f1f5f9;
  border-radius: 8px;
  place-items: center;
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

/* 占位块：渐变底 + 居中文字，不参与尺寸计算 */
.item__thumb.is-empty {
  background-image: linear-gradient(118deg, #0b3fb8 0%, #1677ff 60%, #4096ff 100%);
}

.item__ph {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.14em;
  color: rgba(255, 255, 255, 0.88);
}

.pager {
  display: flex;
  justify-content: center;
}

@media (max-width: 768px) {
  .nlist {
    gap: 12px;
  }

  .nlist__title {
    font-size: 21px;
  }

  .nlist__desc {
    font-size: 12px;
  }

  .toolbar {
    flex-wrap: wrap;
    gap: 8px;
    padding: 12px;
  }

  .toolbar__input {
    flex: 1;
    width: auto;
    min-width: 150px;
  }

  .toolbar__count {
    display: none;
  }

  .items {
    padding: 0 14px;
  }

  /* 手机端收成纯文字列表，阅读更紧凑 */
  .item {
    gap: 0;
    padding: 14px 0;
  }

  .item__body {
    min-height: 0;
  }

  .item__thumb {
    display: none;
  }

  .item__title {
    font-size: 15px;
    line-height: 1.5;
  }

  .item__excerpt {
    margin-top: 5px;
    font-size: 12.5px;
    line-height: 1.6;
  }

  .item__meta {
    margin-top: 8px;
    font-size: 11px;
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
