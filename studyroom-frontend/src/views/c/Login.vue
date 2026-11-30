<script setup>
/**
 * C 端登录 / 注册
 *
 * C02 POST /users/login   登录，签发双 token
 * C01 POST /users/register 注册（成功后自动登录，少一步操作）
 *
 * 登录成功后跳转顺序：redirect 查询参数（站内路径）→ 首页。
 * 只接受以单个 / 开头的站内路径，避免开放重定向。
 */
import { computed, nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'

import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref(null)
const loading = ref(false)
const mode = ref('login')
const form = reactive({ username: '', password: '', confirmPassword: '', phone: '' })

/** 只接受站内绝对路径，避免 redirect 被用于开放重定向 */
function resolveRedirect() {
  const { redirect } = route.query
  if (typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')) {
    return redirect
  }
  return '/'
}

const rules = computed(() => {
  const base = {
    username: [
      { required: true, message: '请输入用户名', trigger: 'blur' },
      { min: 3, max: 20, message: '用户名长度为 3–20 个字符', trigger: 'blur' },
    ],
    password: [
      { required: true, message: '请输入密码', trigger: 'blur' },
      { min: 6, max: 20, message: '密码长度为 6–20 个字符', trigger: 'blur' },
    ],
  }
  if (mode.value === 'login') return base

  return {
    ...base,
    confirmPassword: [
      { required: true, message: '请再次输入密码', trigger: 'blur' },
      {
        validator: (_rule, value, callback) => {
          if (value !== form.password) callback(new Error('两次输入的密码不一致'))
          else callback()
        },
        trigger: 'blur',
      },
    ],
    phone: [
      {
        validator: (_rule, value, callback) => {
          if (!value || /^1\d{10}$/.test(value)) callback()
          else callback(new Error('请输入 11 位手机号'))
        },
        trigger: 'blur',
      },
    ],
  }
})

/**
 * 切换登录 / 注册。
 *
 * clearValidate 必须等 DOM 换完再调：注册态的 confirmPassword 会随 v-if 卸载，
 * 同步调用清的是「切换前」的字段，切换后残留的 username/password 红字清不掉。
 * 配合 el-form 的 :validate-on-rule-change="false"，切过去就是一张干净的表。
 */
function switchMode(next) {
  if (mode.value === next) return
  mode.value = next
  form.password = ''
  form.confirmPassword = ''
  nextTick(() => formRef.value?.clearValidate())
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  const username = form.username.trim()
  const password = form.password
  loading.value = true
  try {
    if (mode.value === 'register') {
      // C01
      await userStore.register({
        username,
        password,
        ...(form.phone.trim() ? { phone: form.phone.trim() } : {}),
      })
      // 注册成功直接登录（C02），失败则退回登录态让用户手动输入
      try {
        await userStore.login({ username, password })
        ElMessage.success('注册成功，已自动登录')
      } catch {
        ElMessage.success('注册成功，请使用新账号登录')
        switchMode('login')
        form.username = username
        return
      }
    } else {
      // C02
      await userStore.login({ username, password })
      ElMessage.success('登录成功')
    }
    router.replace(resolveRedirect())
  } catch (error) {
    // 提示已由拦截器统一弹出；账号被封禁时清空密码便于换号
    if (error?.code === 1003) form.password = ''
    if (error?.code === 1001) {
      switchMode('login')
      form.username = username
    }
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <div class="login__card">
      <!-- 左：品牌区（浅蓝渐变），移动端整块隐藏 -->
      <aside class="login__brand">
        <div class="login__brandtop">
          <span class="login__mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
          <span class="login__brandname">
            自习室
            <em>STUDY ROOM</em>
          </span>
        </div>

        <div class="login__pitch">
          <p class="login__eyebrow">RESERVATION SYSTEM</p>
          <h1>安静学习<br />从一个座位开始</h1>
          <p class="login__sub">在线选座、按时段预约，把时间留给真正重要的事。</p>
        </div>

        <ul class="login__facts">
          <li><strong>3</strong><span>每日时段</span></li>
          <li><strong>7</strong><span>可约天数</span></li>
          <li><strong>24h</strong><span>随时取消</span></li>
        </ul>
      </aside>

      <!-- 右：表单区（纯白） -->
      <section class="login__panel">
        <div class="login__box">
          <header class="login__head">
            <p class="login__kicker">{{ mode === 'login' ? 'WELCOME BACK' : 'JOIN US' }}</p>
            <h2>{{ mode === 'login' ? '欢迎回来' : '创建账号' }}</h2>
            <p class="login__tip">
              {{ mode === 'login' ? '登录后即可预约座位、参与交流论坛。' : '注册后即可预约座位、参与交流论坛。' }}
            </p>
          </header>

          <div class="login__tabs" role="tablist">
            <button
              type="button"
              role="tab"
              class="login__tab"
              :class="{ 'is-active': mode === 'login' }"
              :aria-selected="mode === 'login'"
              @click="switchMode('login')"
            >
              登录
            </button>
            <button
              type="button"
              role="tab"
              class="login__tab"
              :class="{ 'is-active': mode === 'register' }"
              :aria-selected="mode === 'register'"
              @click="switchMode('register')"
            >
              注册
            </button>
          </div>

          <!-- rules 是 computed，切换登录/注册会换对象；Element 默认「规则一变就校验」，
               会在用户什么都没填时直接铺一排红字 —— 关掉，切换后只 clearValidate -->
          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            size="large"
            :validate-on-rule-change="false"
            @submit.prevent="submit"
          >
            <el-form-item prop="username">
              <el-input
                v-model="form.username"
                :prefix-icon="User"
                placeholder="用户名（3–20 个字符）"
                autocomplete="username"
                aria-label="用户名"
                clearable
              />
            </el-form-item>

            <el-form-item v-if="mode === 'register'" prop="phone">
              <el-input
                v-model="form.phone"
                placeholder="手机号（选填，用于接收提醒）"
                aria-label="手机号"
                maxlength="11"
                clearable
              />
            </el-form-item>

            <el-form-item prop="password">
              <el-input
                v-model="form.password"
                :prefix-icon="Lock"
                type="password"
                placeholder="密码（6–20 个字符）"
                :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
                aria-label="密码"
                show-password
                @keyup.enter="submit"
              />
            </el-form-item>

            <el-form-item v-if="mode === 'register'" prop="confirmPassword">
              <el-input
                v-model="form.confirmPassword"
                type="password"
                placeholder="请再次输入密码"
                autocomplete="new-password"
                aria-label="确认密码"
                show-password
                @keyup.enter="submit"
              />
            </el-form-item>

            <el-button
              class="login__submit"
              type="primary"
              size="large"
              native-type="submit"
              :loading="loading"
            >
              {{ mode === 'login' ? '登 录' : '注册并登录' }}
            </el-button>
          </el-form>

          <footer class="login__foot">
            <span class="login__switchline">
              {{ mode === 'login' ? '还没有账号？' : '已有账号？' }}
              <button
                type="button"
                class="login__switch"
                @click="switchMode(mode === 'login' ? 'register' : 'login')"
              >
                {{ mode === 'login' ? '立即注册' : '去登录' }}
              </button>
            </span>
            <router-link class="login__admin" to="/admin/login">管理员入口 ›</router-link>
          </footer>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
/* ==========================================================================
   C 端登录 / 注册（温润象牙）

   与 B 端共用同一套卡片规范：860px 宽、16px 圆角、同一阴影、44/56 分栏、
   44px 表单控件、同一个 #1677FF 主色按钮 —— 保证是「同一个系统的两个入口」。
   差异只在氛围：B 端冷白（清冽），C 端暖白（书卷）。
   左栏从 #FDFBF7 渐变到 #EAE3D9，文字用深咖啡 #3B3229，指标用暖灰。
   ========================================================================== */

.login {
  display: grid;
  min-height: 100vh;
  min-height: 100dvh;
  padding: 40px 32px;
  font-family: var(--font-sans);
  background-color: #f5f5f4;
  /* 顶部一团极淡的暖光，让纯色底不至于发闷；没有网格、没有冷色 */
  background-image: radial-gradient(760px 420px at 50% -12%, rgba(234, 227, 217, 0.6), transparent 72%);
  place-items: center;
}

.login__card {
  display: grid;
  grid-template-columns: 44% 56%;
  width: 100%;
  max-width: 860px;
  min-height: 520px;
  overflow: hidden;
  background-color: #fff;
  border: 1px solid #f1ece4;
  border-radius: 16px;
  box-shadow:
    0 1px 2px rgba(15, 23, 42, 0.04),
    0 20px 60px rgba(0, 0, 0, 0.05);
  animation: login-fade 0.45s ease both;
}

@keyframes login-fade {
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

.login__brand {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 36px;
  padding: 40px 36px 32px;
  color: #3b3229;
  background-color: #fdfbf7;
  /* 象牙白 → 浅卡其：像书页被午后斜光照过 */
  background-image: linear-gradient(155deg, #fdfbf7 0%, #f7f1e6 45%, #eae3d9 100%);
  border-right: 1px solid rgba(59, 50, 41, 0.07);
}

.login__brandtop {
  display: flex;
  align-items: center;
  gap: 11px;
}

.login__mark {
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

.login__mark i {
  display: block;
  background-color: #fff;
  border-radius: 1.5px;
}

.login__mark i:nth-child(2),
.login__mark i:nth-child(3) {
  opacity: 0.6;
}

.login__brandname {
  display: flex;
  flex-direction: column;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.25;
  letter-spacing: 0.01em;
  color: #3b3229;
}

.login__brandname em {
  font-family: var(--font-mono);
  font-size: 9px;
  font-style: normal;
  letter-spacing: 0.2em;
  color: #8a7c6c;
}

.login__eyebrow {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.24em;
  color: #a67c52;
}

.login__pitch h1 {
  margin-top: 14px;
  font-size: 29px;
  font-weight: 700;
  line-height: 1.38;
  letter-spacing: -0.01em;
  color: #3b3229;
}

.login__sub {
  margin-top: 12px;
  font-size: 14px;
  line-height: 1.75;
  color: #6b5f52;
  text-wrap: balance;
}

.login__facts {
  display: flex;
  align-items: center;
  gap: 18px;
  padding-top: 18px;
  border-top: 1px solid rgba(59, 50, 41, 0.12);
}

.login__facts li {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.login__facts li + li {
  padding-left: 18px;
  border-left: 1px solid rgba(59, 50, 41, 0.14);
}

.login__facts strong {
  font-family: var(--font-mono);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.2;
  color: #3b3229;
}

.login__facts span {
  font-size: 11px;
  line-height: 1.3;
  letter-spacing: 0.04em;
  /* 暖灰但压深一档：11px 小字在 #EAE3D9 上要够看清 */
  color: #8a7c6c;
}

/* ---------------- 右侧表单区 ---------------- */

.login__panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 44px 48px;
  background-color: #fff;
}

.login__box {
  width: 100%;
  max-width: 356px;
}

.login__kicker {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.22em;
  color: #1677ff;
}

.login__head h2 {
  margin-top: 10px;
  font-size: 24px;
  font-weight: 700;
  line-height: 1.35;
  color: #111827;
}

.login__tip {
  margin-top: 8px;
  font-size: 14px;
  line-height: 1.6;
  color: #6b7280;
}

/* 登录 / 注册切换：与表单控件同一套 8px 圆角 */
.login__tabs {
  display: flex;
  gap: 4px;
  margin-top: 20px;
  padding: 3px;
  background-color: #f5f7fa;
  border-radius: 8px;
}

.login__tab {
  flex: 1;
  height: 34px;
  font-family: inherit;
  font-size: 14px;
  color: #6b7280;
  background: none;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: background-color 0.18s ease, color 0.18s ease, box-shadow 0.18s ease;
}

.login__tab:hover {
  color: #1677ff;
}

.login__tab.is-active {
  font-weight: 600;
  color: #1677ff;
  background-color: #fff;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
}

.login__panel :deep(.el-form) {
  margin-top: 18px;
}

/* 无 label，错误提示绝对定位在输入框下方 */
.login__panel :deep(.el-form-item) {
  margin-bottom: 18px;
}

.login__panel :deep(.el-form-item:last-of-type) {
  margin-bottom: 24px;
}

.login__panel :deep(.el-form-item.is-error) {
  margin-bottom: 34px;
}

.login__panel :deep(.el-form-item__error) {
  padding-top: 3px;
  font-size: 12px;
  line-height: 1.4;
}

/* 输入框：44px 高、8px 圆角、#E5E7EB 细边，与 B 端一致 */
.login__panel :deep(.el-input__wrapper) {
  min-height: 44px;
  padding: 0 13px;
  background-color: #fff;
  border-radius: 8px;
  box-shadow: 0 0 0 1px #e5e7eb inset;
  transition: box-shadow 0.18s ease;
}

.login__panel :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #d5dbe4 inset;
}

.login__panel :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 1px #1677ff inset,
    0 0 0 3px rgba(22, 119, 255, 0.1);
}

.login__panel :deep(.el-input__inner) {
  height: 42px;
  font-size: 15px;
  color: #111827;
}

.login__panel :deep(.el-input__inner::placeholder) {
  color: #9ca3af;
}

.login__panel :deep(.el-input__prefix) {
  margin-right: 9px;
  font-size: 16px;
  color: #9ca3af;
  transition: color 0.18s ease;
}

.login__panel :deep(.el-input__wrapper.is-focus .el-input__prefix) {
  color: #1677ff;
}

.login__submit {
  width: 100%;
  height: 44px;
  margin-top: 2px;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.06em;
  border-radius: 6px;
  box-shadow: none;
  transition: background-color 0.18s ease, box-shadow 0.18s ease;
}

.login__submit:hover {
  background-color: #0f63d8;
  box-shadow: 0 6px 16px rgba(22, 119, 255, 0.18);
}

.login__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 26px;
  padding-top: 16px;
  font-size: 13px;
  color: #6b7280;
  border-top: 1px solid #f1f3f6;
}

.login__switch {
  padding: 0;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  color: #1677ff;
  background: none;
  border: none;
  cursor: pointer;
}

.login__admin {
  font-size: 13px;
  color: #6b7280;
  text-decoration: none;
  white-space: nowrap;
  transition: color 0.18s ease;
}

.login__admin:hover {
  color: #1677ff;
}

/* ---------------- 响应式 ---------------- */

@media (max-width: 1024px) {
  .login {
    padding: 28px 24px;
  }

  .login__brand {
    padding: 32px 30px 28px;
  }

  .login__pitch h1 {
    font-size: 26px;
  }

  .login__panel {
    padding: 36px 32px;
  }
}

/* 768–900：仍是双栏，指标与内边距一起收紧，避免三项挤出去 */
@media (max-width: 900px) and (min-width: 768px) {
  .login__card {
    grid-template-columns: 42% 58%;
  }

  .login__brand {
    padding: 30px 24px 26px;
  }

  .login__facts {
    gap: 10px;
  }

  .login__facts li + li {
    padding-left: 10px;
  }

  .login__facts strong {
    font-size: 16px;
  }

  .login__facts span {
    font-size: 10px;
    letter-spacing: 0;
  }
}

/* 矮屏：压缩卡片高度，避免整页滚动 */
@media (max-height: 720px) and (min-width: 768px) {
  .login {
    padding: 24px 32px;
  }

  .login__card {
    min-height: 480px;
  }

  .login__brand {
    padding: 32px 36px 28px;
  }

  .login__pitch h1 {
    font-size: 26px;
  }

  .login__panel {
    padding: 32px 48px;
  }
}

/* 手机：隐藏品牌区，卡片去掉圆角与阴影，纯白满屏 */
@media (max-width: 767px) {
  .login {
    display: block;
    padding: 0;
    background-color: #fff;
    background-image: none;
  }

  .login__card {
    display: block;
    min-height: 100vh;
    min-height: 100dvh;
    max-width: none;
    border: 0;
    border-radius: 0;
    box-shadow: none;
    animation: none;
  }

  .login__brand {
    display: none;
  }

  .login__panel {
    align-items: flex-start;
    min-height: 100vh;
    min-height: 100dvh;
    padding: max(56px, 10vh) 22px 40px;
  }

  .login__box {
    max-width: 420px;
    margin: 0 auto;
  }

  .login__head h2 {
    font-size: 22px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .login__card {
    animation: none;
  }
}
</style>
