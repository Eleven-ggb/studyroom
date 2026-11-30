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
import { ArrowRight, ChatDotRound, EditPen, Search, Star, View } from '@element-plus/icons-vue'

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

/** 是否处于筛选状态：空态的出口文案要据此区分「换个条件」和「发第一帖」 */
const isFiltered = computed(() => Boolean(filters.title.trim() || filters.categoryId))

/** 清空全部筛选条件（搜索词 + 分类），回到默认列表 */
function resetFilters() {
  filters.title = ''
  filters.categoryId = ''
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
    <header class="c-page-head">
      <div class="c-page-head__text">
        <h1 class="c-page-title">把自习的心得，留在这里</h1>
      </div>
      <el-button class="community__cta" type="primary" :icon="EditPen" @click="goCreate">
        发布帖子
      </el-button>
    </header>

    <div class="community__body">
      <!-- 左：列表（宽） -->
      <div class="main">
        <div class="toolbar c-card">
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
          <el-button type="primary" @click="search">搜索</el-button>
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

        <div v-loading="loading" class="listbox c-card">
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
                  <h2 class="post__title" :title="post.title">{{ post.title }}</h2>
                </div>
                <p class="post__excerpt">{{ excerpt(post.content, 96) }}</p>
                <div class="post__meta c-meta">
                  <span class="post__author">{{ authorLabel(post.authorId) }}</span>
                  <span>{{ dateTimeFormat(post.createTime, 'MM-DD HH:mm') }}</span>
                  <span class="c-meta__item"><el-icon><View /></el-icon>{{ post.viewCount ?? 0 }}</span>
                  <span class="c-meta__item" :class="{ 'is-liked': post.liked }">
                    <el-icon><Star /></el-icon>{{ post.likeCount ?? 0 }}
                  </span>
                  <span class="c-meta__item">
                    <el-icon><ChatDotRound /></el-icon>{{ post.commentCount ?? 0 }}
                  </span>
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
            :description="isFiltered ? '没有匹配的帖子，换个条件试试' : '论坛还很安静，来发第一帖吧'"
            :image-size="96"
          >
            <el-button v-if="isFiltered" @click="resetFilters">清空筛选</el-button>
            <el-button v-else type="primary" @click="goCreate">发布帖子</el-button>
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

      <!-- 右：侧栏（固定 288px，与主列 24px 间距） -->
      <aside class="side">
        <div class="sidecard c-card">
          <h2 class="sidecard__title">版块</h2>
          <ul class="sidecat">
            <li>
              <button type="button" :class="{ 'is-active': !filters.categoryId }" @click="pickCategory('')">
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

        <div class="sidecard sidecard--cta c-card">
          <h2 class="sidecard__title">有想问的？</h2>
          <p class="sidecard__text">
            把问题写清楚：自习室、时段、你已尝试过的方法。具体的描述更容易得到有用的回答。
          </p>
          <button type="button" class="sidecard__more" @click="goCreate">
            写一篇帖子
            <el-icon class="sidecard__more-icon"><ArrowRight /></el-icon>
          </button>
        </div>
      </aside>
    </div>
  </section>
</template>

<style scoped>
/* ==========================================================================
   交流论坛
   两栏按「固定右栏 288 + 主列吃剩余」排布，不按百分比 ——
   百分比会让右栏在宽屏上被拉成 400px，卡片被撑得空荡荡。
   ========================================================================== */

.community {
  display: flex;
  flex-direction: column;
  gap: var(--c-gap);
}

.community__cta {
  flex-shrink: 0;
  height: var(--c-control-h);
  padding: 0 var(--c-space-3);
  font-size: var(--c-font-body);
  font-weight: 500;
  border-radius: var(--c-radius-control);
}

/* ---------------- 两栏 ---------------- */
.community__body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 288px;
  gap: var(--c-gap);
  align-items: start;
}

.main {
  display: flex;
  flex-direction: column;
  gap: var(--c-gap-tight);
  min-width: 0;
}

/* ---------------- 工具条 ---------------- */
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

/* 分段控件：中性轨道 + 白底选中。
   为什么不用 Element 默认的实心蓝：它紧挨着同为 40px 高的蓝色「搜索」按钮，
   两块同色同高会连成一片，页面失去唯一的主操作。这里把蓝留给「搜索 / 发布帖子」，
   分段只表达「当前按什么排」，用轨道凸起（白底 + 极浅投影）代替颜色。

   兜底：`--el-radio-button-checked-*` 覆盖成透明 + 深字，
   即便后面某条 Element 规则特异性更高，也不会漏出蓝色底。 */
.toolbar__sort {
  --el-radio-button-checked-bg-color: transparent;
  --el-radio-button-checked-text-color: var(--c-text-card);
  --el-radio-button-checked-border-color: transparent;

  display: inline-flex;
  flex-shrink: 0;
  gap: 2px;
  padding: 3px;
  background-color: var(--c-surface-track);
  border-radius: var(--c-radius-control);
  box-shadow: inset 0 1px 2px rgb(17 24 39 / 5%); /* 微凹，让白底选中块浮起来 */
}

.toolbar__sort :deep(.el-radio-button .el-radio-button__inner),
.toolbar__sort :deep(.el-radio-button:first-child .el-radio-button__inner),
.toolbar__sort :deep(.el-radio-button:last-child .el-radio-button__inner) {
  height: calc(var(--c-control-h) - 6px); /* 轨道 40 - 上下各 3px padding */
  padding: 0 var(--c-space-2);
  font-size: var(--c-font-body);
  font-weight: 500;
  line-height: calc(var(--c-control-h) - 6px);
  color: var(--c-text-sub);
  background-color: transparent;
  border: 0;
  border-radius: 6px;
  box-shadow: none;
  transition:
    color var(--duration-fast) ease,
    background-color var(--duration-fast) ease,
    box-shadow var(--duration-fast) ease;
}

.toolbar__sort :deep(.el-radio-button .el-radio-button__inner:hover) {
  color: var(--c-text-card);
  background-color: rgb(255 255 255 / 60%);
}

.toolbar__sort :deep(.el-radio-button.is-active .el-radio-button__inner) {
  font-weight: 600;
  color: var(--c-text-card);
  background-color: var(--c-surface);
  box-shadow:
    0 1px 2px rgb(17 24 39 / 10%),
    inset 0 0 0 1px rgb(17 24 39 / 3%);
}

.toolbar__search {
  flex: 1;
  min-width: 200px;
}

/* 分类 chips：筛选控件，圆角 8（内容标签才是 4），12px/500 */
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--c-space-1);
}

.chip {
  height: 30px;
  padding: 0 var(--c-space-2);
  font-size: var(--c-font-tag);
  font-weight: 500;
  line-height: 1;
  color: var(--c-text-sub);
  cursor: pointer;
  background-color: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--c-radius-control);
  transition:
    color var(--duration-fast) ease,
    border-color var(--duration-fast) ease,
    background-color var(--duration-fast) ease;
}

/* 分类筛选：选中用深墨，不用主色。
   页面上蓝色只属于「搜索」和「发布帖子」两个主动作；
   分类是过滤条件，用实心蓝会和主操作抢注意力。 */
.chip:hover {
  color: var(--c-text-card);
  border-color: var(--c-text-meta);
}

.chip.is-active {
  font-weight: 600;
  color: var(--c-surface);
  background-color: var(--c-text-h1);
  border-color: var(--c-text-h1);
}

/* ---------------- 帖子列表 ---------------- */
.listbox {
  /* 120 只为加载态给 spinner 一个落点；列表与空态都由内容自己撑高 */
  min-height: 120px;
  overflow: hidden;
}

/* 空态自己撑起高度，不依赖容器 min-height */
.listbox :deep(.el-empty) {
  padding: var(--c-space-5) 0;
}

.plist {
  display: flex;
  flex-direction: column;
}

/* 列表项上下 24：与资讯列表同一档，两个列表页的分隔线节奏跨页一致 */
.post {
  display: flex;
  gap: var(--c-gap-tight);
  align-items: center;
  padding: var(--c-card-pad);
  cursor: pointer;
  border-bottom: 1px solid var(--c-border);
  transition: background-color var(--duration-fast) ease;
}

.post:last-child {
  border-bottom: none;
}

.post:hover {
  background-color: #fafbfc;
}

.post:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: -2px;
}

.post__body {
  flex: 1;
  min-width: 0;
}

/* 标签与标题首行对齐：标题折成两行时，标签不会浮在两行中间 */
.post__top {
  display: flex;
  gap: var(--c-space-1);
  align-items: flex-start;
  min-width: 0;
}

.post__cat {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  height: 20px;
  margin-top: 3px; /* 与标题首行（行高 27）视觉居中 */
  padding: 0 8px;
  font-size: var(--c-font-tag);
  font-weight: 500;
  line-height: 1;
  color: var(--tag-fg, var(--c-primary));
  background-color: var(--tag-bg, var(--c-primary-soft));
  border-radius: var(--c-radius-tag);
}

.post__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: var(--c-font-card);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
  white-space: nowrap;
  text-overflow: ellipsis;
  transition: color var(--duration-fast) ease;
}

.post:hover .post__title {
  color: var(--c-primary);
}

.post__excerpt {
  margin-top: var(--c-space-1);
  overflow: hidden;
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  color: var(--c-text-body);
  white-space: nowrap;
  text-overflow: ellipsis;
}

/* 五项元信息比资讯页多，间距收到 12 才不至于散成一条虚线 */
.post__meta {
  gap: 12px;
  margin-top: var(--c-space-1);
}

.post__author {
  color: var(--c-text-sub);
}

.is-liked {
  color: var(--c-primary);
}

.post__thumb {
  flex-shrink: 0;
  width: 112px;
  height: 72px;
  background-color: var(--c-surface-sunken);
  background-position: center;
  background-size: cover;
  border-radius: var(--c-radius-control);
}

/* ---------------- 分页 ---------------- */
.pager {
  display: flex;
  gap: var(--c-space-2);
  align-items: center;
  justify-content: space-between;
  padding: var(--c-space-2) var(--c-card-pad);
  border-top: 1px solid var(--c-border);
}

.pager__total {
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
}

/* ---------------- 侧栏 ---------------- */
.side {
  position: sticky;
  top: 88px;
  display: flex;
  flex-direction: column;
  gap: var(--c-gap);
}

.sidecard {
  padding: var(--c-card-pad);
}

.sidecard__title {
  font-size: var(--c-font-card-sm);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
}

.sidecat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: var(--c-gap-tight);
}

.sidecat button {
  width: 100%;
  height: 36px;
  padding: 0 var(--c-space-1);
  font-size: var(--c-font-body);
  color: var(--c-text-body);
  text-align: left;
  cursor: pointer;
  background: none;
  border: none;
  border-radius: var(--c-radius-control);
  transition:
    color var(--duration-fast) ease,
    background-color var(--duration-fast) ease;
}

.sidecat button:hover {
  color: var(--c-primary);
  background-color: var(--c-primary-soft);
}

.sidecat button.is-active {
  font-weight: 600;
  color: var(--c-primary);
  background-color: var(--c-primary-soft);
}

/* CTA：去掉蓝色渐变，改浅灰底 + 发丝边，跟整页同一材质 */
.sidecard--cta {
  background-color: #f9fafb;
  box-shadow: none;
  border: 1px solid var(--c-border);
}

.sidecard__text {
  margin-top: var(--c-space-1);
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  color: var(--c-text-body);
}

/* 侧栏的「写一篇帖子」是页头主 CTA 的重复入口，这里降级成卡片底部的行动条：
   不加底色、不用实心块，只靠分隔线 + 右侧箭头表达「可进入」，避免一屏两个同色主按钮。
   整行可点（width:100% + 上下 padding），触达面积比 14px 文字链接大得多。 */
.sidecard__more {
  display: flex;
  gap: var(--c-space-1);
  align-items: center;
  justify-content: space-between;
  width: 100%;
  margin-top: var(--c-gap-tight);
  padding: 12px 0 2px;
  font-size: var(--c-font-body);
  font-weight: 500;
  color: var(--c-primary);
  cursor: pointer;
  background: none;
  border: 0;
  border-top: 1px solid var(--c-border);
}

.sidecard__more:hover {
  color: var(--c-primary-deep);
}

.sidecard__more-icon {
  font-size: 13px;
  transition: transform var(--duration-fast) ease;
}

.sidecard__more:hover .sidecard__more-icon {
  transform: translateX(3px);
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 1080px) {
  .community__body {
    grid-template-columns: minmax(0, 1fr);
  }

  .side {
    position: static;
    flex-direction: row;
  }

  .sidecard {
    flex: 1;
  }
}

@media (max-width: 768px) {
  .c-page-head {
    flex-direction: column;
    align-items: stretch;
    gap: var(--c-gap-tight);
  }

  /* 手机上主操作收紧到左栏宽度，不再横占一整条，把首屏留给内容 */
  .community__cta {
    align-self: flex-start;
    width: auto;
    padding: 0 var(--c-space-2);
  }

  .toolbar {
    gap: var(--c-space-1);
    padding: var(--c-space-2);
  }

  .toolbar__search {
    flex: 1 1 100%;
  }

  .post__meta {
    gap: var(--c-space-1);
  }

  /* chips 一行横滑，避免折成三层把列表挤下去 */
  .chips {
    flex-wrap: nowrap;
    padding-bottom: 4px;
    overflow-x: auto;
    scrollbar-width: none;
  }

  .chips::-webkit-scrollbar {
    display: none;
  }

  .chip {
    flex-shrink: 0;
  }

  .post {
    gap: var(--c-space-1);
  }

  .post__title {
    display: -webkit-box;
    overflow: hidden;
    font-size: var(--c-font-card-sm);
    white-space: normal;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }

  .post__excerpt {
    display: -webkit-box;
    overflow: hidden;
    white-space: normal;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }

  .post__thumb {
    width: 88px;
    height: 64px;
  }

  .side {
    flex-direction: column;
  }

  .pager {
    flex-direction: column;
    gap: var(--c-space-1);
    align-items: flex-start;
  }
}

@media (prefers-reduced-motion: reduce) {
  .post,
  .chip {
    transition: none;
  }
}
</style>
