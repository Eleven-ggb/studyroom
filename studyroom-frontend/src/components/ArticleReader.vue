<script setup>
/**
 * 文章阅读器（公告 / 资讯共用）
 *
 * 只负责呈现：标题、meta、封面、正文、加载骨架与错误空态。
 * 数据获取放在各自页面，方便两套接口各自处理错误码。
 */
import { computed } from 'vue'
import { ArrowLeft } from '@element-plus/icons-vue'

const props = defineProps({
  /** 内容类型：公告 / 资讯 */
  kind: { type: String, default: '公告' },
  title: { type: String, default: '' },
  meta: { type: String, default: '' },
  content: { type: String, default: '' },
  cover: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  /** 非空即展示错误空态 */
  error: { type: String, default: '' },
  /** 返回按钮文案 */
  backText: { type: String, default: '返回列表' },
})

const emit = defineEmits(['back'])

/**
 * 正文按空行分段：单换行保留在段内（pre-line），避免整篇挤成一大段。
 * @returns {string[]}
 */
const paragraphs = computed(() =>
  String(props.content || '')
    .replace(/\r\n/g, '\n')
    .split(/\n\s*\n/)
    .map((part) => part.trim())
    .filter(Boolean),
)

/** 资讯封面加载失败时不再占位，避免破图 */
const coverOk = computed(() => Boolean(props.cover))
</script>

<template>
  <article class="reader">
    <button class="reader__back" type="button" @click="emit('back')">
      <el-icon><ArrowLeft /></el-icon>
      {{ backText }}
    </button>

    <!-- 加载骨架 -->
    <div v-if="loading" class="reader__card">
      <el-skeleton animated :rows="8" />
    </div>

    <!-- 不存在 / 已删除 -->
    <div v-else-if="error" class="reader__card reader__card--empty">
      <el-empty :description="error" :image-size="104">
        <el-button type="primary" @click="emit('back')">{{ backText }}</el-button>
      </el-empty>
    </div>

    <!-- 正文 -->
    <div v-else class="reader__card">
      <header class="reader__head">
        <span class="reader__kind">{{ kind }}</span>
        <h1 class="reader__title">{{ title }}</h1>
        <p class="reader__meta">{{ meta }}</p>
      </header>

      <figure v-if="coverOk" class="reader__cover">
        <img :src="cover" :alt="title" loading="lazy" />
      </figure>

      <div class="reader__body">
        <p v-for="(paragraph, index) in paragraphs" :key="index">{{ paragraph }}</p>
        <p v-if="!paragraphs.length" class="reader__blank">正文内容为空。</p>
      </div>

      <footer class="reader__foot">
        <span>{{ kind }}内容由自习室管理处发布</span>
        <button type="button" class="reader__more" @click="emit('back')">{{ backText }} ›</button>
      </footer>
    </div>
  </article>
</template>

<style scoped>
.reader {
  max-width: 860px;
  margin: 0 auto;
}

.reader__back {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  margin-bottom: 12px;
  padding: 0;
  font-size: 12.5px;
  color: var(--text-muted);
  background: none;
  border: none;
  cursor: pointer;
  transition: color var(--duration-fast) ease;
}

.reader__back:hover {
  color: var(--color-primary);
}

.reader__card {
  padding: 40px 48px 32px;
  background-color: var(--card-bg);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
}

.reader__card--empty {
  padding: 32px;
}

.reader__head {
  padding-bottom: 22px;
  border-bottom: 1px solid var(--border-color);
}

.reader__kind {
  display: inline-block;
  padding: 2px 9px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--color-primary);
  background-color: var(--color-primary-soft);
  border-radius: var(--radius-sm);
}

.reader__title {
  margin-top: 14px;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.38;
  letter-spacing: -0.01em;
  color: var(--text-main);
}

.reader__meta {
  margin-top: 12px;
  font-family: var(--font-mono);
  font-size: 12px;
  color: #9ca3af;
}

.reader__cover {
  margin: 26px 0 0;
  overflow: hidden;
  border-radius: var(--radius);
}

.reader__cover img {
  display: block;
  width: 100%;
  max-height: 380px;
  object-fit: cover;
}

/* 正文：行高 1.9，段距 1em，中文长文阅读友好 */
.reader__body {
  padding: 26px 0 8px;
}

.reader__body p {
  margin-bottom: 1em;
  font-size: 15px;
  line-height: 1.9;
  color: #374151;
  white-space: pre-line;
  letter-spacing: 0.01em;
}

.reader__body p:last-child {
  margin-bottom: 0;
}

.reader__blank {
  color: var(--text-muted);
}

.reader__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 18px;
  padding-top: 18px;
  font-size: 11.5px;
  color: #9ca3af;
  border-top: 1px solid var(--border-color);
}

.reader__more {
  padding: 0;
  font-size: 12px;
  color: var(--color-primary);
  background: none;
  border: none;
  cursor: pointer;
}

@media (max-width: 768px) {
  .reader__card {
    padding: 24px 18px 20px;
  }

  .reader__title {
    margin-top: 12px;
    font-size: 21px;
    line-height: 1.42;
  }

  .reader__meta {
    margin-top: 8px;
    font-size: 11px;
  }

  .reader__body p {
    font-size: 14px;
    line-height: 1.85;
  }

  .reader__cover {
    margin-top: 18px;
  }
}
</style>
