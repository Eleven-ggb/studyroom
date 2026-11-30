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
/* ==========================================================================
   文章阅读器
   令牌与 C 端列表页完全同源（c-tokens.css）：12px 卡片圆角、24 的节奏、
   28/18 的字阶。详情页与列表页保持同一视觉重量，点进去不再有"变了一套皮"的跳变。
   唯一破例的是正文字号 16px —— 阅读正文比列表的 14px 正文大一号，
   这是长文可读性的硬要求，不是随手加大的。
   ========================================================================== */
.reader {
  max-width: 860px;
  margin: 0 auto;
}

.reader__back {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  margin-bottom: var(--c-space-2);
  padding: 4px 0;
  font-size: var(--c-font-body);
  color: var(--c-text-sub);
  cursor: pointer;
  background: none;
  border: none;
  transition: color var(--duration-fast) ease;
}

.reader__back:hover {
  color: var(--c-primary);
}

.reader__card {
  padding: var(--c-space-4) var(--c-space-4) var(--c-space-3);
  background-color: var(--c-surface);
  border-radius: var(--c-radius-card);
  box-shadow: var(--c-shadow-card);
}

.reader__card--empty {
  padding: var(--c-space-4);
}

.reader__head {
  padding-bottom: var(--c-space-3);
  border-bottom: 1px solid var(--c-border);
}

/* 内容类型标识：浅蓝底是公告 / 资讯的识别点，与列表页的浅色标签同源 */
.reader__kind {
  display: inline-block;
  padding: 2px 8px;
  font-size: var(--c-font-tag);
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--c-primary);
  background-color: var(--c-primary-soft);
  border-radius: var(--c-radius-tag);
}

.reader__title {
  margin-top: var(--c-space-2);
  font-size: var(--c-font-h1);
  font-weight: 700;
  line-height: 1.4;
  letter-spacing: -0.02em;
  color: var(--c-text-h1);
  text-wrap: balance;
}

/* meta 不用等宽字：只有数字需要对齐，整段 mono 会让中文日期显得机械 */
.reader__meta {
  margin-top: var(--c-space-1);
  font-size: var(--c-font-meta);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-meta);
}

.reader__cover {
  margin: var(--c-space-3) 0 0;
  overflow: hidden;
  background-color: var(--c-surface-sunken);
  border-radius: var(--c-radius-control);
}

.reader__cover img {
  display: block;
  width: 100%;
  max-height: 380px;
  object-fit: cover;
}

/* 正文：16px / 1.9 行高 / 段距 16，中文长文阅读基准 */
.reader__body {
  padding: var(--c-space-3) 0 var(--c-space-1);
}

.reader__body p {
  margin-bottom: var(--c-space-2);
  font-size: 16px;
  line-height: 1.9;
  color: var(--c-text-body);
  white-space: pre-line;
  letter-spacing: 0.01em;
}

.reader__body p:last-child {
  margin-bottom: 0;
}

.reader__blank {
  color: var(--c-text-meta);
}

.reader__foot {
  display: flex;
  gap: var(--c-space-2);
  align-items: center;
  justify-content: space-between;
  margin-top: var(--c-space-3);
  padding-top: var(--c-space-2);
  font-size: var(--c-font-meta);
  line-height: var(--c-lh-meta);
  color: var(--c-text-meta);
  border-top: 1px solid var(--c-border);
}

.reader__more {
  flex-shrink: 0;
  padding: 0;
  font-size: var(--c-font-body);
  color: var(--c-primary);
  cursor: pointer;
  background: none;
  border: none;
  transition: color var(--duration-fast) ease;
}

.reader__more:hover {
  color: var(--c-primary-deep);
}

@media (max-width: 768px) {
  .reader__card {
    padding: var(--c-card-pad) var(--c-card-pad) var(--c-space-2);
  }

  .reader__card--empty {
    padding: var(--c-card-pad);
  }

  .reader__title {
    line-height: 1.45;
  }

  .reader__body p {
    line-height: 1.85;
  }

  .reader__cover {
    margin-top: var(--c-space-2);
  }

  /* 移动端底栏只留返回入口，版权说明挤成两行反而占地方 */
  .reader__foot span {
    display: none;
  }

  .reader__foot {
    justify-content: flex-end;
  }
}
</style>
