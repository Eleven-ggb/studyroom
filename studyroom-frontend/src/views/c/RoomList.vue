<script setup>
/**
 * 自习室列表
 *
 * C12 GET /rooms（分页，默认 pageSize=10，文档 2.6）
 * C10 GET /room-categories（分类下拉）
 * 筛选条件只有在点「查询」/ 切换分类后才生效，避免每敲一个字就打一次接口。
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
    <header class="rooms__head">
      <div>
        <h1 class="rooms__title">自习室</h1>
        <p class="rooms__desc">筛选全校自习室，查看未来 7 天的可预约座位</p>
      </div>
      <span class="rooms__count">共 {{ total }} 间</span>
    </header>

    <!-- 筛选 -->
    <div class="filter">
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

    <!-- 卡片网格：PC 4 列 / 移动 1 列 -->
    <div v-loading="loading" element-loading-text="正在加载自习室…" class="gridwrap">
      <div v-if="rooms.length" class="grid">
        <article v-for="room in rooms" :key="room.id" class="roomcard" @click="openDetail(room)">
          <div class="roomcard__cover">
            <RoomCover :tone="categoryTone(room.categoryId)" :alt="`${room.name} 封面`" />
            <span class="roomcard__state" :class="{ 'is-closed': room.roomStatus !== 1 }">
              <i></i>{{ room.roomStatus === 1 ? '开放预约' : '已关闭' }}
            </span>
            <span v-if="room.isNew" class="roomcard__new">NEW</span>
          </div>

          <div class="roomcard__body">
            <h2 class="roomcard__name">{{ room.name }}</h2>
            <p class="roomcard__category">{{ room.categoryName }}</p>

            <ul class="roomcard__meta">
              <li><el-icon><Location /></el-icon>{{ room.location }}</li>
              <li><el-icon><Clock /></el-icon>{{ room.openTime }} – {{ room.closeTime }}</li>
            </ul>

            <div class="roomcard__foot">
              <span class="roomcard__seats"><el-icon><Grid /></el-icon>{{ room.totalSeats }} 座</span>
              <el-button type="primary" size="small" @click.stop="book(room)">预约</el-button>
            </div>
          </div>
        </article>
      </div>

      <div v-else-if="!loading" class="empty">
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
.rooms {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.rooms__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}

.rooms__title {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-main);
}

.rooms__desc {
  margin-top: 4px;
  font-size: 13px;
  color: var(--text-muted);
}

.rooms__count {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-muted);
}

/* ---------------- 筛选 ---------------- */
.filter {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.filter__search {
  width: 300px;
}

.filter__select {
  width: 168px;
}

.filter__actions {
  display: flex;
  gap: 8px;
}

/* ---------------- 网格 ---------------- */
.gridwrap {
  min-height: 220px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.roomcard {
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  transition: transform var(--duration-base) var(--ease-out), box-shadow var(--duration-base) var(--ease-out);
}

.roomcard:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-card-hover);
}

.roomcard__cover {
  position: relative;
  overflow: hidden;
}

.roomcard__state {
  position: absolute;
  top: 10px;
  right: 10px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  font-size: 11px;
  font-weight: 500;
  color: #059669;
  background-color: rgba(255, 255, 255, 0.94);
  border-radius: var(--radius-sm);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.roomcard__state i {
  width: 5px;
  height: 5px;
  background-color: var(--color-success);
  border-radius: 50%;
}

.roomcard__state.is-closed {
  color: var(--text-muted);
}

.roomcard__state.is-closed i {
  background-color: #9ca3af;
}

.roomcard__new {
  position: absolute;
  top: 10px;
  left: 10px;
  padding: 2px 7px;
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.06em;
  color: #fff;
  background-color: var(--color-primary);
  border-radius: var(--radius-sm);
}

.roomcard__body {
  padding: 14px 16px 16px;
}

.roomcard__name {
  overflow: hidden;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.roomcard__category {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--text-muted);
}

.roomcard__meta {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 10px;
}

.roomcard__meta li {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
  font-size: 12px;
  color: var(--text-muted);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.roomcard__meta .el-icon {
  flex-shrink: 0;
  font-size: 13px;
  color: #9ca3af;
}

.roomcard__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--border-color);
}

.roomcard__seats {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-main);
}

.roomcard__seats .el-icon {
  font-size: 13px;
  color: #9ca3af;
}

/* ---------------- 空态 / 页脚 ---------------- */
.empty {
  padding: 32px 0;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.rooms__foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
}

.rooms__total {
  font-size: 12px;
  color: var(--text-muted);
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 1024px) {
  .grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .filter__search {
    width: 100%;
  }
}

@media (max-width: 768px) {
  .rooms {
    gap: 12px;
  }

  .rooms__title {
    font-size: 19px;
  }

  .rooms__desc {
    font-size: 12px;
  }

  .rooms__count {
    display: none;
  }

  .filter {
    flex-wrap: wrap;
    gap: 8px;
    padding: 12px;
  }

  .filter__search {
    width: 100%;
  }

  .filter__select {
    width: calc(100% - 108px);
  }

  .filter__actions {
    gap: 6px;
  }

  .filter__actions :deep(.el-button) {
    margin-left: 0;
    padding: 8px 12px;
  }

  .grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 12px;
  }

  .roomcard {
    display: flex;
  }

  .roomcard__cover {
    flex: 0 0 42%;
  }

  .roomcard__cover :deep(.room-cover) {
    height: 100%;
    aspect-ratio: auto;
  }

  .roomcard__body {
    flex: 1;
    min-width: 0;
    padding: 12px 14px;
  }

  .roomcard__name {
    font-size: 14px;
  }

  .roomcard__meta {
    margin-top: 8px;
  }

  .roomcard__foot {
    margin-top: 10px;
    padding-top: 10px;
  }

  .rooms__foot {
    justify-content: space-between;
  }
}
</style>
