<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'

import { useAdminStore } from '@/stores/admin'
import { setBPwdChangeRequired } from '@/utils/auth'

const route = useRoute()
const router = useRouter()
const adminStore = useAdminStore()

const formRef = ref(null)
const loading = ref(false)
/** 改密页回跳时带上账号，省去重复输入 */
const form = reactive({
  username: typeof route.query.username === 'string' ? route.query.username : '',
  password: '',
})

/**
 * 校验只做「有没有填」这一层。
 * 账号用 validator 而不是 required：「   」在 required 眼里是合法值，
 * 但 trim 之后是空串，会一路发到后端才报错，提示还落在页面顶部。
 */
const rules = {
  username: [
    {
      required: true,
      trigger: 'blur',
      validator: (_rule, value, callback) => {
        if (!value || !value.trim()) callback(new Error('请输入管理员账号'))
        else callback()
      },
    },
  ],
  password: [
    {
      required: true,
      trigger: 'blur',
      validator: (_rule, value, callback) => {
        if (!value) callback(new Error('请输入密码'))
        else callback()
      },
    },
  ],
}

/** 只接受站内绝对路径 */
function resolveRedirect() {
  const { redirect } = route.query
  if (typeof redirect === 'string' && redirect.startsWith('/admin') && !redirect.startsWith('//')) {
    return redirect
  }
  return '/admin/dashboard'
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const data = await adminStore.login({
      username: form.username.trim(),
      password: form.password,
    })

    if (data.pwdChangeRequired === 1) {
      ElMessage.warning('首次登录，请先修改初始密码')
      router.replace('/admin/change-password')
      return
    }

    // 清掉上一次可能残留的「需改密」标记
    setBPwdChangeRequired(false)
    ElMessage.success('欢迎回来')
    router.replace(resolveRedirect())
  } catch {
    // 1002 / 1005 / 403 已由拦截器提示
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="alogin">
    <div class="alogin__card">
      <!-- 左：品牌区（浅蓝渐变），移动端整块隐藏 -->
      <aside class="alogin__brand">
        <div class="alogin__brandtop">
          <span class="alogin__mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
          <span class="alogin__brandname">自习室预约管理后台</span>
        </div>

        <div class="alogin__pitch">
          <p class="alogin__eyebrow">ADMIN CONSOLE</p>
          <h1>掌控资源<br />高效运营</h1>
          <p class="alogin__sub">为管理员提供自习室统筹、预约监控与内容审核能力。</p>
        </div>

        <ul class="alogin__facts">
          <li><strong>9</strong><span>核心模块</span></li>
          <li><strong>24h</strong><span>系统监控</span></li>
          <li><strong>100%</strong><span>数据安全</span></li>
        </ul>
      </aside>

      <!-- 右：表单区（纯白） -->
      <section class="alogin__panel">
        <div class="alogin__box">
          <header class="alogin__head">
            <p class="alogin__kicker">WELCOME BACK</p>
            <h2>欢迎回来</h2>
            <p class="alogin__tip">请使用管理员账号进入控制台。</p>
          </header>

          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            size="large"
            @submit.prevent="submit"
          >
            <el-form-item prop="username">
              <el-input
                v-model="form.username"
                :prefix-icon="User"
                placeholder="管理员账号"
                autocomplete="username"
                aria-label="管理员账号"
                clearable
              />
            </el-form-item>

            <el-form-item prop="password">
              <el-input
                v-model="form.password"
                :prefix-icon="Lock"
                type="password"
                placeholder="登录密码"
                autocomplete="current-password"
                aria-label="密码"
                show-password
              />
            </el-form-item>

            <el-button
              class="alogin__submit"
              type="primary"
              size="large"
              native-type="submit"
              :loading="loading"
            >
              登 录
            </el-button>
          </el-form>

          <footer class="alogin__foot">
            <router-link class="alogin__back" to="/">返回前台 <span aria-hidden="true">›</span></router-link>
            <span class="alogin__note">仅限授权管理员</span>
          </footer>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
/* ==========================================================================
   管理员登录页（科技亮白）

   底色 #F8FAFC + 32px 细网（透明度 0.022，只提供质感不抢视线），
   中间一张 820px 的浅色卡片：左侧浅蓝渐变承载品牌，右侧纯白只承载登录。
   全页无深色块、无毛玻璃、无重投影 —— 靠留白与 1px 细线建立秩序。
   ========================================================================== */

.alogin {
  display: grid;
  min-height: 100vh;
  min-height: 100dvh;
  padding: 40px 32px;
  font-family: var(--font-sans);
  background-color: #f8fafc;
  background-image:
    radial-gradient(760px 420px at 50% -12%, rgba(22, 119, 255, 0.06), transparent 70%),
    linear-gradient(rgba(15, 23, 42, 0.022) 1px, transparent 1px),
    linear-gradient(90deg, rgba(15, 23, 42, 0.022) 1px, transparent 1px);
  background-size: auto, 32px 32px, 32px 32px;
  place-items: center;
}

.alogin__card {
  display: grid;
  grid-template-columns: 44% 56%;
  width: 100%;
  max-width: 860px;
  min-height: 520px;
  overflow: hidden;
  background-color: #fff;
  border: 1px solid #eef2f7;
  border-radius: 16px;
  /* 贴地一层压边 + 大面积淡影：轻到像浮在纸上 */
  box-shadow:
    0 1px 2px rgba(15, 23, 42, 0.04),
    0 20px 60px rgba(0, 0, 0, 0.05);
  animation: alogin-fade 0.45s ease both;
}

@keyframes alogin-fade {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

/* ---------------- 左侧品牌区 ---------------- */

.alogin__brand {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 36px;
  padding: 40px 36px 32px;
  color: #1f2937;
  background-color: #f0f7ff;
  /* 从浅蓝到灰白：光从左上打进来，右下自然淡出 */
  background-image: linear-gradient(155deg, #e6f4ff 0%, #f0f7ff 52%, #f8fafc 100%);
  border-right: 1px solid rgba(15, 23, 42, 0.05);
}

.alogin__brandtop {
  display: flex;
  align-items: center;
  gap: 11px;
}

.alogin__mark {
  display: grid;
  flex: 0 0 auto;
  grid-template-columns: repeat(2, 1fr);
  gap: 2.5px;
  width: 36px;
  height: 36px;
  padding: 8px;
  background-image: linear-gradient(135deg, #1677ff, #3b82f6);
  border-radius: 10px;
  box-shadow: 0 4px 10px rgba(22, 119, 255, 0.22);
}

.alogin__mark i {
  display: block;
  background-color: #fff;
  border-radius: 1.5px;
}

.alogin__mark i:nth-child(2),
.alogin__mark i:nth-child(3) {
  opacity: 0.6;
}

.alogin__brandname {
  font-size: 15px;
  font-weight: 600;
  line-height: 1.3;
  letter-spacing: 0.01em;
  color: #1f2937;
}

.alogin__eyebrow {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.24em;
  color: #1677ff;
}

.alogin__pitch h1 {
  margin-top: 14px;
  font-size: 29px;
  font-weight: 700;
  line-height: 1.38;
  letter-spacing: -0.01em;
  color: #1f2937;
}

.alogin__sub {
  margin-top: 12px;
  font-size: 14px;
  line-height: 1.75;
  color: #4b5563;
  /* 两行时均分字符，避免末行只剩两三个字 */
  text-wrap: balance;
}

.alogin__facts {
  display: flex;
  align-items: center;
  gap: 18px;
  padding-top: 18px;
  border-top: 1px solid rgba(22, 119, 255, 0.12);
}

.alogin__facts li {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

/* 指标之间一道短竖线，比纯留白更有秩序 */
.alogin__facts li + li {
  padding-left: 18px;
  border-left: 1px solid rgba(22, 119, 255, 0.16);
}

.alogin__facts strong {
  font-family: var(--font-mono);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.2;
  color: #1f2937;
}

.alogin__facts span {
  font-size: 11px;
  line-height: 1.3;
  letter-spacing: 0.04em;
  color: #6b7280;
}

/* ---------------- 右侧表单区 ---------------- */

.alogin__panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 48px;
  background-color: #fff;
}

.alogin__box {
  width: 100%;
  max-width: 356px;
}

.alogin__kicker {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.22em;
  color: #1677ff;
}

.alogin__head h2 {
  margin-top: 10px;
  font-size: 24px;
  font-weight: 700;
  line-height: 1.35;
  color: #111827;
}

.alogin__tip {
  margin-top: 8px;
  font-size: 14px;
  line-height: 1.6;
  color: #6b7280;
}

.alogin__box :deep(.el-form) {
  margin-top: 28px;
}

/* 无 label，错误提示绝对定位在输入框下方 */
.alogin__box :deep(.el-form-item) {
  margin-bottom: 18px;
}

.alogin__box :deep(.el-form-item:last-of-type) {
  margin-bottom: 24px;
}

/* 出错时把下一个控件推开，避免红字贴住输入框上沿 */
.alogin__box :deep(.el-form-item.is-error) {
  margin-bottom: 34px;
}

.alogin__box :deep(.el-form-item__error) {
  padding-top: 3px;
  font-size: 12px;
  line-height: 1.4;
}

/* 输入框：44px 高、8px 圆角、#E5E7EB 细边；焦点变蓝并带一层淡光环 */
.alogin__box :deep(.el-input__wrapper) {
  min-height: 44px;
  padding: 0 13px;
  background-color: #fff;
  border-radius: 8px;
  box-shadow: 0 0 0 1px #e5e7eb inset;
  transition: box-shadow 0.18s ease;
}

.alogin__box :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #d5dbe4 inset;
}

.alogin__box :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 1px #1677ff inset,
    0 0 0 3px rgba(22, 119, 255, 0.1);
}

.alogin__box :deep(.el-input__inner) {
  height: 42px;
  font-size: 15px;
  color: #111827;
}

.alogin__box :deep(.el-input__inner::placeholder) {
  color: #9ca3af;
}

.alogin__box :deep(.el-input__prefix) {
  margin-right: 9px;
  font-size: 16px;
  color: #9ca3af;
  transition: color 0.18s ease;
}

.alogin__box :deep(.el-input__wrapper.is-focus .el-input__prefix) {
  color: #1677ff;
}

.alogin__submit {
  width: 100%;
  height: 44px;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.06em;
  border-radius: 6px;
  box-shadow: none;
  transition: background-color 0.18s ease, box-shadow 0.18s ease;
}

.alogin__submit:hover {
  background-color: #0f63d8;
  box-shadow: 0 6px 16px rgba(22, 119, 255, 0.18);
}

.alogin__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 28px;
  padding-top: 16px;
  border-top: 1px solid #f1f3f6;
}

.alogin__back {
  font-size: 13px;
  color: #6b7280;
  text-decoration: none;
  transition: color 0.18s ease;
}

.alogin__back:hover {
  color: #1677ff;
}

.alogin__note {
  font-size: 12px;
  letter-spacing: 0.02em;
  color: #b0b6c0;
}

/* ---------------- 响应式 ---------------- */

/* 平板：收内边距、标题降一档，左侧不再折成三行 */
@media (max-width: 1024px) {
  .alogin {
    padding: 28px 24px;
  }

  .alogin__brand {
    padding: 32px 30px 28px;
  }

  .alogin__pitch h1 {
    font-size: 26px;
  }

  .alogin__panel {
    padding: 40px 36px;
  }
}

/* 768–900：仍是双栏，但指标间距收紧，避免三项挤在一起 */
@media (max-width: 900px) and (min-width: 768px) {
  .alogin__card {
    grid-template-columns: 42% 58%;
  }

  .alogin__facts {
    gap: 12px;
  }

  .alogin__facts li + li {
    padding-left: 12px;
  }

  .alogin__facts strong {
    font-size: 16px;
  }
}

/* 矮屏（1366×768 及更矮）：压缩卡片高度，避免整页滚动 */
@media (max-height: 720px) and (min-width: 768px) {
  .alogin {
    padding: 24px 32px;
  }

  .alogin__card {
    min-height: 480px;
  }

  .alogin__brand {
    padding: 32px 36px 28px;
  }

  .alogin__pitch h1 {
    font-size: 26px;
  }

  .alogin__panel {
    padding: 36px 48px;
  }
}

/* 手机：隐藏品牌区，卡片去掉圆角与阴影，纯白满屏 */
@media (max-width: 767px) {
  .alogin {
    display: block;
    padding: 0;
    background-color: #fff;
    background-image: none;
  }

  .alogin__card {
    display: block;
    min-height: 100vh;
    min-height: 100dvh;
    max-width: none;
    border: 0;
    border-radius: 0;
    box-shadow: none;
    animation: none;
  }

  .alogin__brand {
    display: none;
  }

  .alogin__panel {
    align-items: flex-start;
    min-height: 100vh;
    min-height: 100dvh;
    padding: max(64px, 12vh) 22px 40px;
  }

  .alogin__box {
    max-width: 420px;
    margin: 0 auto;
  }

  .alogin__head h2 {
    font-size: 22px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .alogin__card {
    animation: none;
  }
}
</style>
