<!-- 表格骨架屏：首次进页占位，避免加载时布局塌陷与转圈闪烁 -->
<template>
  <div class="br-table-skeleton" role="status" :aria-label="ariaLabel">
    <div class="bts-row bts-head" :style="{ gridTemplateColumns: gridColumns }">
      <span v-for="c in cols" :key="'h' + c" class="bts-cell bts-head-cell"></span>
    </div>
    <div v-for="r in rows" :key="r" class="bts-row" :style="{ gridTemplateColumns: gridColumns }">
      <span v-for="c in cols" :key="'r' + c" class="bts-cell"><i class="bts-bar"></i></span>
    </div>
  </div>
</template>

<script setup name="BrTableSkeleton">
defineProps({
  rows: { type: Number, default: 6 },
  cols: { type: Number, default: 6 },
  ariaLabel: { type: String, default: '内容加载中' }
})
const gridColumns = 'repeat(auto-fit, minmax(90px, 1fr))'
</script>

<style scoped>
.br-table-skeleton {
  border: 1px solid var(--br-border);
  border-radius: var(--br-radius-lg);
  background: var(--br-card);
  overflow: hidden;
}

.bts-row {
  display: grid;
  align-items: center;
  gap: var(--br-space-3);
  padding: 13px var(--br-space-4);
  border-bottom: 1px solid var(--br-border);
}

.bts-row:last-child {
  border-bottom: none;
}

.bts-head {
  background: var(--br-hover);
}

.bts-cell {
  min-width: 0;
}

.bts-head-cell {
  height: 12px;
  border-radius: var(--br-radius-sm);
  background: var(--br-border);
}

.bts-bar {
  display: block;
  height: 12px;
  border-radius: var(--br-radius-sm);
  background: linear-gradient(90deg, var(--br-hover) 25%, var(--br-border) 37%, var(--br-hover) 63%);
  background-size: 400% 100%;
  animation: bts-shimmer 1.4s ease infinite;
}

@keyframes bts-shimmer {
  0% { background-position: 100% 50%; }
  100% { background-position: 0 50%; }
}

@media (prefers-reduced-motion: reduce) {
  .bts-bar { animation: none; }
}
</style>
