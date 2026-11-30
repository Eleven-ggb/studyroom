<script setup>
/**
 * 反馈中心（C 端一级入口 /feedback）
 *
 * C29 POST /feedbacks         提交反馈（userId 取 token）
 * C30 GET  /feedbacks/my      我的反馈（含官方回复）
 *
 * 未登录也能进来看说明，但表单与记录区会换成登录引导；
 * 登录后带出手机号作为默认联系方式。
 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ChatLineSquare, CircleCheck, Clock } from '@element-plus/icons-vue'

import { createFeedback, getMyFeedbacks } from '@/api/community'
import { useUserStore } from '@/stores/user'
import { feedbackType, feedbackTypeLabel, optionsOf } from '@/utils/constants'
import { handleTagClass } from '@/utils/tag'
import { dateTimeFormat } from '@/utils/time'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const feedbackTypes = optionsOf(feedbackType)
const form = reactive({ type: 1, content: '', contact: '' })

const submitting = ref(false)
const records = ref([])
const loading = ref(false)
const loaded = ref(false)

const isLoggedIn = computed(() => userStore.isLoggedIn)
const canSubmit = computed(() => form.content.trim().length > 0 && !submitting.value)

/** C30 我的反馈 */
async function loadRecords() {
  if (!isLoggedIn.value) {
    records.value = []
    loaded.value = false
    return
  }
  loading.value = true
  try {
    const data = await getMyFeedbacks({ page: 1, pageSize: 50, sort: 'createTime', order: 'desc' })
    records.value = Array.isArray(data?.rows) ? data.rows : []
    loaded.value = true
  } catch {
    records.value = []
  } finally {
    loading.value = false
  }
}

/** C29 提交 */
async function submit() {
  if (!canSubmit.value) return
  if (!isLoggedIn.value) {
    toLogin()
    return
  }

  submitting.value = true
  try {
    await createFeedback({
      content: form.content.trim(),
      type: form.type,
      contact: form.contact.trim(),
    })
    ElMessage.success('反馈已提交，我们会尽快处理')
    form.content = ''
    loaded.value = true
    await loadRecords()
  } catch {
    // 400 / 401 已由拦截器按接口文案提示，保留输入让用户重试
  } finally {
    submitting.value = false
  }
}

function toLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

/** 进入页面：拉资料（手机号回填）+ 记录 */
async function boot() {
  if (!isLoggedIn.value) return
  if (!userStore.userInfo) await userStore.fetchProfile()
  if (!form.contact) form.contact = userStore.userInfo?.phone || ''
  await loadRecords()
}

watch(isLoggedIn, (logged) => {
  if (logged) boot()
})

onMounted(boot)
</script>

<template>
  <section class="fb">
    <header class="c-page-head">
      <div class="c-page-head__text">
        <h1 class="c-page-title">说清问题，我们改得快</h1>
      </div>
    </header>

    <div class="fb__grid">
      <!-- 左：提交表单 -->
      <div class="fb__col">
        <div class="form-card c-card">
          <div class="form-card__head">
            <h2>提交新反馈</h2>
            <span class="form-card__sla">
              <el-icon><Clock /></el-icon>
              工作日 24 小时内处理
            </span>
          </div>

          <template v-if="isLoggedIn">
            <div class="field">
              <label class="field__label">反馈类型</label>
              <el-radio-group v-model="form.type" class="seg">
                <el-radio-button v-for="item in feedbackTypes" :key="item.value" :value="item.value">
                  {{ item.label }}
                </el-radio-button>
              </el-radio-group>
            </div>

            <div class="field">
              <label class="field__label" for="fb-content">
                问题描述
                <em>必填</em>
              </label>
              <el-input
                id="fb-content"
                v-model="form.content"
                type="textarea"
                :rows="6"
                maxlength="300"
                show-word-limit
                resize="none"
                placeholder="例如：3 楼靠窗 12 号座的台灯不亮，11 月 26 日晚 19:00 左右发现的…"
              />
            </div>

            <div class="field">
              <label class="field__label" for="fb-contact">
                联系方式
                <em>选填</em>
              </label>
              <el-input
                id="fb-contact"
                v-model="form.contact"
                maxlength="50"
                clearable
                placeholder="手机号或邮箱，方便我们回访"
              />
            </div>

            <div class="form-card__foot">
              <span class="form-card__hint">提交后可在此页查看处理进度</span>
              <el-button type="primary" :loading="submitting" :disabled="!canSubmit" @click="submit">
                提交反馈
              </el-button>
            </div>
          </template>

          <div v-else class="signin">
            <el-icon class="signin__icon"><ChatLineSquare /></el-icon>
            <h3>登录后提交反馈</h3>
            <p>登录账号后，反馈会与你的预约记录关联，处理结果也能在这里追溯。</p>
            <el-button type="primary" round @click="toLogin">登录 / 注册</el-button>
          </div>
        </div>
      </div>

      <!-- 右：反馈记录 -->
      <aside class="fb__col">
        <div class="rec-head">
          <span class="rec-head__label">反馈记录</span>
          <em v-if="isLoggedIn" class="rec-head__count">{{ records.length }}</em>
        </div>

        <div v-if="!isLoggedIn" class="rec-empty c-card">
          <p>登录后可查看历史反馈与官方回复。</p>
          <el-button text type="primary" @click="toLogin">去登录 ›</el-button>
        </div>

        <div v-else v-loading="loading" class="rec-list">
          <article v-for="item in records" :key="item.id" class="rec c-card">
            <header class="rec__head">
              <span class="rec__type">{{ feedbackTypeLabel(item.type) }}</span>
              <el-tag size="small" :class="handleTagClass(item.handleStatus)">
                {{ item.handleStatus === 1 ? '已处理' : '待处理' }}
              </el-tag>
            </header>

            <p class="rec__content">{{ item.content }}</p>

            <p v-if="item.reply" class="rec__reply">
              <el-icon><CircleCheck /></el-icon>
              <span>{{ item.reply }}</span>
            </p>

            <footer class="rec__meta">{{ dateTimeFormat(item.createTime) }}</footer>
          </article>

          <div v-if="!records.length && !loading" class="rec-empty c-card">
            <p>{{ loaded ? '还没有提交过反馈。' : '暂无记录。' }}</p>
            <span class="rec-empty__tip">遇到问题随时在左侧提交</span>
          </div>
        </div>
      </aside>
    </div>
  </section>
</template>

<style scoped>
/* ==========================================================================
   反馈中心
   全套数值读 c-tokens：页头 28/14、卡片内边距 24、字段间距 24、
   控件统一 40 高 / 8 圆角、标签走全站马卡龙（12 / 500 / 4px）。
   ========================================================================== */

.fb {
  display: flex;
  flex-direction: column;
  gap: var(--c-gap);
}

/* 长句限宽，行长落在 45~75 字之间，不会横贯整屏 */
.fb__sub {
  max-width: 630px;
}

/* 非对称双栏：表单略宽（输入区需要呼吸），记录列稍窄 */
.fb__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(0, 0.92fr);
  gap: var(--c-gap);
  align-items: start;
}

.fb__col {
  display: flex;
  flex-direction: column;
  gap: var(--c-space-2);
  min-width: 0;
}

/* ---------------- 表单卡 ---------------- */
.form-card {
  padding: var(--c-card-pad);
}

/* 控件统一 40 高；Element 内部另有 --el-button-size，下面显式兜住 */
.form-card :deep(.el-input__wrapper) {
  min-height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.form-card :deep(.el-textarea__inner) {
  padding: 10px 12px;
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  border-radius: var(--c-radius-control);
}

.form-card :deep(.el-button) {
  height: var(--c-control-h);
  border-radius: var(--c-radius-control);
}

.form-card__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--c-gap-tight);
  padding-bottom: var(--c-space-2);
  margin-bottom: var(--c-space-3);
  border-bottom: 1px solid var(--c-border-soft);
}

/* 卡片级标题：18 / 600，与三页列表的卡片标题同一档 */
.form-card__head h2 {
  font-size: var(--c-font-card);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
}

.form-card__sla {
  display: inline-flex;
  flex-shrink: 0;
  gap: 4px;
  align-items: center;
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
}

/* 字段之间 24，标签到控件 8 —— 组内 8、组间 24 的固定节奏 */
.field + .field {
  margin-top: var(--c-space-3);
}

.field__label {
  display: flex;
  gap: var(--c-space-1);
  align-items: baseline;
  margin-bottom: var(--c-space-1);
  font-size: var(--c-font-body);
  font-weight: 500;
  color: var(--c-text-body);
}

.field__label em {
  font-size: var(--c-font-meta);
  font-style: normal;
  font-weight: 400;
  color: var(--c-text-meta);
}

/* 分段选择：四段等宽，高度对齐输入框 */
.seg {
  --el-border-radius-base: var(--c-radius-control);

  display: flex;
}

.seg :deep(.el-radio-button) {
  flex: 1;
}

.seg :deep(.el-radio-button__inner) {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: var(--c-control-h);
  padding: 0 var(--c-space-1);
  font-size: var(--c-font-body);
}

/* Element 把圆角写在 first/last-child 的 inner 上，靠 --el-border-radius-base
   传递并不可靠，这里显式补齐，首尾才是 8px */
.seg :deep(.el-radio-button:first-child .el-radio-button__inner) {
  border-radius: var(--c-radius-control) 0 0 var(--c-radius-control);
}

.seg :deep(.el-radio-button:last-child .el-radio-button__inner) {
  border-radius: 0 var(--c-radius-control) var(--c-radius-control) 0;
}

.seg :deep(.el-radio-button:only-child .el-radio-button__inner) {
  border-radius: var(--c-radius-control);
}

.form-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--c-gap-tight);
  padding-top: var(--c-space-2);
  margin-top: var(--c-space-3);
  border-top: 1px solid var(--c-border-soft);
}

.form-card__hint {
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
}

/* 未登录引导 */
.signin {
  padding: var(--c-space-3) 0 var(--c-space-1);
  text-align: center;
}

.signin__icon {
  font-size: 32px;
  color: var(--c-primary);
  opacity: 0.8;
}

.signin h3 {
  margin-top: var(--c-space-2);
  font-size: var(--c-font-card);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
}

.signin p {
  max-width: 320px;
  margin: var(--c-space-1) auto var(--c-space-3);
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  color: var(--c-text-sub);
}

/* ---------------- 记录 ---------------- */
.rec-head {
  display: flex;
  gap: var(--c-space-1);
  align-items: center;
}

.rec-head__label {
  font-size: var(--c-font-card-sm);
  font-weight: 600;
  line-height: var(--c-lh-card);
  color: var(--c-text-card);
}

.rec-head__count {
  min-width: 20px;
  padding: 0 6px;
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  font-style: normal;
  line-height: 18px;
  color: var(--c-primary);
  text-align: center;
  background-color: var(--c-primary-soft);
  border-radius: var(--c-radius-pill);
}

.rec-list {
  display: flex;
  flex-direction: column;
  gap: var(--c-space-1);
  min-height: 120px;
}

/* 记录卡：16 内边距比 24 更适合密集堆叠的列表，与自习室卡片同档 */
.rec {
  padding: var(--c-space-2);
  border: 1px solid transparent;
  transition:
    box-shadow var(--duration-base) ease,
    border-color var(--duration-base) ease;
}

.rec:hover {
  box-shadow: var(--c-shadow-hover);
}

.rec__head {
  display: flex;
  gap: var(--c-space-1);
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--c-space-1);
}

.rec__type {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  letter-spacing: 0.04em;
  color: var(--c-text-meta);
}

.rec__content {
  font-size: var(--c-font-body);
  line-height: var(--c-lh-body);
  color: var(--c-text-body);
  word-break: break-word;
  white-space: pre-wrap;
}

.rec__reply {
  display: flex;
  gap: var(--c-space-1);
  align-items: flex-start;
  padding: var(--c-space-1) 12px;
  margin-top: var(--c-space-1);
  font-size: var(--c-font-body);
  line-height: 1.6;
  color: var(--c-primary-deep);
  background-color: var(--c-primary-soft);
  border-radius: var(--c-radius-control);
}

.rec__reply .el-icon {
  flex-shrink: 0;
  margin-top: 2px;
  font-size: 14px;
  color: var(--c-success);
}

.rec__meta {
  margin-top: var(--c-space-1);
  font-size: var(--c-font-meta);
  line-height: var(--c-lh-meta);
  color: var(--c-text-meta);
}

.rec-empty {
  padding: var(--c-space-4) var(--c-card-pad);
  font-size: var(--c-font-body);
  color: var(--c-text-meta);
  text-align: center;
}

.rec-empty p + .el-button,
.rec-empty__tip {
  display: inline-block;
  margin-top: var(--c-space-1);
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 1024px) {
  .fb__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 768px) {
  .form-card__head {
    flex-direction: column;
    gap: var(--c-space-1);
    align-items: flex-start;
  }

  .form-card__foot {
    flex-direction: column-reverse;
    align-items: stretch;
    gap: var(--c-space-1);
  }

  .form-card__foot :deep(.el-button) {
    width: 100%;
  }

  .form-card__hint {
    text-align: center;
  }

  .rec-empty {
    padding: var(--c-space-3) var(--c-space-2);
  }
}

@media (prefers-reduced-motion: reduce) {
  .rec {
    transition: none;
  }
}
</style>
