<script setup>
/**
 * 帖子详情
 *
 * C24 GET /posts/{id}                 详情（带 token 时 liked 为当前用户状态）
 * C25 PUT /posts/{id}/like            目标状态幂等，前端乐观更新 + 防抖串行
 * C26 GET /posts/{id}/comments        评论列表
 * C27 POST /posts/{id}/comments       发表评论
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, ChatDotRound, Star, StarFilled, View } from '@element-plus/icons-vue'

import { createComment, getPostComments, getPostDetail, setPostLike } from '@/api/community'
import { useSystemStore } from '@/stores/system'
import { useUserStore } from '@/stores/user'
import { categoryTint } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

const route = useRoute()
const router = useRouter()
const systemStore = useSystemStore()
const userStore = useUserStore()

const postId = computed(() => Number(route.params.id))

const post = ref(null)
const loading = ref(false)
const loadError = ref('')

/* ---------------- 点赞 ---------------- */
const likeBusy = ref(false)
const pendingLike = ref(null)
const lastServer = reactive({ liked: false, likeCount: 0 })
let likeTimer = null
/** 乐观更新后按钮的弹跳效果，仅视觉 */
const likePop = ref(false)

/* ---------------- 评论 ---------------- */
const comments = ref([])
const commentTotal = ref(0)
const commentPage = ref(1)
const commentPageSize = ref(10)
const commentLoading = ref(false)
const draft = ref('')
const submitting = ref(false)

const images = computed(() => (Array.isArray(post.value?.images) ? post.value.images.filter(Boolean) : []))
const paragraphs = computed(() => {
  const text = post.value?.content || ''
  return text.split(/\n+/).map((item) => item.trim()).filter(Boolean)
})
const categoryName = computed(() => {
  const id = post.value?.categoryId
  return systemStore.postCategories.find((item) => item.id === id)?.name || '未分类'
})
const authorLabel = computed(() => `用户 ${String(post.value?.authorId ?? 0).padStart(4, '0')}`)

/* ==========================================================================
   数据加载
   ========================================================================== */

/** C24 */
async function loadPost() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await getPostDetail(postId.value)
    post.value = data
    lastServer.liked = Boolean(data?.liked)
    lastServer.likeCount = Number(data?.likeCount || 0)
  } catch (error) {
    // 3001：不存在或已删除
    loadError.value = error?.code === 3001 ? '这篇帖子不存在或已被删除' : '帖子加载失败，请稍后重试'
    post.value = null
  } finally {
    loading.value = false
  }
}

/** C26 */
async function loadComments() {
  commentLoading.value = true
  try {
    const data = await getPostComments(postId.value, {
      page: commentPage.value,
      pageSize: commentPageSize.value,
      sort: 'createTime',
      order: 'desc',
    })
    comments.value = Array.isArray(data?.rows) ? data.rows : []
    commentTotal.value = Number(data?.total || 0)
  } catch {
    comments.value = []
    commentTotal.value = 0
  } finally {
    commentLoading.value = false
  }
}

function changeCommentPage(next) {
  commentPage.value = next
  loadComments()
}

/* ==========================================================================
   点赞：立即响应 + 350ms 防抖 + 串行提交
   ========================================================================== */

/** 真正发请求：连续点击时只发最后一次的目标状态 */
async function flushLike() {
  if (likeBusy.value || pendingLike.value === null) return
  const target = pendingLike.value
  pendingLike.value = null
  likeBusy.value = true
  try {
    const result = await setPostLike(postId.value, target)
    // 以服务端返回为准（可能因幂等与本地估算不同）
    post.value.liked = Boolean(result?.liked)
    post.value.likeCount = Number(result?.likeCount ?? post.value.likeCount)
    lastServer.liked = post.value.liked
    lastServer.likeCount = post.value.likeCount
  } catch {
    // 失败回滚到最近一次服务端状态，避免 UI 撒谎
    if (post.value) {
      post.value.liked = lastServer.liked
      post.value.likeCount = lastServer.likeCount
    }
  } finally {
    likeBusy.value = false
    // 请求期间又点了，按最新目标再发一次
    if (pendingLike.value !== null) flushLike()
  }
}

function toggleLike() {
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (!post.value) return

  const next = !post.value.liked
  post.value.liked = next
  post.value.likeCount = Math.max(0, Number(post.value.likeCount || 0) + (next ? 1 : -1))
  likePop.value = true
  setTimeout(() => (likePop.value = false), 260)

  pendingLike.value = next
  clearTimeout(likeTimer)
  likeTimer = setTimeout(flushLike, 350)
}

/* ==========================================================================
   评论提交
   ========================================================================== */

async function submitComment() {
  if (submitting.value) return
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const content = draft.value.trim()
  if (!content) {
    ElMessage.warning('评论内容不能为空')
    return
  }

  submitting.value = true
  try {
    await createComment(postId.value, { content })
    ElMessage.success('评论已发表')
    draft.value = ''
    post.value.commentCount = Number(post.value.commentCount || 0) + 1
    commentPage.value = 1
    await loadComments()
  } catch {
    // 3001 / 401 已由拦截器提示
  } finally {
    submitting.value = false
  }
}

/* ==========================================================================
   生命周期
   ========================================================================== */

onMounted(() => {
  systemStore.fetchPostCategories()
  loadPost()
  loadComments()
})

onBeforeUnmount(() => {
  clearTimeout(likeTimer)
})
</script>

<template>
  <section class="detail">
    <button class="detail__back" type="button" @click="router.push('/community')">
      <el-icon><ArrowLeft /></el-icon>
      返回论坛
    </button>

    <div v-loading="loading" class="detail__main">
      <!-- 加载失败 / 已删除 -->
      <div v-if="loadError" class="state">
        <el-empty :description="loadError" :image-size="96">
          <el-button type="primary" @click="router.push('/community')">回到论坛</el-button>
        </el-empty>
      </div>

      <template v-else-if="post">
        <!-- 正文 -->
        <article class="article">
          <header class="article__head">
            <span class="article__cat" :class="categoryTint(categoryName)">{{ categoryName }}</span>
            <h1 class="article__title">{{ post.title }}</h1>
            <div class="article__meta">
              <span class="article__avatar" aria-hidden="true">
                {{ String(post.authorId ?? 0).slice(-2) }}
              </span>
              <span class="article__author">{{ authorLabel }}</span>
              <span>{{ dateTimeFormat(post.createTime) }}</span>
              <span class="article__stat"><el-icon><View /></el-icon>{{ post.viewCount ?? 0 }}</span>
            </div>
          </header>

          <div class="article__content">
            <p v-for="(text, index) in paragraphs" :key="index">{{ text }}</p>
          </div>

          <div v-if="images.length" class="gallery">
            <el-image
              v-for="(url, index) in images"
              :key="url"
              class="gallery__item"
              :src="url"
              :preview-src-list="images"
              :initial-index="index"
              preview-teleported
              hide-on-click-modal
              fit="cover"
              :alt="`帖子配图 ${index + 1}`"
            />
          </div>

          <footer class="article__foot">
            <button
              class="likebtn"
              :class="{ 'is-liked': post.liked, 'is-pop': likePop }"
              type="button"
              :aria-pressed="post.liked"
              :aria-label="post.liked ? '取消点赞' : '点赞'"
              @click="toggleLike"
            >
              <el-icon class="likebtn__icon">
                <StarFilled v-if="post.liked" />
                <Star v-else />
              </el-icon>
              <span>{{ post.liked ? '已赞' : '点赞' }}</span>
              <b>{{ post.likeCount ?? 0 }}</b>
            </button>
            <span class="article__hint">觉得有用就点个赞，作者会看到</span>
          </footer>
        </article>

        <!-- 评论 -->
        <section class="comments">
          <header class="comments__head">
            <h2 class="comments__title">
              评论
              <em>{{ commentTotal }}</em>
            </h2>
          </header>

          <div class="editor">
            <el-input
              v-model="draft"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              resize="none"
              :placeholder="userStore.isLoggedIn ? '说点什么，和楼友交流一下…' : '登录后即可发表评论'"
              :disabled="!userStore.isLoggedIn"
            />
            <div class="editor__foot">
              <span class="editor__tip">
                <el-icon><ChatDotRound /></el-icon>
                请友善发言，评论会被管理员审核
              </span>
              <el-button
                v-if="userStore.isLoggedIn"
                type="primary"
                :loading="submitting"
                :disabled="!draft.trim() || submitting"
                @click="submitComment"
              >
                发表评论
              </el-button>
              <el-button
                v-else
                type="primary"
                @click="router.push({ path: '/login', query: { redirect: route.fullPath } })"
              >
                登录后评论
              </el-button>
            </div>
          </div>

          <div v-loading="commentLoading" class="clist">
            <ul v-if="comments.length">
              <li v-for="item in comments" :key="item.id" class="comment">
                <span class="comment__avatar" aria-hidden="true">
                  {{ String(item.authorId ?? 0).slice(-2) }}
                </span>
                <div class="comment__body">
                  <div class="comment__meta">
                    <b>用户 {{ String(item.authorId ?? 0).padStart(4, '0') }}</b>
                    <span>{{ dateTimeFormat(item.createTime, 'MM-DD HH:mm') }}</span>
                  </div>
                  <p class="comment__text">{{ item.content }}</p>
                </div>
              </li>
            </ul>

            <el-empty
              v-else-if="!commentLoading"
              description="还没有评论，来说第一句吧"
              :image-size="80"
            />
          </div>

          <footer v-if="commentTotal > commentPageSize" class="comments__pager">
            <el-pagination
              v-model:current-page="commentPage"
              :page-size="commentPageSize"
              :total="commentTotal"
              layout="prev, pager, next"
              background
              small
              @current-change="changeCommentPage"
            />
          </footer>
        </section>
      </template>
    </div>
  </section>
</template>

<style scoped>
/* ==========================================================================
   帖子详情
   与列表页共用 c-tokens（12px 卡片圆角 / 24 的节奏 / 28 的字阶）。
   注意：顶部与底部的留白由 CLayout 的 .c-main 提供（24 / 56），
   这里不再叠加 padding —— 之前 24 叠 24 变成 48，是列表点进来的第一处跳变。
   ========================================================================== */
.detail {
  max-width: 860px;
  margin: 0 auto;
}

.detail__back {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  margin-bottom: var(--c-space-2);
  padding: 4px 0;
  font-size: var(--c-font-body);
  color: var(--c-text-sub);
  cursor: pointer;
  background: none;
  border: none;
  transition: color var(--duration-fast) ease;
}

.detail__back:hover {
  color: var(--c-primary);
}

.detail__main {
  min-height: 260px;
}

.state {
  padding: var(--c-space-5) 0;
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

/* ---------------- 正文 ---------------- */
.article {
  padding: var(--c-space-4);
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

.article__cat {
  display: inline-block;
  padding: 2px 8px;
  font-size: var(--c-font-tag);
  font-weight: 500;
  line-height: 1.6;
  color: var(--tag-fg, var(--c-primary));
  background-color: var(--tag-bg, var(--c-primary-soft));
  border-radius: var(--c-radius-tag);
}

.article__title {
  margin-top: var(--c-space-2);
  font-size: var(--c-font-h1);
  font-weight: 700;
  line-height: 1.4;
  letter-spacing: -0.02em;
  color: var(--c-text-h1);
  text-wrap: balance;
}

.article__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--c-space-1);
  align-items: center;
  margin-top: var(--c-space-2);
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

.article__avatar {
  display: grid;
  width: 24px;
  height: 24px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #fff;
  background: linear-gradient(135deg, var(--c-primary), #5ca0ff);
  border-radius: 50%;
  place-items: center;
}

.article__author {
  font-weight: 500;
  color: var(--c-text-card);
}

.article__stat {
  display: inline-flex;
  gap: 4px;
  align-items: center;
}

/* 正文 16px / 1.9：与资讯、公告的阅读区完全同规格，同一个人在同一天
   从资讯里点开帖子，字号不该跳。 */
.article__content {
  margin-top: var(--c-space-3);
  padding-top: var(--c-space-3);
  border-top: 1px solid var(--c-border-soft);
}

.article__content p {
  margin-bottom: var(--c-space-2);
  font-size: 16px;
  line-height: 1.9;
  color: var(--c-text-body);
  word-break: break-word;
}

.article__content p:last-child {
  margin-bottom: 0;
}

.gallery {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--c-space-1);
  margin-top: var(--c-space-2);
}

.gallery__item {
  width: 100%;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  cursor: zoom-in;
  background-color: var(--c-surface-sunken);
  border-radius: var(--c-radius-control);
}

.article__foot {
  display: flex;
  gap: var(--c-space-2);
  align-items: center;
  margin-top: var(--c-space-3);
  padding-top: var(--c-space-2);
  border-top: 1px solid var(--c-border-soft);
}

.likebtn {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 8px 16px;
  font-size: var(--c-font-body);
  font-weight: 500;
  color: var(--c-text-card);
  cursor: pointer;
  background-color: var(--c-surface-sunken);
  border: 1px solid transparent;
  border-radius: var(--c-radius-pill);
  transition:
    color var(--duration-fast) ease,
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease,
    transform 180ms var(--ease-out);
}

.likebtn:hover {
  color: var(--c-primary);
  background-color: var(--c-primary-soft);
  border-color: #cfe3ff;
}

.likebtn.is-liked {
  color: var(--c-primary);
  background-color: var(--c-primary-soft);
  border-color: #bcd8ff;
}

.likebtn.is-pop {
  transform: scale(1.06);
}

.likebtn__icon {
  font-size: 14px;
}

.likebtn b {
  font-family: var(--font-mono);
  font-size: var(--c-font-body);
  font-weight: 600;
}

.article__hint {
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
}

/* ---------------- 评论 ---------------- */
.comments {
  margin-top: var(--c-space-3);
  padding: var(--c-space-3);
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

.comments__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.comments__title {
  display: flex;
  gap: var(--c-space-1);
  align-items: baseline;
  font-size: var(--c-font-card);
  font-weight: 600;
  color: var(--c-text-card);
}

.comments__title em {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-style: normal;
  font-weight: 400;
  color: var(--c-text-meta);
}

.editor {
  margin-top: var(--c-space-2);
  padding: var(--c-space-2);
  background-color: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--c-radius-control);
  transition: border-color var(--duration-fast) ease;
}

.editor:focus-within {
  border-color: var(--c-primary);
}

.editor :deep(.el-textarea__inner) {
  padding: 4px 6px;
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  background-color: transparent;
  border: none;
  box-shadow: none;
}

.editor__foot {
  display: flex;
  gap: var(--c-space-1);
  align-items: center;
  justify-content: space-between;
  margin-top: var(--c-space-1);
}

.editor :deep(.el-button) {
  height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.editor__tip {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
}

.clist {
  min-height: 100px;
  margin-top: var(--c-space-1);
}

.comment {
  display: flex;
  gap: var(--c-space-2);
  padding: var(--c-space-2) 0;
  border-bottom: 1px solid var(--c-border-soft);
}

.comment:last-child {
  border-bottom: none;
}

.comment__avatar {
  display: grid;
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--c-text-sub);
  background-color: var(--c-surface-sunken);
  border-radius: 50%;
  place-items: center;
}

.comment__body {
  min-width: 0;
}

.comment__meta {
  display: flex;
  gap: var(--c-space-1);
  align-items: baseline;
}

.comment__meta b {
  font-size: var(--c-font-body);
  font-weight: 600;
  color: var(--c-text-card);
}

.comment__meta span {
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

.comment__text {
  margin-top: 4px;
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  color: var(--c-text-body);
  word-break: break-word;
}

.comments__pager {
  display: flex;
  justify-content: flex-end;
  padding-top: var(--c-space-2);
}

@media (max-width: 768px) {
  .article {
    padding: var(--c-card-pad);
  }

  .article__title {
    line-height: 1.45;
  }

  /* 正文 16 在 390 宽下每行约 20 字，是中文阅读的舒适区，不再降到 15 */
  .article__content p {
    line-height: 1.85;
  }

  .gallery {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .article__hint {
    display: none;
  }

  .comments {
    padding: var(--c-card-pad);
  }

  .editor__tip {
    display: none;
  }

  .editor__foot {
    justify-content: flex-end;
  }
}
</style>
