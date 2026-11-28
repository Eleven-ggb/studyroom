<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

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

const rules = {
  username: [{ required: true, message: '请输入管理员账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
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
    <div class="alogin__panel">
      <header class="alogin__brand">
        <span class="mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
        <span class="mark__text">
          自习室后台
          <em>ADMIN CONSOLE</em>
        </span>
      </header>

      <div class="alogin__head">
        <p class="alogin__eyebrow">RESTRICTED ACCESS</p>
        <h1>管理员登录</h1>
        <p class="alogin__tip">本系统仅限授权管理员访问，所有管理操作将写入审计日志。</p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        size="large"
        @submit.prevent="submit"
      >
        <el-form-item label="管理员账号" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入账号"
            autocomplete="username"
            clearable
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            autocomplete="current-password"
            show-password
            @keyup.enter="submit"
          />
        </el-form-item>

        <el-button
          class="alogin__submit"
          type="primary"
          size="large"
          :loading="loading"
          @click="submit"
        >
          进入控制台
        </el-button>
      </el-form>

      <footer class="alogin__foot">
        <router-link to="/">返回前台 ›</router-link>
        <span class="alogin__version">v0.1</span>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.alogin {
  display: grid;
  min-height: 100vh;
  padding: 32px 16px;
  background-color: #0b1524;
  background-image:
    radial-gradient(circle at 50% 0%, rgba(59, 130, 246, 0.22), transparent 55%),
    linear-gradient(rgba(255, 255, 255, 0.035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.035) 1px, transparent 1px);
  background-size: auto, 36px 36px, 36px 36px;
  place-items: center;
}

.alogin__panel {
  width: 100%;
  max-width: 420px;
  padding: 36px 32px 28px;
  background-color: rgba(17, 30, 48, 0.92);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 16px;
  box-shadow: 0 28px 72px rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(10px);
}

.alogin__brand {
  display: flex;
  align-items: center;
  gap: 10px;
}

.mark {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 2.5px;
  width: 30px;
  height: 30px;
  padding: 7px;
  background-color: var(--color-primary);
  border-radius: 8px;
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
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.25;
  color: #fff;
}

.mark__text em {
  font-family: var(--font-mono);
  font-size: 8px;
  font-style: normal;
  letter-spacing: 0.16em;
  color: rgba(255, 255, 255, 0.42);
}

.alogin__head {
  margin-top: 28px;
}

.alogin__eyebrow {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.2em;
  color: rgba(147, 189, 251, 0.75);
}

.alogin__head h1 {
  margin-top: 8px;
  font-size: 24px;
  font-weight: 700;
  color: #fff;
}

.alogin__tip {
  margin-top: 8px;
  font-size: 12.5px;
  line-height: 1.65;
  color: rgba(255, 255, 255, 0.5);
}

.alogin__panel :deep(.el-form) {
  margin-top: 24px;
}

.alogin__panel :deep(.el-form-item__label) {
  font-size: 12.5px;
  color: rgba(255, 255, 255, 0.62);
}

.alogin__submit {
  width: 100%;
  margin-top: 4px;
  font-weight: 600;
}

.alogin__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 24px;
  padding-top: 16px;
  font-size: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.alogin__foot a {
  color: rgba(147, 189, 251, 0.9);
}

.alogin__version {
  font-family: var(--font-mono);
  font-size: 11px;
  color: rgba(255, 255, 255, 0.28);
}

@media (max-width: 480px) {
  .alogin__panel {
    padding: 28px 22px 24px;
  }
}
</style>
