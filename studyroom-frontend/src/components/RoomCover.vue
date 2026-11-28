<script setup>
/**
 * 自习室封面插画（纯 CSS/SVG，不依赖外链图片，离线也不会有占位裂图）
 * tone 与分类配色一一对应，保证同一分类的封面观感统一。
 */
defineProps({
  tone: { type: String, default: 'blue' },
  /** 无障碍描述，默认按装饰处理 */
  alt: { type: String, default: '' },
})
</script>

<template>
  <div class="room-cover" :class="`room-cover--${tone}`" role="img" :aria-label="alt || undefined">
    <svg class="room-cover__art" viewBox="0 0 320 180" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
      <circle class="room-cover__glow" cx="254" cy="42" r="36" />

      <!-- 窗 -->
      <g class="room-cover__line">
        <rect x="232" y="26" width="58" height="46" rx="3" />
        <path d="M261 26v46M232 49h58" />
      </g>

      <!-- 长桌 + 桌腿 -->
      <g class="room-cover__line">
        <path d="M74 116h172" stroke-width="3" />
        <path d="M88 119v24M232 119v24" />
      </g>

      <!-- 三把椅子 -->
      <g class="room-cover__solid">
        <rect x="94" y="94" width="28" height="16" rx="3" />
        <rect x="138" y="94" width="28" height="16" rx="3" />
        <rect x="182" y="94" width="28" height="16" rx="3" />
      </g>

      <!-- 台灯 -->
      <g class="room-cover__line">
        <path d="M124 116v10M168 116v10M212 116v10" />
        <path d="M206 94V70h16" />
        <path d="M218 66l4 10h-12l4-10Z" />
      </g>

      <!-- 绿植 -->
      <g class="room-cover__line">
        <path d="M268 142v-16" />
        <path d="M268 130c-9-1-13-9-13-15 8 0 13 6 13 15Z" />
        <path d="M268 126c1-7 7-11 13-10-1 6-6 10-13 10Z" />
        <path d="M258 142h20l-3 12h-14Z" />
      </g>
    </svg>
  </div>
</template>

<style scoped>
.room-cover {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  background-image: linear-gradient(135deg, var(--tone-from), var(--tone-to));
}

.room-cover__art {
  width: 100%;
  height: 100%;
  color: var(--tone-ink);
}

.room-cover__glow {
  fill: var(--tone-ink);
  opacity: 0.12;
}

.room-cover__line {
  fill: none;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
  opacity: 0.62;
}

.room-cover__solid {
  fill: #fff;
  opacity: 0.82;
}

/* 分类配色 */
.room-cover--blue {
  --tone-from: #eaf2ff;
  --tone-to: #cfe2ff;
  --tone-ink: #1677ff;
}

.room-cover--green {
  --tone-from: #e9f9f2;
  --tone-to: #c8efe0;
  --tone-ink: #0f9d76;
}

.room-cover--amber {
  --tone-from: #fdf4e4;
  --tone-to: #f9e2b7;
  --tone-ink: #d9930a;
}

.room-cover--violet {
  --tone-from: #f1eeff;
  --tone-to: #ded6ff;
  --tone-ink: #6d5bd0;
}
</style>
