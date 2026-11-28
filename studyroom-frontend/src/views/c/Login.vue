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
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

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

/** 切换登录 / 注册，清掉上一种模式的校验痕迹 */
function switchMode(next) {
  if (mode.value === next) return
  mode.value = next
  form.password = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate()
}

watch(mode, () => formRef.value?.clearValidate())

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
      <!-- 左侧品牌区 -->
      <aside class="login__brand">
        <div class="login__brandtop">
          <span class="mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
          <span class="mark__text">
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

      <!-- 右侧表单区 -->
      <section class="login__panel">
        <header class="login__head">
          <p class="login__kicker">{{ mode === 'login' ? 'WELCOME BACK' : 'JOIN US' }}</p>
          <h2>{{ mode === 'login' ? '登录账号' : '注册账号' }}</h2>
          <p class="login__tip">
            {{ mode === 'login' ? '使用用户名登录，继续你的自习计划。' : '注册后即可预约座位、参与交流论坛。' }}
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

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          size="large"
          @submit.prevent="submit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              placeholder="3–20 个字符"
              autocomplete="username"
              clearable
            />
          </el-form-item>

          <el-form-item v-if="mode === 'register'" label="手机号（选填）" prop="phone">
            <el-input v-model="form.phone" placeholder="用于接收预约提醒" maxlength="11" clearable />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="6–20 个字符"
              :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
              show-password
              @keyup.enter="submit"
            />
          </el-form-item>

          <el-form-item v-if="mode === 'register'" label="确认密码" prop="confirmPassword">
            <el-input
              v-model="form.confirmPassword"
              type="password"
              placeholder="请再次输入密码"
              autocomplete="new-password"
              show-password
              @keyup.enter="submit"
            />
          </el-form-item>

          <el-button
            class="login__submit"
            type="primary"
            size="large"
            :loading="loading"
            @click="submit"
          >
            {{ mode === 'login' ? '登录' : '注册并登录' }}
          </el-button>
        </el-form>

        <footer class="login__foot">
          <span>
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
      </section>
    </div>
  </div>
</template>

<style scoped>
.login {
  display: grid;
  min-height: 100vh;
  padding: 32px 16px;
  background-color: var(--app-bg);
  background-image:
    radial-gradient(circle at 15% 15%, rgba(22, 119, 255, 0.1), transparent 45%),
    radial-gradient(circle at 85% 80%, rgba(22, 119, 255, 0.08), transparent 40%);
  place-items: center;
}

.login__card {
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  width: 100%;
  max-width: 940px;
  overflow: hidden;
  background-color: var(--card-bg);
  border-radius: 14px;
  box-shadow: 0 24px 64px rgba(15, 42, 91, 0.14);
}

/* ---------- 品牌区 ---------- */
.login__brand {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 32px;
  padding: 40px 36px;
  color: #e8eefb;
  background-color: #0b1f3f;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.04) 1px, transparent 1px);
  background-size: 32px 32px;
}

.login__brandtop {
  display: flex;
  align-items: center;
  gap: 10px;
}

.mark {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 2.5px;
  width: 34px;
  height: 34px;
  padding: 7px;
  background-color: var(--color-primary);
  border-radius: 9px;
}

.mark i {
  display: block;
  background-color: #fff;
  border-radius: 1.5px;
}

.mark i:nth-child(2),
.mark i:nth-child(3) {
  opacity: 0.55;
}

.mark__text {
  display: flex;
  flex-direction: column;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.2;
  color: #fff;
}

.mark__text em {
  font-family: var(--font-mono);
  font-size: 8px;
  font-style: normal;
  letter-spacing: 0.2em;
  color: rgba(255, 255, 255, 0.45);
}

.login__eyebrow {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.24em;
  color: rgba(255, 255, 255, 0.5);
}

.login__pitch h1 {
  margin-top: 14px;
  font-size: 32px;
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.01em;
  color: #fff;
}

.login__sub {
  margin-top: 14px;
  max-width: 300px;
  font-size: 13.5px;
  line-height: 1.7;
  color: rgba(255, 255, 255, 0.62);
}

.login__facts {
  display: flex;
  gap: 28px;
}

.login__facts li {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.login__facts strong {
  font-family: var(--font-mono);
  font-size: 20px;
  font-weight: 600;
  color: #fff;
}

.login__facts span {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.45);
}

/* ---------- 表单区 ---------- */
.login__panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 44px 40px;
}

.login__kicker {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.2em;
  color: var(--color-primary);
}

.login__head h2 {
  margin-top: 8px;
  font-size: 25px;
  font-weight: 700;
  color: var(--text-main);
}

.login__tip {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-muted);
}

/* 登录 / 注册切换 */
.login__tabs {
  display: flex;
  gap: 4px;
  margin-top: 22px;
  padding: 4px;
  background-color: #f5f7fa;
  border-radius: var(--radius);
}

.login__tab {
  flex: 1;
  height: 34px;
  font-size: 13px;
  color: var(--text-muted);
  background: none;
  border: none;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background-color var(--duration-fast) ease, color var(--duration-fast) ease,
    box-shadow var(--duration-fast) ease;
}

.login__tab.is-active {
  font-weight: 600;
  color: var(--color-primary);
  background-color: #fff;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

.login__panel :deep(.el-form) {
  margin-top: 18px;
}

.login__panel :deep(.el-form-item__label) {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-secondary);
}

.login__submit {
  width: 100%;
  margin-top: 6px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.login__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 20px;
  padding-top: 18px;
  font-size: 12px;
  color: var(--text-muted);
  border-top: 1px solid var(--border-color);
}

.login__switch {
  padding: 0;
  font-size: 12px;
  font-weight: 600;
  color: var(--color-primary);
  background: none;
  border: none;
  cursor: pointer;
}

.login__admin {
  font-weight: 600;
}

/* ---------- 移动端 ---------- */
@media (max-width: 860px) {
  .login {
    padding: 16px;
  }

  .login__card {
    grid-template-columns: 1fr;
    border-radius: 14px;
  }

  .login__brand {
    gap: 20px;
    padding: 26px 24px;
  }

  .login__pitch h1 {
    font-size: 24px;
  }

  .login__sub,
  .login__facts {
    display: none;
  }

  .login__panel {
    padding: 24px 24px 28px;
  }

  .login__head h2 {
    font-size: 21px;
  }

  .login__foot {
    flex-direction: column;
    align-items: flex-start;
    gap: 6px;
  }
}
</style>
