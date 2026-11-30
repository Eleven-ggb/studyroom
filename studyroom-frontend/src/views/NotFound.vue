<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="nf">
    <p class="nf__code">404</p>
    <h1 class="nf__title">页面不存在</h1>
    <p class="nf__desc">链接可能已失效，或地址输入有误。</p>
    <el-button type="primary" round @click="router.replace('/')">回到首页</el-button>
  </div>
</template>

<style scoped>
.nf {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  min-height: 100vh;
  padding: 24px;
  text-align: center;
  background-color: var(--color-bg);
}

.nf__code {
  font-family: var(--font-mono);
  font-size: 72px;
  font-weight: 700;
  line-height: 1;
  color: var(--color-border-strong);
}

.nf__title {
  font-size: 24px;
  font-weight: 700;
  color: var(--color-primary-ink);
}

.nf__desc {
  margin-bottom: 8px;
  font-size: 14px;
  color: var(--color-text-muted);
}
</style>
