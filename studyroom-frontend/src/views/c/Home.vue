<script setup>
/**
 * C 端首页
 *
 * 数据全部走真实接口：
 *   轮播 C08 /banners · 公告 C18 /announcements · 资讯 C20 /news?sort=viewCount
 *   帖子 C22 /posts?sort=hot
 * 公告 / 资讯 / 帖子均跳转到各自的详情页，首页只做聚合与入口。
 */
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'

import { getAnnouncements, getNewsList, getPosts } from '@/api/community'
import { getBanners } from '@/api/portal'
import { bannerTone, pad2 } from '@/utils/display'
import { dateTimeFormat } from '@/utils/time'

const router = useRouter()

const banners = ref([])
const announcements = ref([])
const hotNews = ref([])
const hotPosts = ref([])

/** 各区块独立 loading，互不阻塞 */
const loading = reactive({ banners: true, notices: true, news: true, posts: true })
/** 图片加载失败的 banner，改用渐变底 + 品牌文案兜底 */
const brokenBanners = reactive({})

/** 轮播点击：有外链开新窗，没有则去自习室列表 */
function openBanner(item) {
  if (item.linkUrl) {
    window.open(item.linkUrl, '_blank', 'noopener')
    return
  }
  router.push('/rooms')
}

function onImageError(item) {
  brokenBanners[item.id] = true
}

async function loadBanners() {
  try {
    const list = await getBanners()
    banners.value = Array.isArray(list) ? list : []
  } catch {
    banners.value = []
  } finally {
    loading.banners = false
  }
}

async function loadAnnouncements() {
  try {
    const data = await getAnnouncements({ page: 1, pageSize: 5, sort: 'publishTime', order: 'desc' })
    announcements.value = data?.rows || []
  } catch {
    announcements.value = []
  } finally {
    loading.notices = false
  }
}

async function loadNews() {
  try {
    const data = await getNewsList({ sort: 'viewCount', order: 'desc', page: 1, pageSize: 6 })
    hotNews.value = data?.rows || []
  } catch {
    hotNews.value = []
  } finally {
    loading.news = false
  }
}

async function loadPosts() {
  try {
    const data = await getPosts({ sort: 'hot', order: 'desc', page: 1, pageSize: 6 })
    hotPosts.value = data?.rows || []
  } catch {
    hotPosts.value = []
  } finally {
    loading.posts = false
  }
}

onMounted(() => {
  // 四个区块并行加载：任一失败只影响自己那块
  loadBanners()
  loadAnnouncements()
  loadNews()
  loadPosts()
})

/** 公告条只展示最新一条 */
const latestNotice = () => announcements.value[0] || null
</script>

<template>
  <div class="home">
    <!-- 轮播：C08 -->
    <section class="banner">
      <el-carousel
        v-if="banners.length"
        height="320px"
        :interval="5200"
        arrow="never"
        indicator-position="inside"
      >
        <el-carousel-item v-for="(item, index) in banners" :key="item.id">
          <div class="slide" :class="`slide--${bannerTone(index)}`" @click="openBanner(item)">
            <img
              v-if="!brokenBanners[item.id]"
              class="slide__img"
              :src="item.imageUrl"
              :alt="`轮播图 ${index + 1}`"
              @error="onImageError(item)"
            />

            <div v-else class="slide__body">
              <span class="slide__tag">推荐 {{ pad2(index + 1) }}</span>
              <h1 class="slide__title">安静学习<br />从一个座位开始</h1>
              <p class="slide__desc">在线选座、按时段预约，把时间留给真正重要的事。</p>
              <el-button class="slide__cta" round @click.stop="router.push('/rooms')">立即选座</el-button>
            </div>

            <span class="slide__no">{{ pad2(index + 1) }} <em>/ {{ pad2(banners.length) }}</em></span>
            <span v-if="item.linkUrl" class="slide__link">查看活动 ›</span>
          </div>
        </el-carousel-item>
      </el-carousel>

      <!-- 无轮播数据时的静态头图，避免首屏出现空洞 -->
      <div v-else class="hero">
        <p class="hero__eyebrow">STUDY ROOM</p>
        <h1 class="hero__title">安静学习，从一个座位开始</h1>
        <p class="hero__desc">在线选座、按时段预约，把时间留给真正重要的事。</p>
        <el-button class="slide__cta" round @click="router.push('/rooms')">立即选座</el-button>
      </div>
    </section>

    <!-- 公告：C18 -->
    <section class="notice">
      <span class="notice__badge">公告</span>
      <template v-if="latestNotice()">
        <button
          class="notice__text"
          type="button"
          @click="router.push(`/announcements/${latestNotice().id}`)"
        >
          {{ latestNotice().title }}
        </button>
        <span class="notice__date">{{ dateTimeFormat(latestNotice().publishTime, 'MM-DD') }}</span>
        <button class="notice__more" type="button" @click="router.push('/announcements')">查看全部 ›</button>
      </template>
      <span v-else-if="loading.notices" class="notice__text notice__text--muted">公告加载中…</span>
      <span v-else class="notice__text notice__text--muted">暂无公告</span>
    </section>

    <!-- 热门资讯 / 热门帖子 -->
    <div class="columns">
      <section v-loading="loading.news" class="panel">
        <header class="panel__head">
          <h2 class="panel__title">热门资讯</h2>
          <button class="panel__more" type="button" @click="router.push('/news')">更多 ›</button>
        </header>

        <ul v-if="hotNews.length" class="rank">
          <li v-for="(item, index) in hotNews" :key="item.id" class="rank__row">
            <span class="rank__index" :class="{ 'is-top': index < 3 }">{{ index + 1 }}</span>
            <button class="rank__title" type="button" @click="router.push(`/news/${item.id}`)">
              {{ item.title }}
            </button>
            <span class="rank__meta">{{ item.viewCount ?? 0 }} 次阅读</span>
          </li>
        </ul>

        <el-empty v-else-if="!loading.news" description="暂无资讯" :image-size="72" />
      </section>

      <section v-loading="loading.posts" class="panel">
        <header class="panel__head">
          <h2 class="panel__title">热门帖子</h2>
          <button class="panel__more" type="button" @click="router.push('/community')">更多 ›</button>
        </header>

        <ul v-if="hotPosts.length" class="rank">
          <li v-for="(item, index) in hotPosts" :key="item.id" class="rank__row">
            <span class="rank__index" :class="{ 'is-top': index < 3 }">{{ index + 1 }}</span>
            <button class="rank__title" type="button" @click="router.push(`/community/${item.id}`)">
              {{ item.title }}
            </button>
            <span class="rank__meta">{{ item.commentCount ?? 0 }} 条评论</span>
          </li>
        </ul>

        <el-empty v-else-if="!loading.posts" description="暂无帖子" :image-size="72" />
      </section>
    </div>
  </div>
</template>

<style scoped>
.home {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ---------------- 轮播 ---------------- */
.banner {
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.banner :deep(.el-carousel__indicators) {
  bottom: 14px;
  left: 32px;
  transform: none;
}

.banner :deep(.el-carousel__indicator) {
  padding: 6px 3px;
}

.banner :deep(.el-carousel__button) {
  width: 6px;
  height: 6px;
  background-color: rgba(255, 255, 255, 0.45);
  border-radius: 3px;
  opacity: 1;
  transition: width var(--duration-base) var(--ease-out), background-color var(--duration-base) ease;
}

.banner :deep(.el-carousel__indicator.is-active .el-carousel__button) {
  width: 22px;
  background-color: #fff;
}

.slide {
  position: relative;
  display: flex;
  align-items: center;
  height: 100%;
  padding: 40px 48px;
  overflow: hidden;
  color: #fff;
  cursor: pointer;
}

.slide::after {
  content: '';
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(255, 255, 255, 0.14) 1px, transparent 1px);
  background-size: 22px 22px;
  mask-image: linear-gradient(100deg, transparent 30%, #000 100%);
  pointer-events: none;
}

.slide--deep {
  background-image: linear-gradient(112deg, #0b3fb8 0%, #1677ff 58%, #4096ff 100%);
}

.slide--sky {
  background-image: linear-gradient(112deg, #0958d9 0%, #1677ff 45%, #69b1ff 100%);
}

.slide--ink {
  background-image: linear-gradient(112deg, #0b1b33 0%, #10336b 55%, #1d5bd6 100%);
}

/* 真实轮播图：铺满 + 轻遮罩，保证角标可读 */
.slide__img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.slide__body {
  position: relative;
  z-index: 1;
  max-width: 560px;
}

.slide__tag {
  display: inline-block;
  padding: 3px 10px;
  font-size: 12px;
  letter-spacing: 0.08em;
  color: #fff;
  background-color: rgba(255, 255, 255, 0.18);
  border: 1px solid rgba(255, 255, 255, 0.3);
  border-radius: var(--radius-pill);
}

.slide__title {
  margin-top: 16px;
  font-size: 42px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.01em;
}

.slide__desc {
  margin-top: 12px;
  font-size: 14px;
  color: rgba(255, 255, 255, 0.82);
}

.slide__cta {
  height: 40px;
  margin-top: 26px;
  padding: 0 24px;
  font-weight: 600;
  color: var(--color-primary-deep);
  background-color: #fff;
  border-color: #fff;
}

.slide__cta:hover {
  color: var(--color-primary-deep);
  background-color: #eaf2ff;
  border-color: #eaf2ff;
}

.slide__no {
  position: absolute;
  right: 48px;
  bottom: 38px;
  z-index: 1;
  font-family: var(--font-mono);
  font-size: 30px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: rgba(255, 255, 255, 0.9);
}

.slide__no em {
  font-size: 14px;
  font-style: normal;
  color: rgba(255, 255, 255, 0.5);
}

.slide__link {
  position: absolute;
  top: 24px;
  right: 48px;
  z-index: 1;
  padding: 5px 14px;
  font-size: 14px;
  color: #fff;
  background-color: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.32);
  border-radius: var(--radius-pill);
}

/* 静态头图 */
.hero {
  padding: 56px 48px;
  color: #fff;
  background-image: linear-gradient(112deg, #0b3fb8 0%, #1677ff 58%, #4096ff 100%);
}

.hero__eyebrow {
  font-family: var(--font-mono);
  font-size: 12px;
  letter-spacing: 0.24em;
  color: rgba(255, 255, 255, 0.6);
}

.hero__title {
  margin-top: 12px;
  font-size: 40px;
  font-weight: 700;
  letter-spacing: -0.01em;
}

.hero__desc {
  margin-top: 10px;
  font-size: 14px;
  color: rgba(255, 255, 255, 0.8);
}

/* ---------------- 公告 ---------------- */
.notice {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 48px;
  padding: 0 18px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.notice__badge {
  flex-shrink: 0;
  padding: 2px 8px;
  font-size: 12px;
  font-weight: 600;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-sm);
}

.notice__text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  color: var(--text-main);
  text-align: left;
  white-space: nowrap;
  text-overflow: ellipsis;
  background: none;
  border: none;
  cursor: pointer;
}

.notice__text:hover {
  color: var(--color-primary);
}

.notice__text--muted {
  color: var(--text-muted);
  cursor: default;
}

.notice__date {
  flex-shrink: 0;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}

.notice__more {
  flex-shrink: 0;
  padding-left: 12px;
  font-size: 14px;
  color: var(--text-muted);
  background: none;
  border: none;
  border-left: 1px solid var(--border-color);
  cursor: pointer;
}

.notice__more:hover {
  color: var(--color-primary);
}

/* ---------------- 双栏榜单 ---------------- */
.columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.panel {
  min-width: 0;
  min-height: 260px;
  padding: 4px 20px 8px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 52px;
  border-bottom: 1px solid var(--border-color);
}

.panel__title {
  position: relative;
  padding-left: 11px;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-main);
}

.panel__title::before {
  content: '';
  position: absolute;
  top: 50%;
  left: 0;
  width: 3px;
  height: 14px;
  background-color: var(--color-primary);
  border-radius: 2px;
  transform: translateY(-50%);
}

.panel__more {
  font-size: 14px;
  color: var(--text-muted);
  background: none;
  border: none;
  cursor: pointer;
}

.panel__more:hover {
  color: var(--color-primary);
}

.rank__row {
  display: flex;
  align-items: center;
  gap: 12px;
  /* 行高跟着 15px 标题抬到 52：46 在放大字号后会让分隔线贴住文字下缘 */
  height: 52px;
  border-bottom: 1px solid #f1f3f6;
}

.rank__row:last-child {
  border-bottom: none;
}

.rank__index {
  flex-shrink: 0;
  width: 18px;
  font-family: var(--font-mono);
  font-size: 14px;
  color: #b6bec9;
  text-align: center;
}

.rank__index.is-top {
  font-weight: 600;
  color: var(--color-warning);
}

.rank__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  color: var(--text-main);
  text-align: left;
  white-space: nowrap;
  text-overflow: ellipsis;
  background: none;
  border: none;
  cursor: pointer;
  transition: color var(--duration-fast) ease;
}

.rank__title:hover {
  color: var(--color-primary);
}

.rank__meta {
  flex-shrink: 0;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 1024px) {
  .slide {
    padding: 32px 36px;
  }

  .slide__title {
    font-size: 32px;
  }

  .slide__no {
    right: 36px;
  }
}

@media (max-width: 768px) {
  .home {
    gap: 12px;
  }

  .banner :deep(.el-carousel__container) {
    height: 188px !important;
  }

  .banner :deep(.el-carousel__indicators) {
    display: none;
  }

  .slide {
    align-items: flex-start;
    padding: 24px 20px;
  }

  .slide__tag {
    padding: 2px 8px;
    font-size: 12px;
  }

  .slide__title {
    margin-top: 10px;
    font-size: 23px;
    line-height: 1.26;
  }

  .slide__desc {
    margin-top: 8px;
    font-size: 14px;
    line-height: 1.5;
  }

  .slide__cta {
    height: 34px;
    margin-top: 14px;
    padding: 0 18px;
    font-size: 14px;
  }

  .slide__no {
    right: 18px;
    bottom: 18px;
    font-size: 22px;
  }

  .slide__link {
    top: 14px;
    right: 14px;
    padding: 3px 10px;
    font-size: 12px;
  }

  .hero {
    padding: 30px 20px;
  }

  .hero__title {
    font-size: 23px;
  }

  .hero__desc {
    font-size: 14px;
  }

  .notice {
    gap: 8px;
    height: 44px;
    padding: 0 12px;
  }

  .notice__text {
    font-size: 14px;
  }

  .notice__date {
    display: none;
  }

  .notice__more {
    padding-left: 8px;
    font-size: 12px;
  }

  .columns {
    grid-template-columns: minmax(0, 1fr);
    gap: 12px;
  }

  .panel {
    min-height: 0;
    padding: 2px 14px 6px;
  }

  .panel__head {
    height: 46px;
  }

  .panel__title {
    font-size: 14px;
  }

  .rank__row {
    gap: 9px;
    height: 42px;
  }

  .rank__title {
    font-size: 14px;
  }

  .rank__meta {
    font-size: 12px;
  }
}
</style>
