<template>
  <el-tag
    :type="meta.type"
    :icon="meta.icon"
    :size="size"
    :class="['br-status-tag', { 'cst-stale': stale }]"
    :style="clickable ? 'cursor:pointer' : ''"
    :role="clickable ? 'button' : null"
    :tabindex="clickable ? 0 : null"
    :title="tip"
    :aria-label="aria"
    @click="onClick"
    @keydown.enter.prevent="onClick"
    @keydown.space.prevent="onClick"
  >{{ text }}</el-tag>
</template>

<script setup name="BrStatusTag">
import {
  cstLabel, cstType, cstIcon, cstDesc,
  docStatusLabel, docStatusType, docStatusIcon,
  declareStatusLabel, declareStatusType, declareStatusIcon,
  declResultLabel, declResultType, declResultIcon
} from '@/utils/bonded'

const props = defineProps({
  // customs 海关状态 / doc 单据状态 / declare 备案状态 / result 回执状态
  kind: { type: String, required: true },
  code: [String, Number],
  // 单据状态需海关状态参与派生（03 申报中）
  secondary: [String, Number],
  stale: Boolean,
  clickable: Boolean,
  size: String
})
const emit = defineEmits(['click'])

const meta = computed(() => {
  const c = props.code
  if (props.kind === 'doc') return { label: docStatusLabel(c, props.secondary), type: docStatusType(c, props.secondary), icon: docStatusIcon(c), desc: '' }
  if (props.kind === 'declare') return { label: declareStatusLabel(c), type: declareStatusType(c), icon: declareStatusIcon(c), desc: '' }
  if (props.kind === 'result') return { label: declResultLabel(c || 'PENDING'), type: declResultType(c || 'PENDING'), icon: declResultIcon(c), desc: '' }
  return { label: cstLabel(c), type: cstType(c), icon: cstIcon(c), desc: cstDesc(c) }
})

const text = computed(() => meta.value.label + (props.stale ? ' · 超时' : ''))
const tip = computed(() => [meta.value.desc, props.clickable ? '点击查看回执详情' : ''].filter(Boolean).join(' · '))
const aria = computed(() => (props.clickable ? `${text.value}，点击查看回执详情` : text.value))

function onClick(e) {
  if (props.clickable) emit('click', e)
}
</script>

<style scoped>
/* 海关状态超时派生标红：不改库值，仅提醒打开客户端采集 */
.cst-stale {
  border: 1px dashed var(--el-color-danger);
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
}
.br-status-tag:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}
</style>
