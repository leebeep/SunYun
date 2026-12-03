<template>
  <span class="sh-cell">{{ title }}<el-tooltip ref="tipRef" raw-content :content="html" placement="top" effect="light" popper-class="status-help-popper" :trigger="['hover', 'click']">
    <span class="status-help" tabindex="0" role="button" :aria-label="`查看${title}说明`" @keydown.enter.prevent="openTip" @keydown.space.prevent="openTip">?</span>
  </el-tooltip></span>
</template>

<script setup name="StatusHelp">
import { computed } from 'vue'
// 列头状态帮助：「说明」文字入口 + 悬浮/点击/键盘释义。help 支持两种形态：
// 1) 结构化对象 { intro, items: [{ code, label, desc, type }], note }（utils/bonded.js 的 *Help 文案）
//    逐行排版：徽标色与列表 el-tag 对应，弹层固定宽度不再横向拉宽
// 2) 多行纯文本（兜底，按行分段）
// 入口用自绘描边圆环 + 文字问号，不用 QuestionFilled：该图标本体是填满视口的实心圆盘
// （单 path 3 子路径，问号为反向镂空），叠任何底色都会画成「白盘 + 灰 ?」、方底四角外漏。
const props = defineProps({
  title: { type: String, default: '' },
  help: { type: [Object, String], default: '' }
})
const tipRef = ref(null)
const openTip = () => tipRef.value?.onOpen()
const esc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
// 徽标配色与全站 light tag 同源（R5）：文字用加深档令牌（暗色自动回落 EP 基色），
// 底色/边框仍是 *-light-9 / *-light-7，与列表 el-tag 视觉完全一致
const badgeStyle = t => {
  const v = { primary: 'primary', success: 'success', warning: 'warning', danger: 'danger', info: 'info' }[t] || 'info'
  return `color:var(--br-tag-text-${v});background:var(--el-color-${v}-light-9);border:1px solid var(--el-color-${v}-light-7)`
}
const html = computed(() => {
  const h = props.help
  if (typeof h === 'string') {
    return String(h || '').split('\n').map(l => `<div class="shp-line">${esc(l)}</div>`).join('')
  }
  const o = h || {}
  let s = ''
  if (o.intro) s += `<div class="shp-intro">${esc(o.intro)}</div>`
  if (Array.isArray(o.items) && o.items.length) {
    s += '<div class="shp-items">' + o.items.map(it =>
      `<span class="shp-badge" style="${badgeStyle(it.type)}">${esc(it.code)} ${esc(it.label)}</span><span class="shp-desc">${esc(it.desc)}</span>`
    ).join('') + '</div>'
  }
  if (o.note) s += `<div class="shp-note">${esc(o.note)}</div>`
  return s
})
</script>

<style scoped>
/* 标题与入口同行居中对齐（原 vertical-align 负值会让图标沉半格） */
.sh-cell {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
}
.status-help {
  position: relative;
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 15px;
  height: 15px;
  /* 表头底色是 --br-hover(#f1f5f9)，用 --br-border(#e8ecf1) 画环几乎看不见，取 muted 的 45% */
  border: 1px solid rgba(92, 107, 128, .45);
  border-color: color-mix(in srgb, var(--br-muted, #5c6b80) 45%, transparent); /* stylelint-disable-line color-no-hex -- var 回退值 */
  border-radius: 50%;
  background: transparent;
  color: var(--br-muted, #5c6b80); /* stylelint-disable-line color-no-hex -- var 回退值 */
  font-size: 12px;
  font-weight: 600;
  line-height: 1;
  cursor: help;
  transition: color .15s ease, border-color .15s ease, background-color .15s ease;
}
/* 视觉圆环 15px（与原问号点同占宽），热区四周外扩至 25px 满足可点击尺寸 */
.status-help::after {
  content: '';
  position: absolute;
  inset: -5px;
  border-radius: 50%;
}
.status-help:hover,
.status-help:focus-visible {
  border-color: var(--br-primary-text);
  color: var(--br-primary-text);
  background: var(--el-color-primary-light-9);
}
.status-help:focus-visible {
  outline: 2px solid var(--br-primary-text);
  outline-offset: 1px;
}
</style>

<style>
/* 弹层内容经 raw-content 注入 body（teleport），样式必须全局 */
.status-help-popper {
  max-width: 430px;
  padding: 10px 14px;
  font-size: 12px;
  line-height: 1.6;
}
.status-help-popper .shp-intro {
  font-weight: 600;
  color: var(--el-text-color-primary);
  margin-bottom: 6px;
}
/* 徽标列宽取最宽徽标（max-content），描述列对齐成可扫读的两栏 */
.status-help-popper .shp-items {
  display: grid;
  grid-template-columns: max-content 1fr;
  gap: 5px 10px;
  align-items: start;
}
.status-help-popper .shp-badge {
  justify-self: start;
  white-space: nowrap;
  padding: 0 8px;
  border-radius: 4px;
  line-height: 20px;
}
.status-help-popper .shp-desc {
  color: var(--el-text-color-regular);
}
.status-help-popper .shp-note {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--el-border-color);
  color: var(--el-text-color-secondary);
}
.status-help-popper .shp-line {
  margin: 3px 0;
  line-height: 1.6;
}
</style>
