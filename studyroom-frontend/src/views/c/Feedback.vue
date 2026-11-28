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
    <header class="fb__head">
      <p class="fb__eyebrow">FEEDBACK / 反馈中心</p>
      <h1 class="fb__title">说清问题，我们改得快</h1>
      <p class="fb__desc">
        设备故障、环境影响、功能建议都欢迎提交。请尽量写清时间、自习室与座位号，处理结果会回到右侧记录里。
      </p>
    </header>

    <div class="fb__grid">
      <!-- 左：提交表单 -->
      <div class="fb__col">
        <div class="card form-card">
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

        <div v-if="!isLoggedIn" class="card rec-empty">
          <p>登录后可查看历史反馈与官方回复。</p>
          <el-button text type="primary" @click="toLogin">去登录 ›</el-button>
        </div>

        <div v-else v-loading="loading" class="rec-list">
          <article v-for="item in records" :key="item.id" class="card rec">
            <header class="rec__head">
              <span class="rec__type">{{ feedbackTypeLabel(item.type) }}</span>
              <el-tag
                :type="item.handleStatus === 1 ? 'success' : 'warning'"
                size="small"
                effect="light"
                round
              >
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

          <div v-if="!records.length && !loading" class="card rec-empty">
            <p>{{ loaded ? '还没有提交过反馈。' : '暂无记录。' }}</p>
            <span class="rec-empty__tip">遇到问题随时在左侧提交</span>
          </div>
        </div>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.fb {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.fb__eyebrow {
  font-family: var(--font-mono);
  font-size: 10.5px;
  letter-spacing: 0.16em;
  color: var(--color-primary);
}

.fb__title {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-main);
}

.fb__desc {
  max-width: 560px;
  margin-top: 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-muted);
}

/* 非对称双栏：表单略宽，记录单列滚动 */
.fb__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(0, 0.92fr);
  gap: 20px;
  align-items: start;
}

.fb__col {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

/* ---------------- 表单卡 ---------------- */
.form-card {
  padding: 22px;
}

.form-card__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 16px;
  margin-bottom: 18px;
  border-bottom: 1px solid #f1f3f6;
}

.form-card__head h2 {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-main);
}

.form-card__sla {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  font-family: var(--font-mono);
  font-size: 10.5px;
  color: #9ca3af;
}

.field + .field {
  margin-top: 16px;
}

.field__label {
  display: flex;
  gap: 6px;
  align-items: baseline;
  margin-bottom: 8px;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text-secondary, #4b5563);
}

.field__label em {
  font-size: 11px;
  font-style: normal;
  font-weight: 400;
  color: #9ca3af;
}

.seg {
  display: flex;
}

.seg :deep(.el-radio-button) {
  flex: 1;
}

.seg :deep(.el-radio-button__inner) {
  width: 100%;
  font-size: 13px;
}

.form-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 18px;
}

.form-card__hint {
  font-size: 11.5px;
  color: #9ca3af;
}

/* 未登录引导 */
.signin {
  padding: 18px 4px 8px;
  text-align: center;
}

.signin__icon {
  font-size: 30px;
  color: var(--color-primary);
  opacity: 0.75;
}

.signin h3 {
  margin-top: 10px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-main);
}

.signin p {
  max-width: 320px;
  margin: 8px auto 16px;
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--text-muted);
}

/* ---------------- 记录 ---------------- */
.rec-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 2px;
}

.rec-head__label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-main);
}

.rec-head__count {
  min-width: 20px;
  padding: 0 5px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  font-style: normal;
  line-height: 18px;
  color: var(--color-primary);
  text-align: center;
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-pill);
}

.rec-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 120px;
}

.rec {
  padding: 14px 16px;
  transition:
    box-shadow var(--duration-base) ease,
    border-color var(--duration-base) ease;
  border: 1px solid transparent;
}

.rec:hover {
  box-shadow: var(--shadow-card-hover);
}

.rec__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.rec__type {
  font-family: var(--font-mono);
  font-size: 10.5px;
  letter-spacing: 0.05em;
  color: var(--text-muted);
}

.rec__content {
  font-size: 13px;
  line-height: 1.65;
  color: var(--text-main);
  word-break: break-word;
  white-space: pre-wrap;
}

.rec__reply {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  padding: 9px 10px;
  margin-top: 10px;
  font-size: 12px;
  line-height: 1.6;
  color: #0958d9;
  background-color: #f3f8ff;
  border-radius: var(--radius-sm);
}

.rec__reply .el-icon {
  margin-top: 2px;
  font-size: 13px;
  color: var(--color-success);
}

.rec__meta {
  margin-top: 10px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  color: #9ca3af;
}

.rec-empty {
  padding: 26px 18px;
  font-size: 12.5px;
  color: var(--text-muted);
  text-align: center;
}

.rec-empty p + .el-button,
.rec-empty__tip {
  display: inline-block;
  margin-top: 6px;
  font-size: 11.5px;
  color: #9ca3af;
}

@media (max-width: 960px) {
  .fb__grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 24px;
  }

  .fb__title {
    font-size: 22px;
  }
}

@media (max-width: 768px) {
  .fb {
    gap: 14px;
  }

  .fb__desc {
    font-size: 12px;
  }

  .form-card {
    padding: 16px;
  }

  .form-card__head {
    flex-direction: column;
    gap: 6px;
    align-items: flex-start;
    margin-bottom: 14px;
    padding-bottom: 12px;
  }

  .form-card__foot {
    flex-direction: column-reverse;
    align-items: stretch;
    gap: 10px;
  }

  .form-card__hint {
    text-align: center;
  }
}

@media (prefers-reduced-motion: reduce) {
  .rec {
    transition: none;
  }
}
</style>
