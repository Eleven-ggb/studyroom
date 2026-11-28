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
    <header class="alist__head">
      <p class="alist__eyebrow">NOTICE / 公告</p>
      <h1 class="alist__title">公告与通知</h1>
      <p class="alist__desc">开放时间调整、临时闭馆与系统维护，都会在这里第一时间同步。</p>
    </header>

    <div class="toolbar">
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
          <div class="item__date">
            <strong>{{ dateTimeFormat(item.publishTime || item.createTime, 'DD') }}</strong>
            <span>{{ dateTimeFormat(item.publishTime || item.createTime, 'YYYY-MM') }}</span>
          </div>

          <div class="item__body">
            <h2 class="item__title">{{ item.title }}</h2>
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
.alist {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.alist__eyebrow {
  font-family: var(--font-mono);
  font-size: 10.5px;
  letter-spacing: 0.16em;
  color: var(--color-primary);
}

.alist__title {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-main);
}

.alist__desc {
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

/* ---------------- 列表 ---------------- */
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
  gap: 18px;
  align-items: center;
  padding: 18px 4px;
  border-bottom: 1px solid #f1f3f6;
  cursor: pointer;
  transition: background-color var(--duration-fast) ease;
}

.item:last-child {
  border-bottom: none;
}

.item:hover {
  background-color: #fafbfd;
}

.item__date {
  display: flex;
  flex-shrink: 0;
  flex-direction: column;
  gap: 1px;
  align-items: center;
  justify-content: center;
  width: 58px;
  height: 52px;
  background-color: #f7f9fc;
  border-radius: var(--radius-sm);
}

.item__date strong {
  font-family: var(--font-mono);
  font-size: 19px;
  font-weight: 600;
  line-height: 1.1;
  color: var(--text-main);
}

.item__date span {
  font-family: var(--font-mono);
  font-size: 9.5px;
  color: #9ca3af;
}

.item__body {
  min-width: 0;
}

.item__title {
  overflow: hidden;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.5;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
  transition: color var(--duration-fast) ease;
}

.item:hover .item__title {
  color: var(--color-primary);
}

.item__excerpt {
  display: -webkit-box;
  margin-top: 5px;
  overflow: hidden;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--text-muted);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.item__arrow {
  flex-shrink: 0;
  margin-left: auto;
  font-size: 14px;
  color: #c7ced8;
  transition: color var(--duration-fast) ease, transform var(--duration-fast) ease;
}

.item:hover .item__arrow {
  color: var(--color-primary);
  transform: translateX(2px);
}

.pager {
  display: flex;
  justify-content: center;
}

@media (max-width: 768px) {
  .alist {
    gap: 12px;
  }

  .alist__title {
    font-size: 21px;
  }

  .alist__desc {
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

  .item {
    gap: 12px;
    padding: 14px 2px;
  }

  .item__date {
    width: 48px;
    height: 46px;
  }

  .item__date strong {
    font-size: 16px;
  }

  .item__title {
    font-size: 14px;
  }

  .item__excerpt {
    font-size: 12px;
    -webkit-line-clamp: 2;
  }

  .item__arrow {
    display: none;
  }
}
</style>
