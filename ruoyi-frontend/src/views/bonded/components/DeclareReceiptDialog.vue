<template>
  <el-dialog :model-value="modelValue" class="br-dialog" :title="dialogTitle" width="860px" append-to-body destroy-on-close @update:model-value="v => emit('update:modelValue', v)">
    <br-table-skeleton v-if="loading && !logs.length" :rows="4" :cols="6" aria-label="申报记录加载中" />
    <br-empty v-else-if="!logs.length" description="该单据暂无申报记录" :image-size="64" />
    <div v-else v-loading="loading" class="log-list">
      <div v-if="latest" class="sum">
        <b>共 {{ logs.length }} 次申报</b>
        <span class="sep">｜</span>
        <span>最新结果：<br-status-tag kind="result" :code="latest.resultStatus" /></span>
        <span class="sep">｜</span>
        <span>{{ latest.resultTime || latest.createTime || '-' }}</span>
      </div>

      <div v-for="(row, i) in logs" :key="row.id" class="card" :class="{ 'log-focus': isFocus(row) }">
        <div class="card-h" role="button" tabindex="0" :aria-expanded="isOpen(row.id)" @click="toggle(row.id)" @keydown.enter.prevent="toggle(row.id)" @keydown.space.prevent="toggle(row.id)">
          <br-status-tag kind="result" :code="row.resultStatus" />
          <span class="exe">{{ executeLabel(row.executeType) }}</span>
          <span class="biz">{{ bizTypeLabel(row.bizType) }}</span>
          <span v-if="i === 0" class="badge">最新</span>
          <span class="t">{{ row.resultTime || row.createTime || '-' }}</span>
          <span class="chev" :class="{ open: isOpen(row.id) }" aria-hidden="true">›</span>
        </div>
        <div v-if="!isOpen(row.id)" class="card-s">{{ row.msg || '暂无回执消息' }}</div>
        <div v-show="isOpen(row.id)" class="card-b">
          <div class="sec">海关回执</div>
          <div class="quote" :class="{ bad: isBadResult(row.resultStatus) }">{{ row.msg || '暂无回执消息' }}</div>
          <div class="sec">申报过程</div>
          <el-empty v-if="!historyOf(row).length" description="暂无回执记录" :image-size="48" />
          <div v-else class="tl">
            <div v-for="(h, j) in historyOf(row)" :key="j" class="tl-i" :class="resultTone(h.resultStatus)">
              <div class="ts">{{ h.resultTime || '-' }}</div>
              <div class="tl-row">
                <br-status-tag v-if="h.resultStatus" kind="result" :code="h.resultStatus" size="small" />
                <span class="tl-msg">{{ h.msg || '海关已受理，返回预录入编号' }}</span>
              </div>
            </div>
          </div>
          <div class="kv">
            <span><b>预录入编号</b><span class="mono">{{ row.uuid || '待海关受理' }}</span></span>
            <span><b>申报时间</b>{{ row.createTime || '-' }}</span>
            <span v-if="row.resultTime"><b>结果时间</b>{{ row.resultTime }}</span>
            <span><b>结果来源</b>{{ sourceLabel(row.receiptSource) }}</span>
            <span v-if="row.queryCount"><b>手动查询</b>{{ row.queryCount }} 次</span>
          </div>
        </div>
      </div>
      <div v-if="logs.length >= PAGE_SIZE" class="limit-tip">仅显示最近 {{ PAGE_SIZE }} 条申报记录</div>
    </div>
    <template #footer><el-button @click="emit('update:modelValue', false)">关 闭</el-button></template>
  </el-dialog>
</template>

<script setup name="DeclareReceiptDialog">
import { listDeclareLog } from '@/api/bonded/biz'
import { declareBizTypes } from '@/utils/bonded'
import BrStatusTag from './BrStatusTag.vue'

const props = defineProps({
  modelValue: Boolean,
  bizTable: String,
  bizId: [Number, String],
  bizNo: String,
  // 从申报看板进入时传入当前日志行 id：加载后自动展开该条并滚动定位
  focusId: [Number, String]
})
const emit = defineEmits(['update:modelValue'])
const PAGE_SIZE = 50
const logs = ref([])
const loading = ref(false)
const expanded = ref([])

// 单据中文名字段映射（仅展示用，接口仍按 bizTable 查询）
const BIZ_TABLE_NAMES = {
  br_inbound: '入库单',
  br_outbound: '出库单',
  br_issue: '发料单',
  br_receive: '收料单',
  br_work_order: '维修工单',
  br_material: '物料'
}
const docName = computed(() => BIZ_TABLE_NAMES[props.bizTable] || '单据')
const dialogTitle = computed(() => `海关回执 · ${docName.value} ${props.bizNo || ('#' + (props.bizId ?? '-'))}`)
const latest = computed(() => logs.value[0])

const isFocus = row => props.focusId != null && String(row.id) === String(props.focusId)
const isOpen = id => expanded.value.includes(id)
function toggle(id) {
  expanded.value = isOpen(id) ? expanded.value.filter(x => x !== id) : [...expanded.value, id]
}

function executeLabel(v) {
  return { '1': '备案', '2': '变更', '3': '作废' }[v] || v || '-'
}

// 申报业务类型代码（PTO2 等）→ 中文名，复用 declareBizTypes 既有映射
function bizTypeLabel(v) {
  if (!v) return '-'
  return declareBizTypes.find(o => o.value === v)?.label || v
}

/** 定位到指定申报记录：展开该条 + 滚动到视口中部；无 focusId 时默认展开最新一条 */
function locateFocusRow() {
  const target = logs.value.find(isFocus) || logs.value[0]
  if (!target) return
  expanded.value = [target.id]
  if (props.focusId != null) {
    nextTick(() => {
      document.querySelector('.log-focus')?.scrollIntoView({ block: 'center' })
    })
  }
}

/** 回执来源文案：1 系统自动采集 / 2 手动查询 */
function sourceLabel(v) {
  if (!v) return '-'
  return { '1': '系统自动采集', '2': '手动查询' }[v] || '未知来源'
}

// 退单/失败类结果：回执引用块用红色边
function isBadResult(c) { return c === '3' || c === 'N' }

// 时间线节点色调：通过=绿、退单/失败=红、转人工=橙、其余=蓝
function resultTone(c) {
  if (c === '1' || c === 'Y') return 'ok'
  if (c === '3' || c === 'N') return 'bad'
  if (c === '2') return 'warn'
  return ''
}

/** 解析 receipt_history JSON 数组（[{source,resultStatus,msg,resultTime}]），失败返回空 */
function historyOf(row) {
  if (!row || !row.receiptHistory) return []
  try { return JSON.parse(row.receiptHistory) || [] } catch (e) { return [] }
}

function load() {
  if (!props.bizId) { logs.value = []; return }
  loading.value = true
  listDeclareLog({ bizTable: props.bizTable, bizId: props.bizId, pageNum: 1, pageSize: PAGE_SIZE }).then(r => {
    logs.value = r.rows || []
    loading.value = false
    locateFocusRow()
  }).catch(() => { loading.value = false })
}

// 关闭后焦点回归打开弹窗的元素（状态 tag / 回执详情按钮），键盘用户不必重新 Tab 整页
let opener = null
watch(() => props.modelValue, v => {
  if (v) {
    opener = document.activeElement
    load()
  } else {
    const back = opener
    opener = null
    nextTick(() => { if (back && typeof back.focus === 'function') back.focus() })
  }
})
</script>

<style scoped>
.log-list { max-height: 60vh; overflow-y: auto; }

/* 汇总条 */
.sum { display: flex; align-items: center; gap: 8px; background: var(--el-color-primary-light-9); border: 1px solid var(--el-color-primary-light-8); border-radius: 8px; padding: 9px 14px; font-size: 13px; margin-bottom: 12px; color: var(--br-text); }
.sum b { color: var(--br-tag-text-primary, var(--el-color-primary)); }
.sum .sep { color: var(--br-muted); }

/* 记录卡片 */
.card { border: 1px solid var(--br-border, var(--el-border-color-lighter)); border-radius: 10px; margin-bottom: 10px; overflow: hidden; background: var(--el-bg-color); }
.card.log-focus { border-color: var(--el-color-primary-light-7); box-shadow: 0 0 0 1px var(--el-color-primary-light-7); }
.card-h { display: flex; align-items: center; gap: 10px; padding: 11px 14px; cursor: pointer; min-width: 0; }
.card-h .exe { font-size: 13px; font-weight: 600; color: var(--br-text); }
.card-h .biz { font-size: 12px; color: var(--br-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.card-h .badge { font-size: 11px; background: var(--el-color-primary); color: var(--el-color-white); border-radius: 4px; padding: 1px 6px; }
.card-h .t { margin-left: auto; font-size: 12px; color: var(--br-muted); white-space: nowrap; }
.card-h .chev { font-size: 16px; color: var(--br-muted); transition: transform .2s; display: inline-block; }
.card-h .chev.open { transform: rotate(90deg); }
.card-s { padding: 0 14px 10px; font-size: 12px; color: var(--br-muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.card-b { padding: 2px 14px 12px; border-top: 1px dashed var(--el-border-color-lighter); }

/* 分区小标题 */
.sec { font-size: 12px; font-weight: 600; color: var(--br-text); margin: 12px 0 8px; display: flex; align-items: center; gap: 6px; }
.sec::before { content: ""; width: 3px; height: 12px; background: var(--el-color-primary); border-radius: 2px; }

/* 回执引用块 */
.quote { border-left: 3px solid var(--el-color-primary); background: var(--el-color-primary-light-9); border-radius: 0 8px 8px 0; padding: 9px 12px; font-size: 13px; line-height: 1.7; color: var(--br-text); word-break: break-word; }
.quote.bad { border-left-color: var(--el-color-danger); background: var(--el-color-danger-light-9); }

/* 申报过程时间线 */
.tl { margin: 0 0 4px 6px; padding-left: 16px; border-left: 2px solid var(--el-border-color-lighter); }
.tl-i { position: relative; padding: 0 0 12px 10px; }
.tl-i::before { content: ""; position: absolute; left: -25px; top: 3px; width: 10px; height: 10px; border-radius: 50%; background: var(--el-bg-color); border: 2px solid var(--el-color-primary); }
.tl-i.ok::before { border-color: var(--el-color-success); background: var(--el-color-success); }
.tl-i.bad::before { border-color: var(--el-color-danger); background: var(--el-color-danger); }
.tl-i.warn::before { border-color: var(--el-color-warning); background: var(--el-color-warning); }
.tl-i .ts { font-size: 12px; color: var(--br-muted); margin-bottom: 2px; }
.tl-row { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.tl-msg { font-size: 12px; color: var(--br-muted); word-break: break-word; }

/* 底部键值条 */
.kv { display: flex; flex-wrap: wrap; gap: 6px 26px; font-size: 12px; color: var(--br-muted); background: var(--el-fill-color-light); border: 1px solid var(--el-border-color-lighter); border-radius: 8px; padding: 8px 12px; margin-top: 10px; }
.kv b { font-weight: 600; color: var(--br-text); margin-right: 5px; }
.kv .mono { font-family: Consolas, Menlo, monospace; }

.limit-tip { margin-top: var(--br-space-2); font-size: 12px; color: var(--br-muted); }
</style>
