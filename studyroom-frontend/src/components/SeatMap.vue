<script setup>
/**
 * 座位矩阵
 *
 * - 按 row / col 还原真实排布，缺失的列用占位保持对齐
 * - available：白底蓝边可点；reserved：灰底灰字禁用；selected：主蓝底白字
 * - 点击回传的是座位 id（seatId），不是 seatNo —— 提交预约用的是 id
 * - landmark（1 讲台 / 2 入口）渲染为座位图顶部的方位条
 */
import { computed } from 'vue'

const props = defineProps({
  /** @type {Array<{id:number, seatNo:string, row:number, col:number, landmark:number, seatVisualStatus:'available'|'reserved'}>} */
  seats: { type: Array, default: () => [] },
  /** 当前选中的座位 id */
  modelValue: { type: [Number, String], default: null },
})

const emit = defineEmits(['update:modelValue', 'select'])

const maxCol = computed(() => props.seats.reduce((max, seat) => Math.max(max, seat.col || 0), 1))

/** 行分组：A、B、C… 按 row 升序，列按 col 升序，空缺补 null */
const rows = computed(() => {
  const map = new Map()
  props.seats.forEach((seat) => {
    if (!map.has(seat.row)) map.set(seat.row, [])
    map.get(seat.row).push(seat)
  })

  return [...map.keys()]
    .sort((a, b) => a - b)
    .map((row) => {
      const cells = new Array(maxCol.value).fill(null)
      map.get(row).forEach((seat) => {
        const index = seat.col - 1
        if (index >= 0 && index < cells.length) cells[index] = seat
      })
      return { row, letter: String.fromCharCode(64 + row), cells }
    })
})

/** 方位标识：同时存在讲台与入口时合并展示 */
const landmarkText = computed(() => {
  const marks = new Set(props.seats.map((seat) => seat.landmark).filter(Boolean))
  if (marks.has(1) && marks.has(2)) return '讲台 / 入口'
  if (marks.has(1)) return '讲台'
  if (marks.has(2)) return '入口'
  return ''
})

const isSelected = (seat) => seat.id === props.modelValue

function pick(seat) {
  if (seat.seatVisualStatus === 'reserved') return
  emit('update:modelValue', seat.id)
  emit('select', seat)
}
</script>

<template>
  <div class="seatmap">
    <div v-if="landmarkText" class="seatmap__landmark">
      <span class="seatmap__landmark-text">{{ landmarkText }}</span>
    </div>

    <div class="seatmap__grid" :style="{ '--cols': maxCol }">
      <template v-for="row in rows" :key="row.row">
        <span class="seatmap__row" aria-hidden="true">{{ row.letter }}</span>
        <template v-for="(seat, index) in row.cells" :key="`${row.row}-${index}`">
          <span v-if="!seat" class="seatmap__gap" aria-hidden="true"></span>
          <button
            v-else
            type="button"
            class="seat"
            :class="{
              'is-reserved': seat.seatVisualStatus === 'reserved',
              'is-selected': seat.seatVisualStatus !== 'reserved' && isSelected(seat),
            }"
            :disabled="seat.seatVisualStatus === 'reserved'"
            :aria-pressed="isSelected(seat)"
            :title="`${seat.seatNo}${seat.seatVisualStatus === 'reserved' ? ' · 已被预约' : ' · 可预约'}`"
            @click="pick(seat)"
          >
            {{ seat.seatNo }}
          </button>
        </template>
      </template>
    </div>
  </div>
</template>

<style scoped>
.seatmap {
  width: 100%;
}

/* 方位条：讲台 / 入口 */
.seatmap__landmark {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 28px;
  margin-bottom: var(--c-space-3);
  background-color: var(--c-surface-sunken);
  border-radius: var(--c-radius-control);
}

.seatmap__landmark-text {
  font-size: var(--c-font-meta);
  letter-spacing: 0.32em;
  color: var(--c-text-sub);
}

.seatmap__grid {
  display: grid;
  grid-template-columns: 18px repeat(var(--cols), minmax(0, 1fr));
  gap: var(--c-space-1);
  align-items: center;
}

.seatmap__row {
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  color: var(--c-text-meta);
  text-align: center;
}

.seatmap__gap {
  height: 42px;
}

.seat {
  display: grid;
  height: 42px;
  min-width: 0;
  padding: 0;
  overflow: hidden;
  font-family: var(--font-mono);
  font-size: var(--c-font-meta);
  color: var(--c-primary);
  background-color: var(--c-surface);
  border: 1px solid #b9d6ff;
  border-radius: var(--c-radius-control);
  cursor: pointer;
  place-items: center;
  transition: background-color var(--duration-fast) ease, border-color var(--duration-fast) ease,
    color var(--duration-fast) ease, transform var(--duration-fast) ease;
}

.seat:hover:not(:disabled, .is-selected) {
  background-color: var(--c-primary-soft);
  border-color: var(--c-primary);
}

.seat:active:not(:disabled) {
  transform: scale(0.96);
}

/* 已占 */
.seat.is-reserved {
  color: var(--c-text-meta);
  background-color: var(--c-surface-sunken);
  border-color: var(--c-border);
  cursor: not-allowed;
}

/* 选中 */
.seat.is-selected {
  font-weight: 600;
  color: #fff;
  background-color: var(--c-primary);
  border-color: var(--c-primary);
  box-shadow: 0 2px 6px rgb(22 119 255 / 28%);
}

@media (max-width: 768px) {
  .seatmap__grid {
    gap: 6px;
  }

  .seat {
    height: 34px;
    font-size: 11px;
    border-radius: 6px;
  }

  .seatmap__gap {
    height: 34px;
  }

  .seatmap__landmark {
    height: 26px;
    margin-bottom: var(--c-space-2);
  }

  .seatmap__landmark-text {
    font-size: var(--c-font-meta);
    letter-spacing: 0.24em;
  }
}
</style>
