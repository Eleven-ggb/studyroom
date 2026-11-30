<script setup>
/**
 * B 端管理后台外壳
 *
 * 视觉定调：浅色工业风 SaaS —— 纯白侧栏 + 发丝描边，主蓝只标记「当前位置」与关键动作，
 * 数据层用等宽数字。记忆点 = 激活项的 3px 主色导轨 + 220↔64px 折叠动效。
 *
 * 布局要点：
 *   - 侧栏 position: sticky + height: 100vh，菜单区 flex:1 + min-height:0 自己滚动，
 *     页面主体滚动时侧栏不动；滚动条重绘为 4px 细条，不出现原生粗条。
 *   - 折叠状态存 localStorage，刷新后保持；宽度靠 CSS 变量 --sb-w 过渡，
 *     右侧 .admin-main 是 flex:1，宽度变化自动平滑重排（ECharts 由 ResizeObserver 接管）。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Avatar,
  Bell,
  Calendar,
  ChatDotRound,
  ChatLineSquare,
  Collection,
  Comment,
  DataBoard,
  Document,
  Expand,
  Fold,
  Grid,
  OfficeBuilding,
  Picture,
  Service,
  Setting,
  Tickets,
  User,
} from '@element-plus/icons-vue'

import { useAdminStore } from '@/stores/admin'
import { now } from '@/utils/time'

const route = useRoute()
const router = useRouter()
const adminStore = useAdminStore()

/** 一级直达项：与图二「首页」同构，不套分组，点击即跳转 */
const FIRST_ITEM = { label: '数据看板', path: '/admin/dashboard', icon: DataBoard }

/**
 * 侧栏分组：每组对应一个 el-sub-menu，children 与 router/index.js 的 /admin 子路由一一对应。
 * index 用 group:* 而不是路径，避免 sub-menu 点击触发路由跳转。
 */
const menuGroups = [
  {
    key: 'group:room',
    title: '自习室',
    icon: OfficeBuilding,
    children: [
      { label: '自习室管理', path: '/admin/rooms', icon: OfficeBuilding },
      { label: '预约管理', path: '/admin/reservations', icon: Calendar },
    ],
  },
  {
    key: 'group:content',
    title: '内容运营',
    icon: Collection,
    children: [
      { label: '帖子管理', path: '/admin/posts', icon: ChatLineSquare },
      { label: '评论管理', path: '/admin/comments', icon: ChatDotRound },
      { label: '资讯管理', path: '/admin/news', icon: Document },
      { label: '公告管理', path: '/admin/announcements', icon: Bell },
      { label: '轮播图管理', path: '/admin/banners', icon: Picture },
      { label: '分类管理', path: '/admin/categories', icon: Grid },
    ],
  },
  {
    key: 'group:ops',
    title: '运营支持',
    icon: Service,
    children: [
      { label: '用户管理', path: '/admin/users', icon: User },
      { label: '用户反馈', path: '/admin/feedbacks', icon: Comment },
    ],
  },
  {
    key: 'group:system',
    title: '系统信息管理',
    icon: Setting,
    children: [
      { label: '管理员管理', path: '/admin/admins', icon: Avatar },
      { label: '审计日志', path: '/admin/audit-logs', icon: Tickets },
    ],
  },
]

const pageTitle = computed(() => route.meta.title || '管理控制台')
const displayName = computed(() => adminStore.displayName || '系统管理员')
const initial = computed(() => displayName.value.slice(0, 1))

/** 座位管理等三级页面也点亮父级「自习室管理」 */
const activeMenu = computed(() => {
  if (route.path.startsWith('/admin/rooms')) return '/admin/rooms'
  if (route.path.startsWith('/admin/reservations')) return '/admin/reservations'
  return route.path
})

/** 当前路由落在哪个分组（手风琴只保留这一个展开） */
const activeGroupKey = computed(() => {
  const path = route.path
  const hit = menuGroups.find((g) =>
    g.children.some((c) => path === c.path || path.startsWith(`${c.path}/`))
  )
  return hit?.key || ''
})

/* ---------------- 手风琴：路由变化时同步「只展开当前分组」 ---------------- */

const menuRef = ref(null)

function syncOpenedGroup() {
  const menu = menuRef.value
  if (!menu) return
  // 折叠态下 sub-menu 走 popup，不需要内联展开，避免恢复展开时残留多个
  if (isCollapse.value) {
    menuGroups.forEach((g) => menu.close(g.key))
    return
  }
  menuGroups.forEach((g) => {
    if (g.key === activeGroupKey.value) menu.open(g.key)
    else menu.close(g.key)
  })
}

/**
 * 手风琴兜底：Element Plus 的 unique-opened 依赖内部 openedMenus 的同步更新，
 * 连续快速点击时可能留下多个展开项。这里在 open 事件里主动关闭其余分组。
 */
function handleGroupOpen(index) {
  if (!index || !String(index).startsWith('group:')) return
  menuGroups.forEach((g) => {
    if (g.key !== index) menuRef.value?.close(g.key)
  })
}

/* ---------------- 折叠状态：持久化 ---------------- */

const COLLAPSE_KEY = 'admin.sidebar.collapsed'
const isCollapse = ref(false)

function toggleCollapse() {
  isCollapse.value = !isCollapse.value
  try {
    localStorage.setItem(COLLAPSE_KEY, isCollapse.value ? '1' : '0')
  } catch {
    // 隐私模式写不进去时只影响「记住状态」，不影响折叠本身
  }
}

onMounted(() => {
  try {
    isCollapse.value = localStorage.getItem(COLLAPSE_KEY) === '1'
  } catch {
    isCollapse.value = false
  }
  // 首次进入：把当前路由所在分组展开（sub-menu 实例在子组件 mounted 时注册，故等一帧）
  nextTick(() => window.setTimeout(syncOpenedGroup, 0))
})

/* 路由切换 / 展开折叠切换后，重新对齐「只展开当前分组」 */
watch([() => route.path, () => isCollapse.value], () => nextTick(syncOpenedGroup), { flush: 'post' })

/* 内容区改为独立滚动后，路由切换需要手动回顶（整页滚动时由浏览器负责） */
const contentRef = ref(null)
watch(
  () => route.path,
  () => {
    if (contentRef.value) contentRef.value.scrollTop = 0
  },
  { flush: 'post' }
)

/* ---------------- 顶栏日期（走服务端时间，避免本机时钟偏差） ---------------- */

const WEEKDAYS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
const todayLabel = ref('')
let dateTimer = 0

function syncDate() {
  const d = now()
  todayLabel.value = `${d.format('YYYY-MM-DD')} ${WEEKDAYS[d.day()]}`
}

onMounted(() => {
  syncDate()
  // 跨零点时日期跟着变；一分钟一次的成本可以忽略
  dateTimer = window.setInterval(syncDate, 60 * 1000)
})

onBeforeUnmount(() => {
  if (dateTimer) window.clearInterval(dateTimer)
})

/* ---------------- 账号菜单 ---------------- */

function handleCommand(command) {
  if (command === 'password') {
    router.push('/admin/change-password')
    return
  }
  confirmLogout()
}

async function confirmLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录，确定继续？', '退出登录', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  adminStore.logout()
  ElMessage.success('已退出登录')
  await router.replace('/admin/login')
}
</script>

<template>
  <div
    class="admin admin-layout"
    :class="{ 'is-collapse': isCollapse }"
    :style="{ '--sb-w': isCollapse ? 'var(--sidebar-collapsed-width)' : 'var(--sidebar-width)' }"
  >
    <aside class="admin-side">
      <div class="admin-side__brand">
        <span class="admin-side__mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
        <span class="admin-side__name">
          自习室后台
          <em>ADMIN CONSOLE</em>
        </span>
      </div>

      <el-menu
        ref="menuRef"
        class="admin-menu"
        :default-active="activeMenu"
        :collapse="isCollapse"
        :collapse-transition="false"
        unique-opened
        router
        @open="handleGroupOpen"
      >
        <!-- 一级直达项 -->
        <el-menu-item :index="FIRST_ITEM.path">
          <el-icon class="admin-menu__icon"><component :is="FIRST_ITEM.icon" /></el-icon>
          <template #title>{{ FIRST_ITEM.label }}</template>
        </el-menu-item>

        <!-- 折叠组：手风琴，同时只展开一个 -->
        <el-sub-menu v-for="group in menuGroups" :key="group.key" :index="group.key">
          <template #title>
            <el-icon class="admin-menu__icon"><component :is="group.icon" /></el-icon>
            <span class="admin-menu__text">{{ group.title }}</span>
          </template>

          <el-menu-item v-for="item in group.children" :key="item.path" :index="item.path">
            <el-icon class="admin-menu__icon"><component :is="item.icon" /></el-icon>
            <template #title>{{ item.label }}</template>
          </el-menu-item>
        </el-sub-menu>
      </el-menu>

      <div class="admin-side__foot">
        <span class="admin-side__dot" aria-hidden="true"></span>
        <span class="admin-side__ver">v0.1 · 管理端</span>
      </div>
    </aside>

    <div class="admin-main">
      <header class="admin-header">
        <div class="admin-header__left">
          <button
            class="admin-toggle"
            type="button"
            :aria-label="isCollapse ? '展开侧边栏' : '收起侧边栏'"
            :aria-expanded="!isCollapse"
            :title="isCollapse ? '展开侧边栏' : '收起侧边栏'"
            @click="toggleCollapse"
          >
            <el-icon><Expand v-if="isCollapse" /><Fold v-else /></el-icon>
          </button>

          <el-breadcrumb separator="/" class="admin-header__crumb">
            <el-breadcrumb-item :to="{ path: '/admin/dashboard' }">管理后台</el-breadcrumb-item>
            <el-breadcrumb-item>{{ pageTitle }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>

        <div class="admin-header__right">
          <span class="admin-header__date">{{ todayLabel }}</span>
          <span class="admin-header__split" aria-hidden="true"></span>

          <el-dropdown trigger="click" @command="handleCommand">
            <button class="admin-header__user" type="button">
              <span class="admin-header__avatar" aria-hidden="true">{{ initial }}</span>
              <span class="admin-header__id">
                <b>{{ displayName }}</b>
                <i>管理员</i>
              </span>
              <svg class="admin-header__caret" viewBox="0 0 12 12" aria-hidden="true">
                <path d="M2.5 4.5 6 8l3.5-3.5" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" />
              </svg>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="password">修改密码</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main ref="contentRef" class="admin-content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-layout {
  display: flex;
  min-width: 1024px;
  /* 锁视口高度：纵向滚动交给 .admin-content。
     整页滚动时 fixed 遮罩/下拉会跟文档高度打架，内滚后顶栏与侧栏天然不动。 */
  height: 100vh;
  overflow: hidden;
  background-color: var(--app-bg);
}

/* ==========================================================================
   侧边栏：纯白 + 发丝边框，菜单区独立滚动
   ========================================================================== */
.admin-side {
  position: sticky;
  top: 0;
  z-index: 11;
  display: flex;
  flex: 0 0 var(--sb-w);
  flex-direction: column;
  width: var(--sb-w);
  height: 100vh;
  overflow: hidden;
  background-color: var(--admin-sidebar-bg);
  border-right: 1px solid var(--color-border);
  transition:
    width var(--duration-base) var(--ease-out),
    flex-basis var(--duration-base) var(--ease-out);
}

/* 品牌区：与顶栏同高，折叠后只留图形标记 */
.admin-side__brand {
  display: flex;
  flex-shrink: 0;
  gap: 10px;
  align-items: center;
  height: var(--header-height);
  padding: 0 16px;
  overflow: hidden;
  border-bottom: 1px solid #f1f3f6;
  transition: padding var(--duration-base) var(--ease-out);
}

.admin-side__mark {
  display: grid;
  flex-shrink: 0;
  grid-template-columns: repeat(2, 1fr);
  gap: 2.5px;
  width: 32px;
  height: 32px;
  padding: 7px;
  background-color: var(--color-primary);
  border-radius: 9px;
  box-shadow: 0 4px 10px rgba(22, 119, 255, 0.24);
  place-content: stretch;
}

.admin-side__mark i {
  display: block;
  background-color: #fff;
  border-radius: 1.5px;
}

.admin-side__mark i:nth-child(2),
.admin-side__mark i:nth-child(3) {
  opacity: 0.5;
}

.admin-side__name {
  display: flex;
  flex-direction: column;
  font-size: var(--font-size-md);
  font-weight: 600;
  line-height: 1.2;
  color: #111827;
  white-space: nowrap;
  transition: opacity 140ms ease;
}

.admin-side__name em {
  margin-top: 2px;
  font-family: var(--font-mono);
  font-size: 12px;
  font-style: normal;
  font-weight: 400;
  letter-spacing: 0.12em;
  color: #9ca3af;
}

.is-collapse .admin-side__brand {
  gap: 0;
  justify-content: center;
  padding: 0;
}

.is-collapse .admin-side__name {
  width: 0;
  opacity: 0;
}

/* ---------------- 菜单 ---------------- */
.admin-menu {
  --el-menu-bg-color: transparent;
  --el-menu-text-color: var(--admin-sidebar-text);
  --el-menu-active-color: var(--color-primary);
  --el-menu-hover-bg-color: var(--admin-sidebar-hover);
  --el-menu-item-height: 50px;
  --el-menu-sub-item-height: 44px;
  --el-menu-item-font-size: var(--font-size-base);
  --el-menu-base-level-padding: 12px;
  /* 二级缩进 = base + level-padding = 12 + 28 = 40px */
  --el-menu-level-padding: 28px;

  flex: 1 1 auto;
  min-height: 0; /* 关键：让 flex 子项可收缩，滚动条才会落在菜单区而不是整页 */
  padding: 10px 8px 16px;
  overflow-x: hidden;
  overflow-y: auto;
  border-right: none;
}

/* Chrome 121+ 一旦识别 scrollbar-width 就会忽略 ::-webkit-scrollbar，
   所以只在「不支持 webkit 伪元素」的浏览器（Firefox）里启用细滚动条属性。 */
@supports not selector(::-webkit-scrollbar) {
  .admin-menu {
    scrollbar-color: #d1d5db transparent;
    scrollbar-width: thin;
  }
}

/* 4px 细条：平时近乎融入白底（40% 透明度），鼠标进入菜单区加深。
   注：Chrome 的 ::-webkit-scrollbar 伪元素不随 hover 重算，故不用全透明，
   否则滑块会一直不可见、失去「可滚动」提示。 */
.admin-menu::-webkit-scrollbar {
  width: 4px;
  height: 4px;
}

.admin-menu::-webkit-scrollbar-track {
  background: transparent;
}

.admin-menu::-webkit-scrollbar-thumb {
  background-color: rgba(209, 213, 219, 0.4);
  border-radius: 999px;
}

.admin-menu:hover::-webkit-scrollbar-thumb {
  background-color: #d1d5db;
}

.admin-menu::-webkit-scrollbar-thumb:hover {
  background-color: #9ca3af;
}

.admin-menu:not(.el-menu--collapse) {
  width: 100%;
}

/* 一级「折叠组」标题：与菜单项同高同圆角，视觉上就是一行可展开的导航 */
.admin-menu :deep(.el-sub-menu__title) {
  position: relative;
  height: 50px;
  margin: 3px 0;
  padding: 0 12px !important;
  font-size: var(--font-size-base);
  font-weight: 500;
  line-height: 50px;
  color: var(--admin-sidebar-text);
  border-radius: var(--radius);
  transition: color var(--duration-fast) ease;
  background-color: transparent !important;
}

.admin-menu :deep(.el-sub-menu__title:hover) {
  color: var(--color-primary);
  background-color: transparent !important;
}

.admin-menu :deep(.el-sub-menu.is-active > .el-sub-menu__title) {
  font-weight: 500;
  color: var(--color-primary); 
  background-color: transparent !important;
}

.admin-menu :deep(.el-sub-menu__icon-arrow) {
  right: 12px;
  margin-top: -5px;
  font-size: 12px;
  color: #9ca3af;
}

.admin-menu :deep(.el-sub-menu.is-active > .el-sub-menu__title .el-sub-menu__icon-arrow) {
  color: var(--color-primary);
}

/* 展开的二级容器：保持纯白，不额外加缩进背景 */
.admin-menu :deep(.el-menu.el-menu--inline) {
  background-color: transparent;
}

.admin-menu :deep(.el-menu-item) {
  height: 50px;
  margin: 3px 0;
  padding: 0 12px !important;
  font-size: var(--font-size-base);
  line-height: 50px;
  color: var(--admin-sidebar-text);
  border-radius: var(--radius);
  transition:
    background-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

/* 二级项：文字缩进到 40px，浅蓝块仍与一级项同宽（与图二一致） */
.admin-menu :deep(.el-sub-menu .el-menu-item) {
  height: 44px;
  margin: 2px 0;
  padding: 0 12px 0 42px !important;
  font-size: var(--font-size-sm);
  line-height: 44px;
}

.admin-menu__icon {
  margin-right: 11px;
  font-size: 18px;
  color: inherit;
  transition: color var(--duration-fast) ease;
}

.admin-menu :deep(.el-sub-menu .el-menu-item .admin-menu__icon) {
  margin-right: 10px;
  font-size: 16px;
}

/* Hover：浅灰底 + 主色字 */
.admin-menu :deep(.el-menu-item:hover),
.admin-menu :deep(.el-menu-item:focus-visible) {
  color: var(--color-primary);
  background-color: var(--admin-sidebar-hover);
}

/* 激活：浅蓝底 + 主色加粗 + 左侧 3px 主色导轨 */
.admin-menu :deep(.el-menu-item.is-active) {
  position: relative;
  font-weight: 600;
  color: var(--color-primary);
  background-color: #e8f3ff !important;
}

.admin-menu :deep(.el-menu-item.is-active)::before {
  position: absolute;
  top: 50%;
  left: 0; /* 导轨贴激活块左缘，与图二一致（块高 40/46px、导轨 20px 居中，避开 8px 圆角） */
  width: 3px;
  height: 22px;
  content: '';
  background-color: var(--color-primary);
  border-radius: 0 3px 3px 0;
  transform: translateY(-50%);
}

/* 折叠态：文字与箭头全部收起，图标居中；点图标由 Element Plus 弹出 flyout 菜单 */
.admin-menu.el-menu--collapse {
  width: 100%;
  padding: 10px 6px 16px;
}

.admin-menu.el-menu--collapse :deep(.el-menu-item),
.admin-menu.el-menu--collapse :deep(.el-sub-menu__title) {
  padding: 0 !important;
  justify-content: center;
}

.admin-menu.el-menu--collapse :deep(.el-sub-menu__title > span),
.admin-menu.el-menu--collapse :deep(.el-menu__text),
.admin-menu.el-menu--collapse :deep(.el-sub-menu__icon-arrow) {
  display: none;
}

/* 折叠态 Element Plus 会把内容包进 tooltip 触发器，默认 20px 内边距会让图标偏右 */
.admin-menu.el-menu--collapse :deep(.el-menu-tooltip__trigger) {
  justify-content: center;
  width: 100%;
  padding: 0 !important;
}

.admin-menu.el-menu--collapse :deep(.admin-menu__icon) {
  margin-right: 0;
}

/* 折叠态同样给「组内有激活项」的父级一条导轨，位置与一级项对齐 */
.admin-menu.el-menu--collapse :deep(.el-sub-menu.is-active > .el-sub-menu__title) {
  position: relative;
  color: var(--color-primary);
  background-color: var(--admin-sidebar-active);
}

.admin-menu.el-menu--collapse :deep(.el-sub-menu.is-active > .el-sub-menu__title)::before {
  position: absolute;
  top: 50%;
  left: 0;
  width: 3px;
  height: 22px;
  content: '';
  background-color: var(--color-primary);
  border-radius: 0 3px 3px 0;
  transform: translateY(-50%);
}

.admin-menu.el-menu--collapse :deep(.el-menu-item.is-active)::before {
  left: 0;
}

.admin-side__foot {
  display: flex;
  flex-shrink: 0;
  gap: 7px;
  align-items: center;
  height: 46px;
  padding: 0 18px;
  overflow: hidden;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #b0b7c3;
  white-space: nowrap;
  border-top: 1px solid #f1f3f6;
}

.admin-side__dot {
  width: 5px;
  height: 5px;
  background-color: #10b981;
  border-radius: 50%;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.12);
}

.is-collapse .admin-side__foot {
  justify-content: center;
  padding: 0;
}

.is-collapse .admin-side__ver {
  display: none;
}

/* ==========================================================================
   右侧内容区：flex 自适应，宽度随侧栏平滑变化
   ========================================================================== */
.admin-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

/* ---------------- 顶栏 ---------------- */
.admin-header {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: var(--header-height);
  padding: 0 20px;
  background-color: var(--card-bg);
  border-bottom: 1px solid var(--color-border);
}

.admin-header__left {
  display: flex;
  gap: 12px;
  align-items: center;
  min-width: 0;
}

.admin-toggle {
  display: grid;
  width: 38px;
  height: 38px;
  font-size: 19px;
  color: var(--admin-sidebar-text);
  cursor: pointer;
  background: none;
  border: none;
  border-radius: var(--radius);
  transition:
    background-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
  place-items: center;
}

.admin-toggle:hover {
  color: var(--color-primary);
  background-color: #f3f4f6;
}

.admin-toggle:active {
  transform: scale(0.94);
}

.admin-header__crumb {
  min-width: 0;
  font-size: var(--font-size-sm);
}

.admin-header__crumb :deep(.el-breadcrumb__inner),
.admin-header__crumb :deep(.el-breadcrumb__separator) {
  font-weight: 400;
  color: #9ca3af;
}

.admin-header__crumb :deep(.el-breadcrumb__item:last-child .el-breadcrumb__inner) {
  font-weight: 500;
  color: #1f2937;
}

.admin-header__crumb :deep(.el-breadcrumb__separator) {
  margin: 0 7px;
  color: #d1d5db;
}

.admin-header__right {
  display: flex;
  flex-shrink: 0;
  gap: 14px;
  align-items: center;
}

.admin-header__date {
  font-family: var(--font-mono);
  font-size: var(--font-size-xs);
  color: #9ca3af;
  font-variant-numeric: tabular-nums;
}

.admin-header__split {
  width: 1px;
  height: 16px;
  background-color: #ebedf0;
}

.admin-header__user {
  display: flex;
  gap: 9px;
  align-items: center;
  padding: 4px 6px 4px 4px;
  background: none;
  border: none;
  border-radius: var(--radius);
  cursor: pointer;
  transition: background-color var(--duration-fast) ease;
}

.admin-header__user:hover {
  background-color: #f3f4f6;
}

.admin-header__avatar {
  display: grid;
  width: 34px;
  height: 34px;
  font-size: var(--font-size-sm);
  font-weight: 600;
  color: #fff;
  background-image: linear-gradient(135deg, #4096ff, #1677ff);
  border: 2px solid #fff;
  border-radius: 50%;
  box-shadow: 0 0 0 1px #e5e7eb;
  place-items: center;
}

.admin-header__id {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.25;
}

.admin-header__id b {
  font-size: var(--font-size-sm);
  font-weight: 600;
  color: #1f2937;
}

.admin-header__id i {
  margin-top: 1px;
  font-size: var(--font-size-caption);
  font-style: normal;
  font-weight: 400;
  color: #9ca3af;
}

.admin-header__caret {
  width: 12px;
  height: 12px;
  color: #9ca3af;
}

.admin-content {
  flex: 1;
  min-height: 0; /* 允许在 flex 列里收缩，滚动条才会落到内容区 */
  /* 字号收小后，内容区四边各让出 4px：表格不再顶到侧栏和滚动条上 */
  padding: 28px;
  overflow-x: hidden;
  overflow-y: auto;
  background-color: var(--app-bg);
  overscroll-behavior: contain;
}

/* 内容区滚动条：与侧栏同一套细条（8px 轨道 + 4px 视觉滑块） */
.admin-content::-webkit-scrollbar {
  width: 8px;
  height: 8px;
}

.admin-content::-webkit-scrollbar-track {
  background: transparent;
}

.admin-content::-webkit-scrollbar-thumb {
  background-color: rgba(209, 213, 219, 0.55);
  background-clip: content-box;
  border: 2px solid transparent;
  border-radius: 999px;
}

.admin-content::-webkit-scrollbar-thumb:hover {
  background-color: #9ca3af;
  background-clip: content-box;
}

@supports not selector(::-webkit-scrollbar) {
  .admin-content {
    scrollbar-color: #d1d5db transparent;
    scrollbar-width: thin;
  }
}

@media (max-width: 1180px) {
  .admin-header__date {
    display: none;
  }
}
</style>
