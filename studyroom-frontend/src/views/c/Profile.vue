<script setup>
/**
 * 个人中心
 *
 * C16 GET /reservations/my     我的预约（分页）
 * C17 PUT /reservations/{id}/cancel
 * C32 POST /reservations/{id}/check-in  到馆签到
 * C22 GET /posts               我的帖子（后端无「按 token 取我的」接口，取一页后按 authorId 过滤）
 * C28 GET /comments/my         我的评论
 * C30 GET /feedbacks/my        我的反馈
 *
 * 各页签懒加载：切到哪个才请求哪个，避免一进页面打 4 个接口。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ChatDotRound, Collection, Document, EditPen, Lock, Tickets, User } from '@element-plus/icons-vue'

import { createFeedback, getMyComments, getMyFeedbacks, getPosts } from '@/api/community'
import { cancelReservation, checkInReservation, getMyReservations } from '@/api/reservation'
import FileUpload from '@/components/FileUpload.vue'
import { useSystemStore } from '@/stores/system'
import { useUserStore } from '@/stores/user'
import { feedbackType, feedbackTypeLabel, optionsOf, reserveStatus, reserveStatusLabel } from '@/utils/constants'
import { checkInAvailability, slotTimeline } from '@/utils/reservation'
import { handleTagClass, reserveTagClass, tagClass } from '@/utils/tag'
import { dateTimeFormat, now as serverNow } from '@/utils/time'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const systemStore = useSystemStore()

const tabs = [
  { key: 'info', label: '个人信息', icon: User },
  { key: 'reservation', label: '我的预约', icon: Tickets },
  { key: 'posts', label: '我的帖子', icon: Document },
  { key: 'feedbacks', label: '我的反馈', icon: Collection },
  { key: 'comments', label: '我的评论', icon: ChatDotRound },
  { key: 'password', label: '修改密码', icon: Lock },
]

const activeTab = ref(tabs.some((tab) => tab.key === route.query.tab) ? route.query.tab : 'info')
const profileLoading = ref(false)

/* ---------------- 我的预约 ---------------- */
const reservations = ref([])
const reservationTotal = ref(0)
const reservationPage = ref(1)
const reservationPageSize = ref(10)
const reservationLoading = ref(false)
const cancelingId = ref(null)
const checkingInId = ref(null)
const reservationLoaded = ref(false)
/** 状态筛选：'' 表示全部；4=已签到 */
const reservationStatusFilter = ref('')
const reservationStatusOptions = optionsOf(reserveStatus)

/* ---------------- 我的帖子 / 评论 / 反馈 ---------------- */
const myPosts = ref([])
const postsLoading = ref(false)
const postsLoaded = ref(false)

const myComments = ref([])
const commentsLoading = ref(false)
const commentsLoaded = ref(false)

const myFeedbacks = ref([])
const feedbacksLoading = ref(false)
const feedbacksLoaded = ref(false)

/** 反馈提交表单（C29） */
const feedbackForm = reactive({ content: '', type: 1, contact: '' })
const feedbackSubmitting = ref(false)
const feedbackTypes = optionsOf(feedbackType)

const info = computed(() => userStore.userInfo || {})
const displayName = computed(() => userStore.displayName)
const initial = computed(() => (displayName.value || '学').slice(0, 1))
const statusText = computed(() => (info.value.accountStatus === 0 ? '已封禁' : '正常'))

/**
 * 状态标签颜色集中在 @/utils/tag 里（reserveTagClass）：
 * 0 待使用=暖橙 / 4 已签到=清新绿 / 1 已完成=品牌蓝 / 2 已取消与 3 已释放=柔和红。
 *
 * 与 B 端预约管理完全同源，C 端看到的颜色和后台一致，沟通时不产生歧义。
 */

/**
 * 时钟脉冲：页面停着不动时，13:00（签到开放）与 13:30（签到截止）也要自动切换按钮。
 * 每 30 秒推进一次触发重渲染；systemStore.timeSlots 是响应式的，字典晚到也会重算。
 */
const clockTick = ref(0)
let clockTimer = null

/**
 * 操作列的唯一判定入口：把「状态 + 当前时间」收敛成一个动作
 *
 * 只认 0（待使用）与 4（已签到）两种需要渲染的形态，其余一律横杠：
 *   0 + now < startTime              只能取消（还没开始，取消是合法的）
 *   0 + 窗口内                       只能签到（已在窗口内，取消会被后端拒；隐藏避免误点）
 *   0 + now > startTime+30min        两者都不行 -> 灰字「已超时未签到」
 *   4                                签到完成 -> 横杠
 *
 * 判定顺序与后端一致：**先状态、后时间**（否则已取消的预约在 12:00 会误判成「未到签到时间」）。
 *
 * @param {object} row 预约行
 * @param {import('dayjs').Dayjs} nowValue 服务端当前时间
 * @returns {{ key:'checkin'|'cancel'|'timeout'|'none', label:string, hint:string }}
 */
function buildAction(row, nowValue) {
  if (Number(row?.reserveStatus) !== 0) return { key: 'none', label: '—', hint: '' }

  const info = checkInAvailability(row, { timeSlots: systemStore.timeSlots, now: nowValue })
  if (info.state === 'open') {
    return { key: 'checkin', label: '去签到', hint: `签到截止 ${info.deadlineText}，超时座位将被释放` }
  }
  if (info.state === 'not-started') {
    return { key: 'cancel', label: '取消预约', hint: '' }
  }
  if (info.state === 'expired') {
    return {
      key: 'timeout',
      label: '已超时未签到',
      hint: `签到窗口已于 ${info.deadlineText} 关闭，时段结束后座位自动释放`,
    }
  }
  if (info.state === 'dictionary-missing') {
    return { key: 'timeout', label: '时段字典未加载', hint: '时段字典加载失败，无法判断签到时间，请刷新页面' }
  }
  return { key: 'timeout', label: '时间待确认', hint: '预约日期或时段异常，无法判断签到时间' }
}

/**
 * 每行算一次动作，模板里多次读取也只做一次时间运算。
 * clockTick 建立依赖：时间推进时整张表自动重算。
 */
const rowActions = computed(() => {
  clockTick.value
  const nowValue = serverNow()
  const map = {}
  for (const row of reservations.value) map[row.id] = buildAction(row, nowValue)
  return map
})

/** @param {object} row @returns {{ key:string, label:string, hint:string }} */
function actionOf(row) {
  return rowActions.value[row?.id] || { key: 'none', label: '—', hint: '' }
}

/** 帖子分类名（C11） */
function categoryName(categoryId) {
  return systemStore.postCategories.find((item) => item.id === categoryId)?.name || '未分类'
}

/* ---------------- 数据加载 ---------------- */

/** C16 */
async function loadReservations() {
  reservationLoading.value = true
  try {
    const params = {
      page: reservationPage.value,
      pageSize: reservationPageSize.value,
      sort: 'createTime',
      order: 'desc',
    }
    if (reservationStatusFilter.value !== '' && reservationStatusFilter.value !== null) {
      params.reserveStatus = reservationStatusFilter.value
    }
    const data = await getMyReservations(params)
    reservations.value = data?.rows || []
    reservationTotal.value = data?.total || 0
    reservationLoaded.value = true
  } catch {
    reservations.value = []
    reservationTotal.value = 0
  } finally {
    reservationLoading.value = false
  }
}

/** C22：后端没有「我的帖子」专用接口，取最近一页后按 authorId 过滤 */
async function loadMyPosts() {
  postsLoading.value = true
  try {
    const data = await getPosts({ page: 1, pageSize: 50, sort: 'createTime', order: 'desc' })
    const uid = info.value.id
    myPosts.value = (data?.rows || []).filter((post) => post.authorId === uid)
    postsLoaded.value = true
  } catch {
    myPosts.value = []
  } finally {
    postsLoading.value = false
  }
}

/** C28 */
async function loadMyComments() {
  commentsLoading.value = true
  try {
    const data = await getMyComments({ page: 1, pageSize: 50, sort: 'createTime', order: 'desc' })
    myComments.value = data?.rows || []
    commentsLoaded.value = true
  } catch {
    myComments.value = []
  } finally {
    commentsLoading.value = false
  }
}

/** C30 */
async function loadMyFeedbacks() {
  feedbacksLoading.value = true
  try {
    const data = await getMyFeedbacks({ page: 1, pageSize: 50, sort: 'createTime', order: 'desc' })
    myFeedbacks.value = data?.rows || []
    feedbacksLoaded.value = true
  } catch {
    myFeedbacks.value = []
  } finally {
    feedbacksLoading.value = false
  }
}

/** 按需加载当前页签数据 */
function ensureTabData(tab) {
  if (tab === 'reservation' && !reservationLoaded.value) loadReservations()
  if (tab === 'posts' && !postsLoaded.value) loadMyPosts()
  if (tab === 'comments' && !commentsLoaded.value) loadMyComments()
  if (tab === 'feedbacks' && !feedbacksLoaded.value) loadMyFeedbacks()
}

function switchTab(key) {
  activeTab.value = key
  router.replace({ path: '/profile', query: { tab: key } })
}

function changeReservationPage(next) {
  reservationPage.value = next
  loadReservations()
}

/** 切换状态筛选：回到第 1 页再请求，否则可能停在一个空页 */
function changeReservationStatus(value) {
  // clearable 清空时 el-select 可能给 undefined，统一归一成空串，避免「筛选中」与「全部」两套判断
  reservationStatusFilter.value = value === '' || value === null || value === undefined ? '' : value
  reservationPage.value = 1
  loadReservations()
}

watch(
  () => route.query.tab,
  (tab) => {
    if (tab && tabs.some((item) => item.key === tab)) activeTab.value = tab
  },
)

watch(activeTab, (tab) => ensureTabData(tab))

onMounted(async () => {
  profileLoading.value = true
  try {
    await Promise.all([
      userStore.fetchProfile(),
      systemStore.fetchTimeSlots(),
      systemStore.fetchPostCategories(),
    ])
    // 字典是取消按钮判定的前置条件：首次失败时再补一次，避免整列永远是「—」
    if (!systemStore.loaded.timeSlots) await systemStore.fetchTimeSlots(true)
  } finally {
    profileLoading.value = false
  }
  // 反馈联系方式默认带出手机号（C29 文档：默认带出，可改）
  if (!feedbackForm.contact) feedbackForm.contact = info.value.phone || ''
  ensureTabData(activeTab.value)

  // 时段开始时刻一到，签到按钮与取消按钮都要自动切换
  clockTimer = window.setInterval(() => {
    clockTick.value += 1
  }, 30_000)
})

onBeforeUnmount(() => {
  if (clockTimer) window.clearInterval(clockTimer)
  clockTimer = null
})

/* ---------------- 操作 ---------------- */

/** C17 取消预约 */
async function handleCancel(row) {
  try {
    await ElMessageBox.confirm(
      `确定取消「${row.roomName} ${row.seatNo}」在 ${row.reserveDate} ${row.slotName} 的预约？`,
      '取消预约',
      {
        type: 'warning',
        confirmButtonText: '取消预约',
        cancelButtonText: '再想想',
        // 取消预约会立即释放座位、不可撤销，按危险操作配色（红图标 + 红按钮）
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }

  cancelingId.value = row.id
  try {
    await cancelReservation(row.id)
    ElMessage.success('预约已取消')
    // 刷新当前页；若当前页被取消空且不是第一页，则回退一页
    if (reservations.value.length === 1 && reservationPage.value > 1) {
      reservationPage.value -= 1
    }
    await loadReservations()
  } catch (error) {
    // 2002 不可取消 / 2007 非本人：拦截器已按接口 msg 弹出 toast，这里保持原状态
    console.warn('[profile] 取消失败', error?.code, error?.message)
  } finally {
    cancelingId.value = null
  }
}

/**
 * C32 到馆签到
 *
 * 二次确认是必需的：签到后 `reserveStatus` 变 4，记录会继续占用座位到时段结束，
 * 用户既不能取消、也不能换座，是一次不可撤销的操作。
 *
 * 请求用 silent：2008/2009/2010 需要区分文案，交给下面按 code 分支，避免拦截器
 * 先弹一条裸文案、页面再弹一条，出现两条 toast。
 */
async function handleCheckIn(row) {
  const { endText } = slotTimeline(row, systemStore.timeSlots)

  try {
    await ElMessageBox.confirm(
      `确认已到达「${row.roomName} ${row.seatNo}」并签到吗？签到后座位将为您锁定至 ${endText || '时段结束'}，期间不可取消。`,
      '到馆签到',
      { type: 'info', confirmButtonText: '确认签到', cancelButtonText: '再想想' },
    )
  } catch {
    return
  }

  checkingInId.value = row.id
  try {
    const updated = await checkInReservation(row.id, { silent: true })
    ElMessage.success('签到成功')
    // 接口直接返回更新后的 VO，就地替换该行即可，不必再打一次列表
    const index = reservations.value.findIndex((item) => item.id === row.id)
    if (index !== -1 && updated) reservations.value.splice(index, 1, { ...row, ...updated })
    else await loadReservations()
  } catch (error) {
    // 业务码在 BizError.code（HTTP 200 业务失败）或 AxiosError.bizCode（HTTP 4xx/5xx）上
    const code = error?.code ?? error?.bizCode
    if (code === 2008) {
      ElMessage.warning('未到签到时间，请到时段开始后再签到')
    } else if (code === 2009) {
      ElMessage.warning('已过签到时间，座位将被释放')
    } else if (code === 2010) {
      ElMessage.warning('该预约当前状态不可签到')
      await loadReservations() // 状态可能已被定时任务结单/释放，刷新回真实状态
    } else if (code === 2007) {
      ElMessage.error('预约不存在或无权操作')
    } else {
      ElMessage.error(error?.message || '签到失败，请稍后重试')
    }
  } finally {
    checkingInId.value = null
  }
}

/**
 * C29 提交反馈：成功后清空输入并刷新「我的反馈」
 * 联系方式默认带出手机号，用户可改；留空则不下发 contact（保持后端默认行为）
 * @returns {Promise<void>}
 */
async function submitFeedback() {
  if (feedbackSubmitting.value) return
  const content = feedbackForm.content.trim()
  if (!content) {
    ElMessage.warning('请先填写反馈内容')
    return
  }

  feedbackSubmitting.value = true
  try {
    const payload = { content, type: Number(feedbackForm.type) }
    const contact = feedbackForm.contact.trim()
    if (contact) payload.contact = contact

    await createFeedback(payload)
    ElMessage.success('反馈已提交，处理结果会在这里更新')
    feedbackForm.content = ''
    feedbacksLoaded.value = true
    await loadMyFeedbacks()
  } catch {
    // 400 / 401 已由拦截器提示，保留内容让用户重试
  } finally {
    feedbackSubmitting.value = false
  }
}

/* ---------------- 编辑资料（C07） ---------------- */
const profileVisible = ref(false)
const profileSubmitting = ref(false)
const profileFormRef = ref(null)
const profileForm = reactive({ name: '', avatar: '', phone: '' })

const profileRules = {
  name: [{ max: 20, message: '昵称不超过 20 个字符', trigger: 'blur' }],
  phone: [
    {
      validator(_rule, value, callback) {
        if (!value) return callback()
        return /^1[3-9]\d{9}$/.test(value) ? callback() : callback(new Error('请输入 11 位手机号'))
      },
      trigger: 'blur',
    },
  ],
}

/** 打开编辑：用当前资料回填，避免空表单覆盖已有值 */
function openProfileEdit() {
  Object.assign(profileForm, {
    name: info.value.name || '',
    avatar: info.value.avatar || '',
    phone: info.value.phone || '',
  })
  profileFormRef.value?.clearValidate()
  profileVisible.value = true
}

/**
 * C07：三个字段全部下发（PATCH 语义，空串表示清空头像 / 手机号）
 * @returns {Promise<void>}
 */
async function submitProfile() {
  const valid = await profileFormRef.value?.validate().catch(() => false)
  if (!valid || profileSubmitting.value) return

  profileSubmitting.value = true
  try {
    await userStore.updateProfile({
      name: profileForm.name.trim(),
      avatar: profileForm.avatar.trim(),
      phone: profileForm.phone.trim(),
    })
    ElMessage.success('资料已更新')
    profileVisible.value = false
  } catch {
    // 400 / 401 已由拦截器按接口文案提示，弹窗保留让用户改
  } finally {
    profileSubmitting.value = false
  }
}

/* ---------------- 修改密码（C05） ---------------- */
const pwdFormRef = ref(null)
const pwdSubmitting = ref(false)
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '新密码需为 6–20 个字符', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator(_rule, value, callback) {
        if (value !== pwdForm.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

/**
 * C05：成功后后端递增 tokenVersion，全端下线 -> 清本地令牌并回登录页
 * @returns {Promise<void>}
 */
async function submitPassword() {
  const valid = await pwdFormRef.value?.validate().catch(() => false)
  if (!valid || pwdSubmitting.value) return

  pwdSubmitting.value = true
  try {
    await userStore.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    })
    ElMessage.success('密码已修改，请重新登录')
    await router.replace('/login')
  } catch {
    // 1004 旧密码错误由拦截器提示，保留已填内容方便修正
  } finally {
    pwdSubmitting.value = false
  }
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录，确定继续？', '退出登录', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await userStore.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}
</script>

<template>
  <section v-loading="profileLoading" class="profile">
    <div class="profile__layout">
      <!-- 左侧导航 -->
      <aside class="side">
        <div class="side__user">
          <span class="side__avatar" aria-hidden="true">
            <img v-if="info.avatar" :src="info.avatar" :alt="displayName" />
            <template v-else>{{ initial }}</template>
          </span>
          <div class="side__ident">
            <strong>{{ displayName }}</strong>
            <span>@{{ info.username || '—' }}</span>
          </div>
          <span class="side__status" :class="{ 'is-banned': info.accountStatus === 0 }">{{ statusText }}</span>
        </div>

        <nav class="side__nav" aria-label="个人中心导航">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            type="button"
            class="side__item"
            :class="{ 'is-active': activeTab === tab.key }"
            @click="switchTab(tab.key)"
          >
            <el-icon><component :is="tab.icon" /></el-icon>
            <span>{{ tab.label }}</span>
            <em v-if="tab.key === 'reservation' && reservationTotal">{{ reservationTotal }}</em>
          </button>
        </nav>

        <button class="side__logout" type="button" @click="handleLogout">退出登录</button>
      </aside>

      <!-- 右侧内容 -->
      <div class="content">
        <!-- 个人信息 -->
        <template v-if="activeTab === 'info'">
          <header class="content__head content__head--row">
            <div>
              <h1>个人信息</h1>
              <p>昵称、头像与手机号可自行修改；用户名与注册时间由系统维护。</p>
            </div>
            <el-button :icon="EditPen" @click="openProfileEdit">编辑资料</el-button>
          </header>

          <div class="cardbox">
            <dl class="infolist">
              <div>
                <dt>头像</dt>
                <dd>
                  <el-avatar :size="38" :src="info.avatar || ''">{{ initial }}</el-avatar>
                </dd>
              </div>
              <div><dt>用户名</dt><dd>{{ info.username || '—' }}</dd></div>
              <div><dt>昵称</dt><dd>{{ info.name || '未设置' }}</dd></div>
              <div><dt>手机号</dt><dd>{{ info.phone || '未填写' }}</dd></div>
              <div><dt>注册时间</dt><dd>{{ dateTimeFormat(info.createTime) }}</dd></div>
              <div>
                <dt>账号状态</dt>
                <dd>
                  <el-tag size="small" :class="tagClass(info.accountStatus === 0 ? 'danger' : 'success')">
                    {{ statusText }}
                  </el-tag>
                </dd>
              </div>
            </dl>
          </div>
        </template>

        <!-- 我的预约 -->
        <template v-else-if="activeTab === 'reservation'">
          <header class="content__head">
            <h1>我的预约</h1>
            <p>
              时段开始前可取消；时段开始后 30 分钟内可到馆签到，签到后座位锁定至时段结束，不可再取消。
            </p>
          </header>

          <div class="cardbox cardbox--flush">
            <!-- 筛选 -->
            <div class="rtoolbar">
              <span class="rtoolbar__label">状态</span>
              <el-select
                v-model="reservationStatusFilter"
                class="rtoolbar__select"
                placeholder="全部状态"
                size="small"
                clearable
                @change="changeReservationStatus"
              >
                <el-option
                  v-for="item in reservationStatusOptions"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
              <span class="rtoolbar__count">共 {{ reservationTotal }} 条</span>
            </div>

            <!-- PC：表格 -->
            <el-table v-loading="reservationLoading" :data="reservations" class="rtable" :border="false">
              <el-table-column prop="roomName" label="自习室" min-width="160" show-overflow-tooltip />
              <el-table-column label="座位号" width="86">
                <template #default="{ row }">
                  <span class="seatno">{{ row.seatNo }}</span>
                </template>
              </el-table-column>
              <el-table-column label="日期" width="112">
                <template #default="{ row }">{{ row.reserveDate }}</template>
              </el-table-column>
              <el-table-column label="时段" width="80">
                <template #default="{ row }">{{ row.slotName }}</template>
              </el-table-column>
              <el-table-column label="状态" width="92">
                <template #default="{ row }">
                  <el-tag size="small" :class="reserveTagClass(row.reserveStatus)">
                    {{ row.reserveStatusName || reserveStatusLabel(row.reserveStatus) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="签到时间" width="118">
                <template #default="{ row }">
                  <span :class="row.checkinTime ? 'checkin-at' : 'muted'">
                    {{ row.checkinTime ? dateTimeFormat(row.checkinTime, 'MM-DD HH:mm') : '—' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="创建时间" width="140">
                <template #default="{ row }">
                  <span class="muted">{{ dateTimeFormat(row.createTime) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="120" align="center">
                <template #default="{ row }">
                  <el-button
                    v-if="actionOf(row).key === 'checkin'"
                    type="primary"
                    link
                    size="small"
                    :loading="checkingInId === row.id"
                    :disabled="cancelingId === row.id"
                    @click="handleCheckIn(row)"
                  >
                    去签到
                  </el-button>
                  <el-button
                    v-else-if="actionOf(row).key === 'cancel'"
                    type="danger"
                    link
                    size="small"
                    :loading="cancelingId === row.id"
                    @click="handleCancel(row)"
                  >
                    取消预约
                  </el-button>
                  <el-tooltip v-else-if="actionOf(row).hint" :content="actionOf(row).hint" placement="top">
                    <span class="muted cancel-hint">{{ actionOf(row).label }}</span>
                  </el-tooltip>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
            </el-table>

            <!-- 移动端：卡片列表 -->
            <ul v-loading="reservationLoading" class="rcards">
              <li v-for="row in reservations" :key="row.id" class="rcard">
                <div class="rcard__head">
                  <strong>{{ row.roomName }}</strong>
                  <el-tag size="small" :class="reserveTagClass(row.reserveStatus)">
                    {{ row.reserveStatusName || reserveStatusLabel(row.reserveStatus) }}
                  </el-tag>
                </div>
                <div class="rcard__meta">
                  <span>座位 <b>{{ row.seatNo }}</b></span>
                  <span>{{ row.reserveDate }} · {{ row.slotName }}</span>
                </div>
                <div class="rcard__foot">
                  <span class="muted">
                    {{ row.checkinTime ? `签到于 ${dateTimeFormat(row.checkinTime, 'HH:mm')}` : `创建于 ${dateTimeFormat(row.createTime, 'MM-DD HH:mm')}` }}
                  </span>
                  <el-button
                    v-if="actionOf(row).key === 'checkin'"
                    type="primary"
                    link
                    size="small"
                    :loading="checkingInId === row.id"
                    @click="handleCheckIn(row)"
                  >
                    去签到
                  </el-button>
                  <el-button
                    v-else-if="actionOf(row).key === 'cancel'"
                    type="danger"
                    link
                    size="small"
                    :loading="cancelingId === row.id"
                    @click="handleCancel(row)"
                  >
                    取消预约
                  </el-button>
                  <el-tooltip v-else-if="actionOf(row).hint" :content="actionOf(row).hint" placement="top">
                    <span class="muted cancel-hint">{{ actionOf(row).label }}</span>
                  </el-tooltip>
                </div>
              </li>
            </ul>

            <el-empty
              v-if="!reservationLoading && !reservations.length"
              :description="reservationStatusFilter === '' ? '还没有预约记录' : '该状态下没有预约记录'"
              :image-size="80"
            >
              <el-button v-if="reservationStatusFilter === ''" type="primary" @click="router.push('/rooms')">
                去选座
              </el-button>
              <el-button v-else @click="reservationStatusFilter = ''; changeReservationStatus()">查看全部</el-button>
            </el-empty>

            <div v-if="reservationTotal > reservationPageSize" class="pager">
              <el-pagination
                :current-page="reservationPage"
                :page-size="reservationPageSize"
                :total="reservationTotal"
                layout="prev, pager, next"
                background
                small
                @current-change="changeReservationPage"
              />
            </div>
          </div>
        </template>

        <!-- 我的帖子 -->
        <template v-else-if="activeTab === 'posts'">
          <header class="content__head">
            <h1>我的帖子</h1>
            <p>你发布在交流论坛的内容。</p>
          </header>
          <div v-loading="postsLoading" class="cardbox">
            <ul v-if="myPosts.length" class="feed">
              <li v-for="item in myPosts" :key="item.id" class="feed__row">
                <div class="feed__main">
                  <strong>{{ item.title }}</strong>
                  <p>
                    {{ categoryName(item.categoryId) }} · {{ item.commentCount ?? 0 }} 条评论 ·
                    {{ item.viewCount ?? 0 }} 次浏览
                  </p>
                </div>
                <span class="muted">{{ dateTimeFormat(item.createTime, 'YYYY-MM-DD') }}</span>
              </li>
            </ul>
            <el-empty v-else-if="!postsLoading" description="还没有发布过帖子" :image-size="80">
              <el-button type="primary" @click="router.push('/community')">去论坛看看</el-button>
            </el-empty>
          </div>
        </template>

        <!-- 我的反馈 -->
        <template v-else-if="activeTab === 'feedbacks'">
          <header class="content__head">
            <h1>反馈中心</h1>
            <p>遇到问题或对自习环境有建议，都可以在这里提交；处理结果会同步到下方记录。</p>
          </header>

          <!-- 提交反馈（C29） -->
          <div class="fbox">
            <div class="fbox__head">
              <h2>提交新反馈</h2>
              <span>工作日 24 小时内处理</span>
            </div>

            <el-radio-group v-model="feedbackForm.type" size="small" class="fbox__types">
              <el-radio-button v-for="item in feedbackTypes" :key="item.value" :value="item.value">
                {{ item.label }}
              </el-radio-button>
            </el-radio-group>

            <el-input
              v-model="feedbackForm.content"
              type="textarea"
              :rows="3"
              maxlength="300"
              show-word-limit
              resize="none"
              placeholder="请描述遇到的具体问题或建议，例如发生时间、自习室与座位号…"
            />

            <div class="fbox__foot">
              <el-input
                v-model="feedbackForm.contact"
                class="fbox__contact"
                maxlength="50"
                placeholder="联系方式（选填，默认手机号）"
                clearable
              />
              <el-button
                type="primary"
                :loading="feedbackSubmitting"
                :disabled="!feedbackForm.content.trim() || feedbackSubmitting"
                @click="submitFeedback"
              >
                提交反馈
              </el-button>
            </div>
          </div>

          <div class="flabel">
            <span>反馈记录</span>
            <em>{{ myFeedbacks.length }}</em>
          </div>

          <div v-loading="feedbacksLoading" class="cardbox">
            <ul v-if="myFeedbacks.length" class="feed">
              <li v-for="item in myFeedbacks" :key="item.id" class="feed__row feed__row--top">
                <div class="feed__main">
                  <strong>{{ item.content }}</strong>
                  <p>{{ feedbackTypeLabel(item.type) }} · {{ dateTimeFormat(item.createTime) }}</p>
                  <p v-if="item.reply" class="reply">官方回复：{{ item.reply }}</p>
                </div>
                <el-tag size="small" :class="handleTagClass(item.handleStatus)">
                  {{ item.handleStatus === 1 ? '已处理' : '未处理' }}
                </el-tag>
              </li>
            </ul>
            <el-empty v-else-if="!feedbacksLoading" description="还没有提交过反馈" :image-size="80" />
          </div>
        </template>

        <!-- 我的评论 -->
        <template v-else-if="activeTab === 'comments'">
          <header class="content__head">
            <h1>我的评论</h1>
            <p>你在帖子下发表的评论。</p>
          </header>
          <div v-loading="commentsLoading" class="cardbox">
            <ul v-if="myComments.length" class="feed">
              <li v-for="item in myComments" :key="item.id" class="feed__row">
                <div class="feed__main">
                  <strong>{{ item.content }}</strong>
                  <p>评论于帖子 #{{ item.postId }}</p>
                </div>
                <span class="muted">{{ dateTimeFormat(item.createTime) }}</span>
              </li>
            </ul>
            <el-empty v-else-if="!commentsLoading" description="还没有发表过评论" :image-size="80" />
          </div>
        </template>

        <!-- 修改密码 -->
        <template v-else>
          <header class="content__head">
            <h1>修改密码</h1>
            <p>修改成功后所有设备将退出登录，需要使用新密码重新登录。</p>
          </header>

          <div class="cardbox pwdbox">
            <el-form
              ref="pwdFormRef"
              :model="pwdForm"
              :rules="pwdRules"
              label-width="104px"
              class="pwdform"
              @submit.prevent="submitPassword"
            >
              <el-form-item label="当前密码" prop="oldPassword">
                <el-input
                  v-model="pwdForm.oldPassword"
                  type="password"
                  show-password
                  autocomplete="current-password"
                  placeholder="请输入当前登录密码"
                />
              </el-form-item>

              <el-form-item label="新密码" prop="newPassword">
                <el-input
                  v-model="pwdForm.newPassword"
                  type="password"
                  show-password
                  autocomplete="new-password"
                  placeholder="6–20 个字符"
                />
              </el-form-item>

              <el-form-item label="确认新密码" prop="confirmPassword">
                <el-input
                  v-model="pwdForm.confirmPassword"
                  type="password"
                  show-password
                  autocomplete="new-password"
                  placeholder="请再次输入新密码"
                />
              </el-form-item>

              <el-form-item>
                <el-button
                  type="primary"
                  :loading="pwdSubmitting"
                  :disabled="pwdSubmitting"
                  @click="submitPassword"
                >
                  确认修改
                </el-button>
              </el-form-item>
            </el-form>

            <p class="pwdnote">
              忘记当前密码？请携带学生证到自习室管理处重置。密码修改记录会写入后台审计日志。
            </p>
          </div>
        </template>
      </div>
    </div>

    <!-- 编辑资料（C07） -->
    <el-dialog
      append-to-body
      v-model="profileVisible"
      title="编辑资料"
      width="460px"
      :close-on-click-modal="false"
      class="profile-dialog"
    >
      <el-form ref="profileFormRef" :model="profileForm" :rules="profileRules" label-width="72px">
        <el-form-item label="头像">
          <FileUpload v-model="profileForm.avatar" :limit="1" tip="JPG/PNG，≤5MB，建议使用正方形图片" />
        </el-form-item>

        <el-form-item label="昵称" prop="name">
          <el-input
            v-model="profileForm.name"
            maxlength="20"
            show-word-limit
            placeholder="用于评论区与个人中心展示"
          />
        </el-form-item>

        <el-form-item label="手机号" prop="phone">
          <el-input v-model="profileForm.phone" maxlength="11" placeholder="选填，11 位手机号" />
        </el-form-item>

        <p class="profile-dialog__tip">用户名不可修改；留空手机号将清除已绑定号码。</p>
      </el-form>

      <template #footer>
        <el-button @click="profileVisible = false">取消</el-button>
        <el-button type="primary" :loading="profileSubmitting" :disabled="profileSubmitting" @click="submitProfile">
          保存
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.profile__layout {
  display: grid;
  grid-template-columns: 232px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

/* ---------------- 左侧导航 ---------------- */
.side {
  position: sticky;
  top: 88px;
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.side__user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 16px;
  border-bottom: 1px solid var(--border-color);
}

.side__avatar {
  display: grid;
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  overflow: hidden;
  font-size: 17px;
  font-weight: 600;
  color: #fff;
  background-color: var(--color-primary);
  border-radius: 50%;
  place-items: center;
}

.side__avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.side__ident {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.side__ident strong {
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.side__ident span {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-muted);
}

.side__status {
  flex-shrink: 0;
  margin-left: auto;
  padding: 1px 6px;
  font-size: 12px;
  color: var(--color-success);
  background-color: #ecfdf5;
  border-radius: var(--radius-sm);
}

.side__status.is-banned {
  color: var(--color-danger);
  background-color: #fef2f2;
}

.side__nav {
  display: flex;
  flex-direction: column;
  padding: 8px;
}

.side__item {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 40px;
  padding: 0 10px;
  font-size: 14px;
  color: var(--text-secondary);
  text-align: left;
  background: none;
  border: none;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background-color var(--duration-fast) ease, color var(--duration-fast) ease;
}

.side__item .el-icon {
  font-size: 14px;
  color: #9ca3af;
}

.side__item em {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: 12px;
  font-style: normal;
  color: #b6bec9;
}

.side__item:hover {
  color: var(--color-primary);
  background-color: #f7f9fc;
}

.side__item.is-active {
  font-weight: 600;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
}

.side__item.is-active .el-icon {
  color: var(--color-primary);
}

.side__logout {
  width: 100%;
  height: 44px;
  font-size: 14px;
  color: var(--text-muted);
  background: none;
  border: none;
  border-top: 1px solid var(--border-color);
  cursor: pointer;
}

.side__logout:hover {
  color: var(--color-danger);
}

/* ---------------- 右侧内容 ---------------- */
.content {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

.content__head h1 {
  font-size: 19px;
  font-weight: 700;
  color: var(--text-main);
}

.content__head p {
  margin-top: 4px;
  font-size: 14px;
  color: var(--text-muted);
}

.content__head--row {
  display: flex;
  gap: 16px;
  align-items: flex-end;
  justify-content: space-between;
}

/* 修改密码 */
.pwdbox {
  padding: 24px 24px 18px;
}

.pwdform {
  max-width: 400px;
}

.pwdnote {
  max-width: 460px;
  margin-top: 6px;
  padding-top: 14px;
  font-size: 12px;
  line-height: 1.7;
  color: #9ca3af;
  border-top: 1px solid #f1f3f6;
}

.profile-dialog__tip {
  margin: 2px 0 0 72px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-muted);
}

.cardbox {
  padding: 8px 20px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.cardbox--flush {
  padding: 0;
  overflow: hidden;
}

/* 个人信息 */
.infolist > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 0;
  border-bottom: 1px solid #f1f3f6;
}

.infolist > div:last-child {
  border-bottom: none;
}

.infolist dt {
  font-size: 14px;
  color: var(--text-muted);
}

.infolist dd {
  margin: 0;
  font-size: 14px;
  color: var(--text-main);
}

/* 预约表格 */
.rtable {
  width: 100%;
}

/* 状态筛选条 */
.rtoolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-color);
}

.rtoolbar__label {
  font-size: 14px;
  color: var(--text-muted);
}

.rtoolbar__select {
  width: 132px;
}

.rtoolbar__count {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}

/* 签到时刻：比创建时间重要，用主色；未签到仍用灰 */
.checkin-at {
  font-family: var(--font-mono);
  font-size: 14px;
  font-weight: 500;
  color: var(--color-success);
}

.seatno {
  font-family: var(--font-mono);
  font-size: 14px;
  color: var(--color-primary);
}

.muted {
  font-size: 14px;
  color: var(--text-muted);
}

/* 「已过取消时间」：比横杠多一层信息，颜色压到最浅，不抢待使用标签 */
.cancel-hint {
  font-size: 13px;
  color: #b0b8c4;
  cursor: help;
}

/* 预约卡片（移动端） */
.rcards {
  display: none;
}

/* 列表类（帖子 / 反馈 / 评论） */
.feed__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 0;
  border-bottom: 1px solid #f1f3f6;
}

.feed__row--top {
  align-items: flex-start;
}

.feed__row:last-child {
  border-bottom: none;
}

.feed__main {
  min-width: 0;
}

.feed__main strong {
  display: block;
  overflow: hidden;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-main);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.feed__main p {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-muted);
}

.feed__main .reply {
  margin-top: 6px;
  padding: 6px 10px;
  font-size: 14px;
  color: var(--color-primary-deep);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-sm);
  white-space: normal;
}

/* 分页 */
.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 16px;
  border-top: 1px solid var(--border-color);
}

/* ---------------- 反馈提交 ---------------- */
.fbox {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 18px 20px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.fbox__head {
  display: flex;
  gap: 12px;
  align-items: baseline;
  justify-content: space-between;
}

.fbox__head h2 {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-main);
}

.fbox__head span {
  font-size: 12px;
  color: #9ca3af;
}

.fbox__types {
  align-self: flex-start;
}

.fbox :deep(.el-textarea__inner) {
  font-size: 14px;
  line-height: 1.7;
}

.fbox__foot {
  display: flex;
  gap: 10px;
  align-items: center;
}

.fbox__contact {
  flex: 1;
  max-width: 320px;
}

.flabel {
  display: flex;
  gap: 6px;
  align-items: baseline;
  padding: 2px 2px 0;
  font-size: 14px;
  color: var(--text-muted);
}

.flabel em {
  font-family: var(--font-mono);
  font-size: 12px;
  font-style: normal;
  color: #9ca3af;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 900px) {
  .profile__layout {
    grid-template-columns: 200px minmax(0, 1fr);
  }
}

@media (max-width: 768px) {
  .profile__layout {
    grid-template-columns: minmax(0, 1fr);
    gap: 12px;
  }

  .side {
    position: static;
  }

  .side__user {
    padding: 14px;
  }

  .side__nav {
    flex-direction: row;
    gap: 4px;
    padding: 8px;
    overflow-x: auto;
    scrollbar-width: none;
  }

  .side__nav::-webkit-scrollbar {
    display: none;
  }

  .side__item {
    flex: 1 0 auto;
    justify-content: center;
    gap: 0;
    height: 34px;
    padding: 0 7px;
    font-size: 14px;
    white-space: nowrap;
    background-color: #f5f7fa;
  }

  /* 移动端收起图标，6 个页签横向滚动 */
  .side__item .el-icon {
    display: none;
  }

  .side__item em {
    display: none;
  }

  .side__logout {
    height: 40px;
  }

  .content__head h1 {
    font-size: 18px;
  }

  .content__head p {
    font-size: 12px;
  }

  .content__head--row {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }

  .pwdbox {
    padding: 18px 16px 12px;
  }

  /* 表格切换为卡片 */
  .rtable {
    display: none;
  }

  .rcards {
    display: block;
    padding: 4px 14px;
  }

  .rcard {
    padding: 12px 0;
    border-bottom: 1px solid #f1f3f6;
  }

  .rcard:last-child {
    border-bottom: none;
  }

  .rcard__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
  }

  .rcard__head strong {
    overflow: hidden;
    font-size: 14px;
    font-weight: 600;
    color: var(--text-main);
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  .rcard__meta {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-top: 6px;
    font-size: 13px;
    color: var(--text-muted);
  }

  .rcard__meta b {
    font-family: var(--font-mono);
    font-weight: 600;
    color: var(--color-primary);
  }

  .rcard__foot {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-top: 8px;
  }

  .cardbox {
    padding: 4px 14px;
  }

  .cardbox--flush {
    padding: 0;
  }

  .feed__row {
    padding: 12px 0;
  }

  .feed__main strong {
    font-size: 14px;
    white-space: normal;
  }

  .pager {
    justify-content: center;
    padding: 10px 0;
  }

  .fbox {
    padding: 14px;
  }

  .fbox__head {
    flex-direction: column;
    gap: 2px;
    align-items: flex-start;
  }

  .fbox__foot {
    flex-direction: column;
    align-items: stretch;
  }

  .fbox__contact {
    max-width: none;
  }

  .fbox__foot .el-button {
    width: 100%;
    margin-left: 0;
  }
}
</style>
