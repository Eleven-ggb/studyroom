<script setup>
/**
 * C 端全局布局
 *
 * 顶栏三段式：品牌 / 主导航 / 账号区。
 *   · 导航高亮按「路径前缀」判定，详情页（/rooms/3、/community/9…）由父级菜单接管，
 *     不依赖 router-link-active，避免 / 通配所有路径导致「只有首页亮」。
 *   · 账号区按登录态切换：未登录 → 登录 / 注册；已登录 → 头像 + 昵称 + 下拉。
 *   · <768px 主导航收进汉堡抽屉，账号区保留在顶栏。
 */
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowDown, SwitchButton, Tickets, User } from '@element-plus/icons-vue'

import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

/** 移动端抽屉开关 */
const menuOpen = ref(false)
/** 页面滚动后给顶栏补一层阴影，避免白底与白卡片糊在一起 */
const scrolled = ref(false)

/** 顶栏头像：优先用户头像，否则用昵称首字 */
const avatar = computed(() => userStore.userInfo?.avatar || '')
const initial = computed(() => (userStore.displayName || '我').slice(0, 1))

/**
 * 主导航（顺序即视觉顺序，不可调整）
 *   path   —— 一级入口
 *   alias  —— 兼容旧链接 / 语义化路径，参与高亮判定
 */
const navs = [
  { label: '首页', path: '/', alias: ['/home'], exact: true },
  { label: '自习室', path: '/rooms' },
  { label: '自习室资讯', path: '/news' },
  { label: '交流论坛', path: '/community', alias: ['/posts'] },
  { label: '反馈中心', path: '/feedback' },
  { label: '公告信息', path: '/announcements' },
]

/**
 * 当前路由是否命中该菜单
 * 支持子路径：/rooms/12 → 自习室；/posts/12 → 交流论坛；/news/3 → 自习室资讯
 * @param {{ path:string, alias?:string[], exact?:boolean }} item
 * @returns {boolean}
 */
function isActive(item) {
  const current = route.path.replace(/\/+$/, '') || '/'
  const bases = [item.path, ...(item.alias || [])]

  return bases.some((base) => {
    const target = base.replace(/\/+$/, '') || '/'
    if (target === '/') return item.exact ? current === '/' : false
    return current === target || current.startsWith(`${target}/`)
  })
}

function navigate(item) {
  menuOpen.value = false
  if (route.path !== item.path) router.push(item.path)
}

function toLogin() {
  menuOpen.value = false
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

/**
 * 账号下拉
 * @param {'profile'|'reservation'|'logout'} command
 */
async function handleUserCommand(command) {
  if (command === 'profile') {
    router.push('/profile')
    return
  }
  if (command === 'reservation') {
    router.push({ path: '/profile', query: { tab: 'reservation' } })
    return
  }
  if (command === 'logout') await handleLogout()
}

/**
 * C04 退出登录：服务端递增 tokenVersion，再清本地。
 * 首页停留时 push 无效，直接刷新让所有组件回到未登录初态。
 */
async function handleLogout() {
  menuOpen.value = false
  await userStore.logout()
  ElMessage.success('已退出登录')
  if (route.path === '/') window.location.reload()
  else router.replace('/')
}

function onScroll() {
  scrolled.value = window.scrollY > 4
}

/** 路由变化即收起抽屉，避免返回时抽屉残留 */
watch(
  () => route.fullPath,
  () => {
    menuOpen.value = false
  },
)

onMounted(() => {
  // 刷新后 Pinia 为空，用 token 换一次用户信息，顶栏才不会显示「我的账号」
  if (userStore.isLoggedIn && !userStore.userInfo) userStore.fetchProfile()
  window.addEventListener('scroll', onScroll, { passive: true })
  onScroll()
})

onBeforeUnmount(() => window.removeEventListener('scroll', onScroll))
</script>

<template>
  <div class="c-layout">
    <header class="c-header" :class="{ 'is-scrolled': scrolled }">
      <div class="c-header__inner container">
        <a class="brand" href="/" @click.prevent="router.push('/')">
          <span class="brand__mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
          <span class="brand__text">
            自习室
            <em>STUDY ROOM</em>
          </span>
        </a>

        <nav class="c-nav" aria-label="主导航">
          <RouterLink
            v-for="item in navs"
            :key="item.path"
            :to="item.path"
            class="c-nav__item"
            :class="{ 'is-active': isActive(item) }"
            :aria-current="isActive(item) ? 'page' : undefined"
            @click="menuOpen = false"
          >
            {{ item.label }}
          </RouterLink>
        </nav>

        <div class="c-header__actions">
          <template v-if="userStore.isLoggedIn">
            <el-dropdown trigger="click" placement="bottom-end" @command="handleUserCommand">
              <button class="c-user" type="button" aria-label="账号菜单">
                <span class="c-user__avatar">
                  <img v-if="avatar" :src="avatar" :alt="userStore.displayName" />
                  <template v-else>{{ initial }}</template>
                </span>
                <span class="c-user__name">{{ userStore.displayName }}</span>
                <el-icon class="c-user__caret"><ArrowDown /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">
                    <el-icon><User /></el-icon>个人中心
                  </el-dropdown-item>
                  <el-dropdown-item command="reservation">
                    <el-icon><Tickets /></el-icon>我的预约
                  </el-dropdown-item>
                  <el-dropdown-item command="logout" divided>
                    <el-icon><SwitchButton /></el-icon>退出登录
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <button class="c-login" type="button" @click="toLogin">登录 / 注册</button>
          </template>
        </div>

        <button
          class="c-burger"
          type="button"
          aria-label="打开菜单"
          :aria-expanded="menuOpen"
          @click="menuOpen = true"
        >
          <span></span><span></span><span></span>
        </button>
      </div>
    </header>

    <main class="c-main">
      <div class="c-main__inner container">
        <router-view />
      </div>
    </main>

    <footer class="c-footer">
      <div class="c-footer__inner container">
        <p>自习室预约选座系统</p>
        <p class="c-footer__meta">安静学习，从选对一个座位开始</p>
      </div>
    </footer>

    <!-- 移动端导航：抽屉 -->
    <el-drawer
      v-model="menuOpen"
      direction="rtl"
      size="82%"
      :with-header="false"
      class="c-drawer"
      append-to-body
    >
      <div class="c-drawer__head">
        <span class="brand">
          <span class="brand__mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
          <span class="brand__text">
            自习室
            <em>STUDY ROOM</em>
          </span>
        </span>
        <button class="c-drawer__close" type="button" aria-label="关闭菜单" @click="menuOpen = false">
          <span></span><span></span>
        </button>
      </div>

      <nav class="c-drawer__nav" aria-label="移动端导航">
        <RouterLink
          v-for="(item, index) in navs"
          :key="item.path"
          :to="item.path"
          class="c-drawer__item"
          :class="{ 'is-active': isActive(item) }"
          @click="menuOpen = false"
        >
          <em class="c-drawer__index">{{ String(index + 1).padStart(2, '0') }}</em>
          <span class="c-drawer__label">{{ item.label }}</span>
          <span class="c-drawer__arrow" aria-hidden="true">›</span>
        </RouterLink>
      </nav>

      <div class="c-drawer__foot">
        <template v-if="userStore.isLoggedIn">
          <div class="c-drawer__who">
            <span class="c-user__avatar">{{ initial }}</span>
            <span class="c-drawer__who-name">{{ userStore.displayName }}</span>
          </div>
          <div class="c-drawer__links">
            <RouterLink to="/profile" class="c-drawer__link" @click="menuOpen = false">个人中心</RouterLink>
            <RouterLink
              :to="{ path: '/profile', query: { tab: 'reservation' } }"
              class="c-drawer__link"
              @click="menuOpen = false"
            >
              我的预约
            </RouterLink>
          </div>
          <el-button round class="c-drawer__btn" @click="handleLogout">退出登录</el-button>
        </template>
        <el-button v-else type="primary" round class="c-drawer__btn" @click="toLogin">
          登录 / 注册
        </el-button>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.c-layout {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  /* C 端页面底：比后台的 #F5F7FA 再深一档，白卡片边界更清楚 */
  background-color: var(--c-page-bg, #f3f4f6);
}

/* ---------------- 顶部导航：纯白 + 2px 下划线 ---------------- */
.c-header {
  position: sticky;
  top: 0;
  z-index: 20;
  background-color: var(--card-bg);
  border-bottom: 1px solid var(--border-color);
  transition: box-shadow var(--duration-fast) ease;
}

.c-header.is-scrolled {
  box-shadow: 0 1px 8px rgba(15, 23, 42, 0.05);
}

.c-header__inner {
  display: flex;
  align-items: center;
  gap: 32px;
  height: var(--header-height);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  color: inherit;
  text-decoration: none;
}

.brand__mark {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 2.5px;
  width: 32px;
  height: 32px;
  padding: 7px;
  background-color: var(--color-primary);
  border-radius: var(--radius);
}

.brand__mark i {
  display: block;
  background-color: #fff;
  border-radius: 1.5px;
}

.brand__mark i:nth-child(2),
.brand__mark i:nth-child(3) {
  opacity: 0.5;
}

.brand__text {
  display: flex;
  flex-direction: column;
  font-size: 17px;
  font-weight: 600;
  line-height: 1.15;
  letter-spacing: 0.01em;
  color: var(--text-main);
}

.brand__text em {
  font-family: var(--font-mono);
  font-size: 10px;
  font-style: normal;
  font-weight: 400;
  letter-spacing: 0.18em;
  color: var(--text-muted);
}

/* ---------------- 主导航 ---------------- */
.c-nav {
  display: flex;
  align-items: stretch;
  align-self: stretch;
  gap: 4px;
  flex: 1;
  min-width: 0;
}

.c-nav__item {
  position: relative;
  display: inline-flex;
  align-items: center;
  padding: 0 14px;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-secondary, #4b5563);
  white-space: nowrap;
  text-decoration: none;
  transition: color var(--duration-fast) ease;
}

/* 悬停只借主色，不加底色 */
.c-nav__item:hover {
  color: var(--color-primary);
}

.c-nav__item:focus-visible {
  outline: 2px solid rgba(22, 119, 255, 0.45);
  outline-offset: -3px;
  border-radius: var(--radius-sm);
}

/* 激活态：主色文字 + 底部 2px 主色下划线，无背景 */
.c-nav__item::after {
  content: '';
  position: absolute;
  right: 14px;
  bottom: -1px;
  left: 14px;
  height: 2px;
  background-color: var(--color-primary);
  border-radius: 2px 2px 0 0;
  transform: scaleX(0);
  transform-origin: center;
  transition: transform var(--duration-fast) var(--ease-out);
}

.c-nav__item.is-active {
  font-weight: 600;
  color: var(--color-primary);
}

.c-nav__item.is-active::after {
  transform: scaleX(1);
}

/* ---------------- 账号区 ---------------- */
.c-header__actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.c-login {
  padding: 8px 12px;
  font-size: 14px;
  font-weight: 500;
  color: var(--color-primary);
  background: none;
  border: none;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: color var(--duration-fast) ease;
}

.c-login:hover {
  color: var(--color-primary-deep);
  text-decoration: underline;
  text-underline-offset: 4px;
}

.c-login:focus-visible {
  outline: 2px solid rgba(22, 119, 255, 0.45);
  outline-offset: 0;
}

.c-user {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px 4px 4px;
  color: var(--text-main);
  background: none;
  border: none;
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition: background-color var(--duration-fast) ease;
}

.c-user:hover {
  background-color: #f5f7fa;
}

.c-user__caret {
  font-size: 12px;
  color: #9ca3af;
  transition: transform var(--duration-fast) ease;
}

.c-user:hover .c-user__caret {
  color: var(--color-primary);
}

.c-user__avatar {
  display: grid;
  flex-shrink: 0;
  width: 30px;
  height: 30px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: #fff;
  background-color: var(--color-primary);
  border-radius: 50%;
  place-items: center;
}

.c-user__avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.c-user__name {
  max-width: 96px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.c-burger {
  display: none;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  width: 40px;
  height: 40px;
  padding: 0 9px;
  background: none;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.c-burger span {
  display: block;
  height: 2px;
  background-color: var(--text-main);
  border-radius: 2px;
}

.c-burger:focus-visible {
  outline: 2px solid rgba(22, 119, 255, 0.45);
  outline-offset: 2px;
}

/* ---------------- 内容区 ---------------- */
.c-main {
  flex: 1;
}

/* 内容区：三处 container 的水平内边距统一为 24px（C 端规范），
   比 index.css 里后台用的 16px 宽一档，列表页左右才不贴边 */
.c-main__inner {
  padding-top: 24px;
  padding-bottom: 56px;
}

.c-header__inner,
.c-main__inner,
.c-footer__inner {
  padding-right: var(--c-gutter, 24px);
  padding-left: var(--c-gutter, 24px);
}

/* ---------------- 页脚 ---------------- */
.c-footer {
  background-color: var(--card-bg);
  border-top: 1px solid var(--border-color);
}

.c-footer__inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-top: 20px;
  padding-bottom: 20px;
  font-size: 14px;
  color: var(--text-muted);
}

.c-footer__meta {
  font-family: var(--font-mono);
  font-size: 12px;
  letter-spacing: 0.02em;
}

/* ---------------- 抽屉 ---------------- */
.c-drawer__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border-color);
}

.c-drawer__close {
  position: relative;
  width: 40px;
  height: 40px;
  background: none;
  border: none;
  cursor: pointer;
}

.c-drawer__close span {
  position: absolute;
  top: 50%;
  left: 10px;
  width: 20px;
  height: 2px;
  background-color: var(--text-main);
  border-radius: 2px;
}

.c-drawer__close span:first-child {
  transform: rotate(45deg);
}

.c-drawer__close span:last-child {
  transform: rotate(-45deg);
}

.c-drawer__nav {
  display: flex;
  flex-direction: column;
  padding: 8px 0;
}

.c-drawer__item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 52px;
  padding: 0 20px;
  font-size: 16px;
  color: var(--text-main);
  text-decoration: none;
  transition: background-color var(--duration-fast) ease;
}

.c-drawer__index {
  font-family: var(--font-mono);
  font-size: 12px;
  font-style: normal;
  letter-spacing: 0.06em;
  color: #c3cdda;
}

.c-drawer__label {
  flex: 1;
}

.c-drawer__arrow {
  font-size: 17px;
  color: #c3cdda;
}

.c-drawer__item.is-active {
  font-weight: 600;
  color: var(--color-primary);
  background-color: #f5f9ff;
}

.c-drawer__item.is-active .c-drawer__index,
.c-drawer__item.is-active .c-drawer__arrow {
  color: var(--color-primary);
}

.c-drawer__foot {
  padding: 16px 20px 20px;
  margin-top: 8px;
  border-top: 1px solid var(--border-color);
}

.c-drawer__who {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
}

.c-drawer__who-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.c-drawer__links {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.c-drawer__link {
  flex: 1;
  padding: 8px 0;
  font-size: 14px;
  color: var(--text-secondary, #4b5563);
  text-align: center;
  text-decoration: none;
  background-color: #f7f9fc;
  border-radius: var(--radius-sm);
}

.c-drawer__link:hover {
  color: var(--color-primary);
}

.c-drawer__btn {
  width: 100%;
}

/* ---------------- 断点 ---------------- */
@media (max-width: 1024px) {
  .c-header__inner {
    gap: 16px;
  }

  .c-nav {
    gap: 0;
  }

  .c-nav__item {
    padding: 0 10px;
    font-size: 14px;
  }

  .c-nav__item::after {
    right: 10px;
    left: 10px;
  }

  .c-user__name {
    display: none;
  }
}

/* <768px：主导航收进抽屉，账号区保留 */
@media (max-width: 768px) {
  .c-header__inner {
    height: 56px;
    gap: 10px;
  }

  .brand {
    margin-right: auto;
  }

  .brand__text {
    font-size: 16px;
  }

  .c-nav {
    display: none;
  }

  .c-header__actions {
    margin-left: 0;
  }

  .c-login {
    padding: 8px 6px;
    font-size: 14px;
  }

  .c-burger {
    display: flex;
  }

  .c-main__inner {
    padding-top: 16px;
    padding-bottom: 32px;
  }

  .c-footer__inner {
    flex-direction: column;
    align-items: flex-start;
    gap: 4px;
    padding-top: 16px;
    padding-bottom: 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .c-nav__item::after {
    transition: none;
  }
}
</style>

<!-- 抽屉挂载到 body，抽屉内链接的样式需要非 scoped 兜底 -->
<style>
.c-drawer .el-drawer__body {
  display: flex;
  flex-direction: column;
  padding: 0;
}

.c-drawer .el-drawer__body > .c-drawer__nav {
  flex: 1;
  overflow-y: auto;
}
</style>
