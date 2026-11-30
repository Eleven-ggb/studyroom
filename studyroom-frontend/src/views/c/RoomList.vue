<script setup>
/**
 * 自习室列表
 *
 * C12 GET /rooms（分页，默认 pageSize=10，文档 2.6）
 * C10 GET /room-categories（分类下拉）
 * 筛选条件只有在点「查询」/ 切换分类后才生效，避免每敲一个字就打一次接口。
 *
 * 布局契约（不要再改成横向卡片）：
 *   · 容器：4 列 → 2 列(≤1024) → 1 列(≤768)
 *   · 卡片：永远是「上封面 + 下文案」的 column 结构，封面固定 140px 高
 *   · 筛选条：≤768 时整体纵向堆叠，每个控件 100% 宽，杜绝横向溢出
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Clock, Grid, Location, Search } from '@element-plus/icons-vue'

import { getRooms } from '@/api/room'
import RoomCover from '@/components/RoomCover.vue'
import { useSystemStore } from '@/stores/system'
import { useUserStore } from '@/stores/user'
import { categoryTone } from '@/utils/display'

const router = useRouter()
const systemStore = useSystemStore()
const userStore = useUserStore()

/** 输入态 */
const keyword = ref('')
const categoryId = ref('')
/** 已下发的筛选条件（点查询后才同步） */
const applied = reactive({ name: '', categoryId: '' })

const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const rooms = ref([])
const loading = ref(false)

const categories = computed(() => systemStore.roomCategories)
const hasFilter = computed(() => Boolean(keyword.value.trim() || categoryId.value))
const showPager = computed(() => total.value > pageSize.value)

/** 拉列表：C12 */
async function fetchRooms() {
  loading.value = true
  try {
    const data = await getRooms({
      name: applied.name || undefined,
      categoryId: applied.categoryId || undefined,
      page: page.value,
      pageSize: pageSize.value,
    })
    rooms.value = data?.rows || []
    total.value = data?.total || 0
  } catch {
    // 错误提示由拦截器统一处理，这里只保证页面不残留旧数据
    rooms.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  applied.name = keyword.value.trim()
  applied.categoryId = categoryId.value
  page.value = 1
  fetchRooms()
}

function reset() {
  keyword.value = ''
  categoryId.value = ''
  applied.name = ''
  applied.categoryId = ''
  page.value = 1
  fetchRooms()
}

function changePage(next) {
  page.value = next
  fetchRooms()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function openDetail(room) {
  router.push(`/rooms/${room.id}`)
}

/** 预约入口：未登录先去登录，登录后回到本页再点一次即可 */
function book(room) {
  if (room.roomStatus !== 1) {
    ElMessage.warning('该自习室暂未开放预约')
    return
  }
  const target = { path: `/rooms/${room.id}`, query: { book: '1' } }
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: `/rooms/${room.id}?book=1` } })
    return
  }
  router.push(target)
}

onMounted(async () => {
  fetchRooms()
  await systemStore.fetchRoomCategories()
})
</script>

<template>
  <section class="rooms">
    <header class="c-page-head">
      <div class="c-page-head__text">
        <h1 class="c-page-title">自习室</h1>
      </div>
      <span class="rooms__count">共 <b class="c-num">{{ total }}</b> 间</span>
    </header>

    <!-- 筛选条：桌面一行 / ≤768 纵向堆叠且控件满宽 -->
    <div class="filter c-card">
      <el-input
        v-model="keyword"
        class="filter__search"
        placeholder="搜索自习室名称"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select
        v-model="categoryId"
        class="filter__select"
        placeholder="全部分类"
        clearable
        @change="search"
      >
        <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <div class="filter__actions">
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button :disabled="!hasFilter && page === 1" @click="reset">重置</el-button>
      </div>
    </div>

    <!-- 卡片网格：PC 4 列 / ≤1024 2 列 / ≤768 单列满宽 -->
    <div v-loading="loading" element-loading-text="正在加载自习室…" class="gridwrap">
      <div v-if="rooms.length" class="grid">
        <article
          v-for="room in rooms"
          :key="room.id"
          class="roomcard"
          tabindex="0"
          @click="openDetail(room)"
          @keydown.enter.self="openDetail(room)"
        >
          <!-- 封面：固定 140px 高 + 满宽，任何屏幕都只会裁切、不会压扁 -->
          <div class="roomcard__cover">
            <RoomCover :tone="categoryTone(room.categoryId)" :alt="`${room.name} 封面`" />
            <span class="roomcard__state" :class="{ 'is-closed': room.roomStatus !== 1 }">
              <i></i>{{ room.roomStatus === 1 ? '开放预约' : '已关闭' }}
            </span>
            <span v-if="room.isNew" class="roomcard__new">NEW</span>
          </div>

          <!-- 文案区：column + 12px 间距 + 16px 内边距，底部按钮永远贴底 -->
          <div class="roomcard__body">
            <h2 class="roomcard__name" :title="room.name">{{ room.name }}</h2>
            <span class="c-tag roomcard__category">{{ room.categoryName }}</span>

            <ul class="roomcard__meta">
              <li class="c-meta__item">
                <el-icon><Location /></el-icon>{{ room.location }}
              </li>
              <li class="c-meta__item">
                <el-icon><Clock /></el-icon>{{ room.openTime }} – {{ room.closeTime }}
              </li>
            </ul>

            <div class="roomcard__foot">
              <span class="roomcard__seats">
                <el-icon><Grid /></el-icon>
                <b class="c-num">{{ room.totalSeats }}</b> 座
              </span>
              <el-button class="roomcard__book" type="primary" @click.stop="book(room)">预约</el-button>
            </div>
          </div>
        </article>
      </div>

      <div v-else-if="!loading" class="empty c-card">
        <el-empty :description="hasFilter ? '没有匹配的自习室' : '暂无开放中的自习室'">
          <el-button v-if="hasFilter" @click="reset">清空筛选条件</el-button>
        </el-empty>
      </div>
    </div>

    <footer v-if="showPager" class="rooms__foot">
      <span class="rooms__total">共 {{ total }} 间自习室</span>
      <el-pagination
        :current-page="page"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        background
        small
        @current-change="changePage"
      />
    </footer>
  </section>
</template>

<style scoped>
/* ==========================================================================
   自习室列表 —— 响应式重构版

   数值读 styles/c-tokens.css 的 --c-* 变量；本页另有三条局部变量，
   让「封面多高、内边距多大、内部间距多少」只在这里定义一次：
     --room-cover-h : 140px   封面固定高度（不跟列宽走，永远不会被压扁）
     --room-pad     : 16px    文案区内边距（4 列时比 24px 更紧凑，卡片不显瘦长）
     --room-gap     : 12px    标题 / 标签 / 地址 / 按钮之间的统一间距
   ========================================================================== */

.rooms {
  --room-cover-h: 140px;
  --room-pad: 16px;
  --room-gap: 12px;

  display: flex;
  flex-direction: column;
  gap: var(--c-gap);
}

.rooms__count {
  flex-shrink: 0;
  font-size: var(--c-font-body);
  line-height: 1.5;
  color: var(--c-text-meta);
  white-space: nowrap;
}

.rooms__count b {
  font-size: var(--c-font-card);
  font-weight: 600;
  color: var(--c-text-card);
}

/* ---------------- 筛选条 ---------------- */
.filter {
  --el-component-size: var(--c-control-h);

  display: flex;
  gap: var(--c-gap-tight);
  align-items: center;
  padding: var(--c-space-2) var(--c-card-pad);
}

/* Element 的按钮 / 下拉不吃 --el-component-size（内部各有 --el-button-size 等），
   这里显式拉齐到 40px，筛选条才是一条真正等高的横线 */
.filter :deep(.el-input__wrapper),
.filter :deep(.el-select__wrapper) {
  min-height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.filter :deep(.el-button) {
  height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

/* flex 容器的 gap 负责间距，去掉 Element 自带的两按钮 12px 左边距 */
.filter :deep(.el-button + .el-button) {
  margin-left: 0;
}

.filter__search {
  width: 280px;
}

.filter__select {
  width: 176px;
}

.filter__actions {
  display: flex;
  gap: var(--c-space-1);
  margin-left: auto;
}

/* ---------------- 网格容器 ----------------
   PC 4 列（1fr × 4）→ 平板 2 列（≤1024）→ 手机 1 列（≤768）
   列宽用 1fr + 卡片 min-width:0，长名字不会把某一列顶宽 */
.gridwrap {
  min-height: 240px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr); /* 桌面：4 列 */
  gap: var(--c-gap); /* 24px */
  align-items: stretch;
}

/* ---------------- 卡片 ----------------
   上下结构（column）是硬约束：封面在上、文案在下，永不横向并排 */
.roomcard {
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
  cursor: pointer;
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
  transition:
    transform var(--duration-base) var(--ease-out),
    box-shadow var(--duration-base) var(--ease-out);
}

.roomcard:hover {
  transform: translateY(-2px);
  box-shadow: var(--c-shadow-hover);
}

.roomcard:focus-visible,
.roomcard:focus-within {
  outline: 2px solid rgba(22, 119, 255, 0.45);
  outline-offset: 2px;
}

/* 封面：固定高度 + 100% 宽，flex 里不参与伸缩 → 不被压扁也不被拉长 */
.roomcard__cover {
  position: relative;
  flex: 0 0 var(--room-cover-h);
  width: 100%;
  height: var(--room-cover-h);
  overflow: hidden;
}

/* RoomCover 组件默认 aspect-ratio: 16/9，这里改成填满固定高度；
   内部 SVG 是 preserveAspectRatio="slice"，所以只有裁切、没有拉伸变形 */
.roomcard__cover :deep(.room-cover) {
  width: 100%;
  height: 100%;
  aspect-ratio: auto;
}

.roomcard__cover :deep(.room-cover__art) {
  transition: transform 480ms var(--ease-out);
}

.roomcard:hover .roomcard__cover :deep(.room-cover__art) {
  transform: scale(1.03);
}

/* 状态徽标：白底 + 实心点，图上的可读性靠底色而不是描边 */
.roomcard__state {
  position: absolute;
  top: var(--c-space-1);
  right: var(--c-space-1);
  display: inline-flex;
  gap: 4px;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  font-size: var(--c-font-meta);
  font-weight: 500;
  line-height: 1;
  color: #047857;
  background-color: rgba(255, 255, 255, 0.94);
  border-radius: var(--c-radius-tag);
  box-shadow: 0 1px 2px rgba(17, 24, 39, 0.06);
}

.roomcard__state i {
  width: 5px;
  height: 5px;
  background-color: var(--c-success);
  border-radius: 50%;
}

.roomcard__state.is-closed {
  color: var(--c-text-sub);
}

.roomcard__state.is-closed i {
  background-color: var(--c-text-meta);
}

.roomcard__new {
  position: absolute;
  top: var(--c-space-1);
  left: var(--c-space-1);
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-weight: 600;
  letter-spacing: 0.04em;
  color: #fff;
  background-color: var(--c-primary);
  border-radius: var(--c-radius-tag);
}

/* 文案区：flex 撑满剩余高度 + 统一 12px 间距，foot 用 auto 贴底 */
.roomcard__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: var(--room-gap);
  padding: var(--room-pad);
}

.roomcard__name {
  min-width: 0;
  margin: 0;
  overflow: hidden;
  font-size: var(--c-font-card);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
  white-space: nowrap;
  text-overflow: ellipsis;
}

/* 标签不参与拉伸，紧贴左侧 */
.roomcard__category {
  align-self: flex-start;
}

.roomcard__meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  margin: 0;
  padding: 0;
  font-size: var(--c-font-meta);
  line-height: var(--c-lh-meta);
  color: var(--c-text-meta);
  list-style: none;
}

.roomcard__meta li {
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.roomcard__meta .el-icon {
  flex-shrink: 0;
  color: var(--c-text-meta);
}

.roomcard__foot {
  display: flex;
  gap: var(--c-space-1);
  align-items: center;
  justify-content: space-between;
  margin-top: auto;
  padding-top: var(--room-gap);
  border-top: 1px solid var(--c-border-soft);
}

.roomcard__seats {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  font-size: var(--c-font-body);
  color: var(--c-text-body);
  white-space: nowrap;
}

.roomcard__seats b {
  font-size: var(--c-font-card-sm);
  font-weight: 600;
  color: var(--c-text-card);
}

.roomcard__seats .el-icon {
  color: var(--c-text-meta);
}

/* 「预约」按钮：全站统一 32 高 / 8 圆角 / 14px，位置永远贴卡片右下 */
.roomcard__book {
  flex-shrink: 0;
  height: 32px;
  padding: 0 var(--c-space-2);
  font-size: var(--c-font-body);
  font-weight: 500;
  border-radius: var(--c-radius-control);
}

/* ---------------- 空态 / 页脚 ---------------- */
.empty {
  padding: var(--c-space-5) var(--c-card-pad);
}

.rooms__foot {
  display: flex;
  flex-wrap: wrap;
  gap: var(--c-gap-tight);
  align-items: center;
  justify-content: flex-end;
}

.rooms__total {
  font-size: var(--c-font-body);
  color: var(--c-text-meta);
}

/* ==========================================================================
   断点 1：≤1024 平板 —— 2 列
   ========================================================================== */
@media (max-width: 1024px) {
  /* 2 列时单卡宽 370~472px，140px 封面会被裁成 3:1 的细条，
     所以按视口宽度抬高（仍是固定高度，不靠 aspect-ratio，不会变形） */
  .rooms {
    --room-cover-h: max(140px, 18vw);
  }

  .grid {
    grid-template-columns: repeat(2, 1fr); /* 平板：2 列 */
  }

  .filter {
    flex-wrap: wrap;
  }

  .filter__search {
    flex: 1 1 220px;
    width: auto;
  }

  .filter__select {
    flex: 0 1 176px;
    width: auto;
  }

  .filter__actions {
    margin-left: 0;
  }
}

/* ==========================================================================
   断点 2：≤768 手机 —— 单列满宽 + 筛选条纵向堆叠
   ========================================================================== */
@media (max-width: 768px) {
  .rooms {
    /* 手机（≤430px）就是 140px；只有 600~768px 的宽屏单列才抬到 32vw，
       否则 736px 宽的卡片配 140px 封面会变成 5:1 的一条细边 */
    --room-cover-h: max(140px, 32vw);
    --room-pad: 16px;
    --room-gap: 12px;
  }

  .rooms__count {
    display: none;
  }

  /* 筛选条：输入框 / 下拉 / 按钮全部上下堆叠，每项 100% 宽，绝不横向溢出 */
  .filter {
    flex-direction: column;
    align-items: stretch;
    gap: var(--room-gap);
    padding: var(--c-space-2);
  }

  .filter__search,
  .filter__select {
    flex: none;
    width: 100%;
    min-width: 0;
  }

  .filter__actions {
    flex-direction: column;
    width: 100%;
    gap: var(--c-space-1);
    margin-left: 0;
  }

  .filter__actions :deep(.el-button) {
    width: 100%;
    margin-left: 0;
  }

  /* 卡片网格：单列占满全宽 */
  .grid {
    grid-template-columns: 1fr;
  }

  /* 单列下卡片更宽，文案可以更舒展：标题回正文字号，元信息可以两列并排 */
  .roomcard__name {
    font-size: var(--c-font-card);
  }

  .roomcard__foot {
    padding-top: var(--room-gap);
  }

  .rooms__foot {
    justify-content: space-between;
  }
}

/* 极窄屏（≤360）再收一档，保证「座位数 + 预约按钮」不换行 */
@media (max-width: 360px) {
  .roomcard__book {
    padding: 0 var(--c-space-1);
  }
}

@media (prefers-reduced-motion: reduce) {
  .roomcard,
  .roomcard:hover {
    transition: none;
    transform: none;
  }

  .roomcard__cover :deep(.room-cover__art),
  .roomcard:hover .roomcard__cover :deep(.room-cover__art) {
    transition: none;
    transform: none;
  }
}
</style>
