<script setup>
/**
 * 首登强制改密 / 主动改密
 *
 * B02 POST /admin/change-password
 * 后端改密成功后 pwd_change_required 置 0 且 tokenVersion 递增 —— 旧令牌立即失效，
 * 因此这里用「账号 + 新密码」自动重新登录换取新令牌，成功后直接进入看板，
 * 自动登录失败才退回登录页手动登录。
 */
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { useAdminStore } from '@/stores/admin'

const router = useRouter()
const adminStore = useAdminStore()

const formRef = ref(null)
const loading = ref(false)
const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const validateConfirm = (_rule, value, callback) => {
  if (value !== form.newPassword) callback(new Error('两次输入的新密码不一致'))
  else callback()
}

const rules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度为 6–20 个字符', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    { validator: validateConfirm, trigger: 'blur' },
  ],
}

/** 改密成功后统一进入看板（后端已作废旧令牌，需用新密码重建会话） */
const HOME_PATH = '/admin/dashboard'

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  if (form.newPassword === form.oldPassword) {
    ElMessage.warning('新密码不能与当前密码相同')
    return
  }

  // 改密成功后 store 会清空登录态，账号需提前取
  const username = adminStore.adminInfo?.username

  loading.value = true
  try {
    await adminStore.changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword,
    })

    if (username) {
      try {
        await adminStore.login({ username, password: form.newPassword })
        ElMessage.success('密码已修改，正在进入控制台')
        await router.replace(HOME_PATH)
        return
      } catch {
        // 自动登录失败（如网络抖动）不阻断改密结果，回登录页手动登录
      }
    }

    ElMessage.success('密码已修改，请使用新密码重新登录')
    await router.replace({
      path: '/admin/login',
      query: username ? { username } : {},
    })
  } catch {
    // 1004 旧密码错误等由拦截器提示
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="pwd">
    <div class="pwd__panel">
      <header class="pwd__brand">
        <span class="mark" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
        <span class="mark__text">
          自习室后台
          <em>ADMIN CONSOLE</em>
        </span>
      </header>

      <div class="pwd__head">
        <p class="pwd__eyebrow">PASSWORD RESET</p>
        <h1>修改密码</h1>
        <p class="pwd__tip">
          首次登录或安全策略变更时需修改密码。修改成功后旧令牌立即失效，系统会用新密码为你重建会话并进入控制台。
        </p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        size="large"
        @submit.prevent="submit"
      >
        <el-form-item label="当前密码" prop="oldPassword">
          <el-input
            v-model="form.oldPassword"
            type="password"
            placeholder="请输入当前密码"
            autocomplete="current-password"
            show-password
          />
        </el-form-item>

        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="form.newPassword"
            type="password"
            placeholder="6–20 个字符"
            autocomplete="new-password"
            show-password
          />
        </el-form-item>

        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            placeholder="再次输入新密码"
            autocomplete="new-password"
            show-password
            @keyup.enter="submit"
          />
        </el-form-item>

        <el-button
          class="pwd__submit"
          type="primary"
          size="large"
          :loading="loading"
          @click="submit"
        >
          确认修改
        </el-button>
      </el-form>

      <footer class="pwd__foot">
        <router-link to="/admin/login">返回登录 ›</router-link>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.pwd {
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

.pwd__panel {
  width: 100%;
  max-width: 440px;
  padding: 36px 32px 28px;
  background-color: rgba(17, 30, 48, 0.92);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 16px;
  box-shadow: 0 28px 72px rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(10px);
}

.pwd__brand {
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

.pwd__head {
  margin-top: 28px;
}

.pwd__eyebrow {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.2em;
  color: rgba(147, 189, 251, 0.75);
}

.pwd__head h1 {
  margin-top: 8px;
  font-size: 24px;
  font-weight: 700;
  color: #fff;
}

.pwd__tip {
  margin-top: 8px;
  font-size: 12.5px;
  line-height: 1.7;
  color: rgba(255, 255, 255, 0.5);
}

.pwd__panel :deep(.el-form) {
  margin-top: 24px;
}

.pwd__panel :deep(.el-form-item__label) {
  font-size: 12.5px;
  color: rgba(255, 255, 255, 0.62);
}

.pwd__submit {
  width: 100%;
  margin-top: 4px;
  font-weight: 600;
}

.pwd__foot {
  margin-top: 22px;
  padding-top: 16px;
  font-size: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.pwd__foot a {
  color: rgba(147, 189, 251, 0.9);
}

@media (max-width: 480px) {
  .pwd__panel {
    padding: 28px 22px 24px;
  }
}
</style>
