<script setup>
/**
 * 交流论坛 · 帖子列表
 *
 * C11 GET /post-categories  分类字典
 * C22 GET /posts            帖子列表（带 token 时返回 liked）
 *
 * 排序：hot（点赞+评论）为默认，createTime 为最新。
 * 未登录可浏览；发帖 / 点赞 / 评论由各自页面先跳登录。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ChatDotRound, EditPen, Search, Star, View } from '@element-plus/icons-vue'

import { getPosts } from '@/api/community'
import { useSystemStore } from '@/stores/system'
import { useUserStore } from '@/stores/user'
import { excerpt } from '@/utils/display'
import { categoryTint } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

const router = useRouter()
const systemStore = useSystemStore()
const userStore = useUserStore()

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const loading = ref(false)

/** 筛选：分类为空表示全部 */
const filters = reactive({ title: '', categoryId: '', sort: 'hot' })

const categories = computed(() => systemStore.postCategories || [])

/** 分类名：优先字典，字典未到时兜底 */
function categoryName(categoryId) {
  return categories.value.find((item) => item.id === categoryId)?.name || '未分类'
}

/**
 * C22
 * @returns {Promise<void>}
 */
async function loadPosts() {
  loading.value = true
  try {
    const params = {
      page: page.value,
      pageSize: pageSize.value,
      sort: filters.sort,
      order: 'desc',
    }
    const title = filters.title.trim()
    if (title) params.title = title
    if (filters.categoryId) params.categoryId = filters.categoryId

    const data = await getPosts(params)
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
  loadPosts()
}

/** 点分类：再次点击同一项取消筛选 */
function pickCategory(id) {
  filters.categoryId = filters.categoryId === id ? '' : id
  search()
}

function onPageChange() {
  loadPosts()
}

function openPost(post) {
  router.push(`/community/${post.id}`)
}

/** 发帖：未登录先去登录，登录后回到发帖页 */
function goCreate() {
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: '/community/new' } })
    return
  }
  router.push('/community/new')
}

/** 首图（images 可能是 null / []，后端字段类型不统一） */
function firstImage(post) {
  return Array.isArray(post?.images) && post.images.length ? post.images[0] : ''
}

/** 作者展示：PostVO 只有 authorId，用编号呈现，避免前端臆造昵称 */
function authorLabel(authorId) {
  return `用户 ${String(authorId ?? 0).padStart(4, '0')}`
}

onMounted(() => {
  systemStore.fetchPostCategories()
  loadPosts()
})
</script>

<template>
  <section class="community">
    <header class="community__head">
      <div class="community__intro">
        <p class="community__eyebrow">COMMUNITY / 交流论坛</p>
        <h1 class="community__title">把自习的心得，留在这里</h1>
        <p class="community__desc">分享方法、提出疑问、记录进步。友善讨论，让每一次自习都不孤单。</p>
      </div>
      <el-button type="primary" :icon="EditPen" size="large" @click="goCreate">发布帖子</el-button>
    </header>

    <div class="community__body">
      <!-- 左：列表 -->
      <div class="main">
        <div class="toolbar">
          <el-input
            v-model="filters.title"
            class="toolbar__search"
            placeholder="搜索帖子标题"
            clearable
            :prefix-icon="Search"
            @keyup.enter="search"
            @clear="search"
          />
          <el-radio-group v-model="filters.sort" class="toolbar__sort" @change="search">
            <el-radio-button value="hot">最热</el-radio-button>
            <el-radio-button value="createTime">最新</el-radio-button>
          </el-radio-group>
          <el-button @click="search">搜索</el-button>
        </div>

        <div class="chips" role="tablist" aria-label="按分类筛选">
          <button
            class="chip"
            :class="{ 'is-active': !filters.categoryId }"
            type="button"
            role="tab"
            :aria-selected="!filters.categoryId"
            @click="pickCategory('')"
          >
            全部
          </button>
          <button
            v-for="item in categories"
            :key="item.id"
            class="chip"
            :class="{ 'is-active': filters.categoryId === item.id }"
            type="button"
            role="tab"
            :aria-selected="filters.categoryId === item.id"
            @click="pickCategory(item.id)"
          >
            {{ item.name }}
          </button>
        </div>

        <div v-loading="loading" class="listbox">
          <ul v-if="rows.length" class="plist">
            <li
              v-for="post in rows"
              :key="post.id"
              class="post"
              tabindex="0"
              role="link"
              @click="openPost(post)"
              @keyup.enter="openPost(post)"
            >
              <div class="post__body">
                <div class="post__top">
                  <span class="post__cat" :class="categoryTint(categoryName(post.categoryId))">
                    {{ categoryName(post.categoryId) }}
                  </span>
                  <h2 class="post__title">{{ post.title }}</h2>
                </div>
                <p class="post__excerpt">{{ excerpt(post.content, 96) }}</p>
                <div class="post__meta">
                  <span class="post__author">{{ authorLabel(post.authorId) }}</span>
                  <span>{{ dateTimeFormat(post.createTime, 'MM-DD HH:mm') }}</span>
                  <span class="post__stat"><el-icon><View /></el-icon>{{ post.viewCount ?? 0 }}</span>
                  <span class="post__stat" :class="{ 'is-liked': post.liked }">
                    <el-icon><Star /></el-icon>{{ post.likeCount ?? 0 }}
                  </span>
                  <span class="post__stat"><el-icon><ChatDotRound /></el-icon>{{ post.commentCount ?? 0 }}</span>
                </div>
              </div>

              <span
                v-if="firstImage(post)"
                class="post__thumb"
                :style="{ backgroundImage: `url(${firstImage(post)})` }"
                aria-hidden="true"
              />
            </li>
          </ul>

          <el-empty
            v-else-if="!loading"
            :description="filters.title || filters.categoryId ? '没有匹配的帖子，换个条件试试' : '论坛还很安静，来发第一帖吧'"
            :image-size="96"
          >
            <el-button type="primary" @click="goCreate">发布帖子</el-button>
          </el-empty>

          <footer v-if="total > pageSize" class="pager">
            <span class="pager__total">共 {{ total }} 篇</span>
            <el-pagination
              v-model:current-page="page"
              :page-size="pageSize"
              :total="total"
              layout="prev, pager, next"
              background
              @current-change="onPageChange"
            />
          </footer>
        </div>
      </div>

      <!-- 右：侧栏 -->
      <aside class="side">
        <div class="sidecard">
          <h3 class="sidecard__title">版块</h3>
          <ul class="sidecat">
            <li>
              <button
                type="button"
                :class="{ 'is-active': !filters.categoryId }"
                @click="pickCategory('')"
              >
                全部帖子
              </button>
            </li>
            <li v-for="item in categories" :key="item.id">
              <button
                type="button"
                :class="{ 'is-active': filters.categoryId === item.id }"
                @click="pickCategory(item.id)"
              >
                {{ item.name }}
              </button>
            </li>
          </ul>
        </div>

        <div class="sidecard sidecard--cta">
          <h3 class="sidecard__title">有想问的？</h3>
          <p class="sidecard__text">
            把问题写清楚：自习室、时段、你已尝试过的方法。具体的描述更容易得到有用的回答。
          </p>
          <el-button type="primary" class="sidecard__btn" @click="goCreate">写一篇帖子</el-button>
        </div>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.community {
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding: 28px 0 48px;
}

/* ---------------- 页头 ---------------- */
.community__head {
  display: flex;
  gap: 24px;
  align-items: flex-end;
  justify-content: space-between;
}

.community__eyebrow {
  font-family: var(--font-mono);
  font-size: 12px;
  letter-spacing: 0.16em;
  color: var(--color-primary);
}

.community__title {
  margin-top: 6px;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.25;
  letter-spacing: -0.02em;
  color: var(--text-main);
}

.community__desc {
  max-width: 520px;
  margin-top: 6px;
  font-size: 13px;
  color: var(--text-muted);
}

/* ---------------- 两栏 ---------------- */
.community__body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 264px;
  gap: 20px;
  align-items: start;
}

.main {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

/* ---------------- 工具条 ---------------- */
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  padding: 12px 14px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.toolbar__search {
  flex: 1;
  min-width: 180px;
}

.toolbar__sort :deep(.el-radio-button__inner) {
  padding: 8px 14px;
  font-size: 14px;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  padding: 5px 13px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--color-text-secondary);
  cursor: pointer;
  background-color: var(--card-bg);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-pill);
  transition: color var(--duration-fast) ease, border-color var(--duration-fast) ease,
    background-color var(--duration-fast) ease;
}

.chip:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}

.chip.is-active {
  color: #fff;
  background-color: var(--color-primary);
  border-color: var(--color-primary);
}

/* ---------------- 列表 ---------------- */
.listbox {
  min-height: 280px;
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.plist {
  display: flex;
  flex-direction: column;
}

.post {
  display: flex;
  gap: 16px;
  align-items: center;
  padding: 16px 18px;
  cursor: pointer;
  border-bottom: 1px solid #f1f3f6;
  transition: background-color var(--duration-fast) ease;
}

.post:last-child {
  border-bottom: none;
}

.post:hover {
  background-color: #fafbfc;
}

.post:focus-visible {
  outline: 2px solid var(--color-primary);
  outline-offset: -2px;
}

.post__body {
  flex: 1;
  min-width: 0;
}

.post__top {
  display: flex;
  gap: 8px;
  align-items: center;
}

.post__cat {
  flex-shrink: 0;
  padding: 1px 7px;
  font-size: 12px;
  font-weight: 500;
  line-height: 18px;
  /* 颜色与后台「帖子管理」同源：categoryTint 注入 --tag-bg / --tag-fg */
  color: var(--tag-fg, var(--color-primary));
  background-color: var(--tag-bg, var(--color-primary-soft));
  border-radius: var(--radius-sm);
}

.post__title {
  overflow: hidden;
  font-size: 16px;
  font-weight: 600;
  line-height: 1.5;
  color: var(--text-main);
  text-overflow: ellipsis;
  white-space: nowrap;
  transition: color var(--duration-fast) ease;
}

.post:hover .post__title {
  color: var(--color-primary);
}

.post__excerpt {
  margin-top: 4px;
  overflow: hidden;
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.post__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  margin-top: 8px;
  font-size: 12px;
  color: #9ca3af;
}

.post__author {
  color: var(--color-text-secondary);
}

.post__stat {
  display: inline-flex;
  gap: 3px;
  align-items: center;
}

.post__stat .el-icon {
  font-size: 12px;
}

.post__stat.is-liked {
  color: var(--color-primary);
}

.post__thumb {
  flex-shrink: 0;
  width: 104px;
  height: 68px;
  background-color: #f1f5f9;
  background-position: center;
  background-size: cover;
  border-radius: 6px;
}

/* ---------------- 分页 ---------------- */
.pager {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  border-top: 1px solid #f1f3f6;
}

.pager__total {
  font-size: 14px;
  color: var(--text-muted);
}

/* ---------------- 侧栏 ---------------- */
.side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.sidecard {
  padding: 16px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.sidecard__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.sidecat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: 10px;
}

.sidecat button {
  width: 100%;
  padding: 7px 10px;
  font-size: 14px;
  color: var(--color-text-secondary);
  text-align: left;
  cursor: pointer;
  background: none;
  border: none;
  border-radius: var(--radius-sm);
  transition: color var(--duration-fast) ease, background-color var(--duration-fast) ease;
}

.sidecat button:hover {
  color: var(--color-primary);
  background-color: #f5f8ff;
}

.sidecat button.is-active {
  font-weight: 600;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
}

.sidecard--cta {
  background: linear-gradient(160deg, #f0f7ff 0%, #ffffff 70%);
  border: 1px solid #dbe9ff;
}

.sidecard__text {
  margin-top: 6px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--text-muted);
}

.sidecard__btn {
  width: 100%;
  margin-top: 12px;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 960px) {
  .community__body {
    grid-template-columns: minmax(0, 1fr);
  }

  .side {
    flex-direction: row;
  }

  .sidecard {
    flex: 1;
  }
}

@media (max-width: 768px) {
  .community {
    gap: 16px;
    padding: 18px 0 40px;
  }

  .community__head {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }

  .community__title {
    font-size: 22px;
  }

  .community__desc {
    font-size: 14px;
  }

  .community__head .el-button {
    width: 100%;
  }

  .post {
    padding: 14px;
  }

  .post__thumb {
    width: 76px;
    height: 56px;
  }

  .post__title {
    display: -webkit-box;
    overflow: hidden;
    white-space: normal;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }

  .post__excerpt {
    display: -webkit-box;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    white-space: normal;
  }

  .post__meta {
    gap: 10px;
  }

  .side {
    flex-direction: column;
  }

  .pager {
    flex-direction: column;
    gap: 8px;
    align-items: flex-start;
  }
}
</style>
