<template>
  <div class="p2">
    <page-header title="联网看板" description="每张单向海关报到哪一步了：待采集 → 已申报 → 通过／退单，附每步时间" :help="{ intro: '超时标红＝企业那台装客户端的电脑没开机', note: '开机后系统自动继续采集' }" />
    <!-- 自动申报开关 + 补偿操作 -->
    <el-card shadow="never" class="mb16">
      <div class="switch-bar">
        <div class="switch-left">
          <span class="switch-title">自动申报</span>
          <el-switch v-model="autoPush" :disabled="!canEdit" @change="onSwitchChange" />
          <span class="switch-desc">{{ autoPush ? '开：单据审核通过 / 物料保存后自动申报（写入镜像库），由海关客户端采集' : '关：单据滞留待申报，可通过【立即补报待申报】人工申报' }}</span>
        </div>
        <div class="switch-actions">
          <template v-if="canEdit">
            <el-button icon="Refresh" :loading="pushing" :disabled="!autoPush" :title="autoPush ? '将开关关闭期间滞留的待申报单据（审核通过但未写入镜像库）批量补报' : '自动申报已关闭，开关打开后才可补报'" @click="onPushPending">立即补报待申报</el-button>
            <el-tooltip :disabled="queryReady" content="主动查询不可用：公服查询接口未配置完整。公服平台注册后，在 参数设置 填写 br.query.api.appKey 与 br.query.api.privateKey（接口地址已预置），保存后约 1 分钟内自动启用" placement="top">
              <span style="margin-left: 12px; display: inline-block">
                <el-button icon="Search" :loading="querying" :disabled="!queryReady || querying" @click="onQueryReceipt">立即主动查询</el-button>
              </span>
            </el-tooltip>
          </template>
          <el-button icon="InfoFilled" :style="canEdit ? 'margin-left: 12px' : ''" @click="legendOpen = true">状态图例</el-button>
          <el-button icon="Connection" @click="linkOpen = true">数据链路</el-button>
        </div>
      </div>
    </el-card>

    <!-- 状态图例弹窗（三组分栏小表格，组名表达主语；窄屏自动堆叠） -->
    <el-dialog v-model="legendOpen" title="状态图例" width="900px" append-to-body>
      <div class="legend-tables">
        <div class="legend-table">
          <div class="legend-caption sync">系统链路</div>
          <table>
            <tbody>
              <tr><td class="lg-key"><span class="lg-tag info">未同步镜像</span></td><td class="lg-val">尚未写入镜像库</td></tr>
              <tr><td class="lg-key"><span class="lg-tag primary">已同步镜像</span></td><td class="lg-val">等客户端采集；超时标红提醒打开客户端</td></tr>
              <tr><td class="lg-key"><span class="lg-tag primary">已同步海关</span></td><td class="lg-val">海关已受理，可主动查询</td></tr>
              <tr><td class="lg-key"><span class="lg-tag danger">采集超时</span></td><td class="lg-val">历史遗留状态，收到回执后自动归位</td></tr>
            </tbody>
          </table>
        </div>
        <div class="legend-table">
          <div class="legend-caption cst">海关侧</div>
          <table>
            <tbody>
              <tr><td class="lg-key"><span class="lg-tag primary">海关处理中</span></td><td class="lg-val">收到处理中回执，等最终结果，可主动查询</td></tr>
              <tr><td class="lg-key"><span class="lg-tag success">入库成功/审核通过</span></td><td class="lg-val">海关终态成功</td></tr>
              <tr><td class="lg-key"><span class="lg-tag danger">入库失败/退单</span></td><td class="lg-val">查看回执消息，改单后变更重报</td></tr>
              <tr><td class="lg-key"><span class="lg-tag warn">海关转人工</span></td><td class="lg-val">等海关人工审核结果</td></tr>
              <tr><td class="lg-key"><span class="lg-tag info">已作废</span></td><td class="lg-val">归档，不可再报</td></tr>
            </tbody>
          </table>
        </div>
        <div class="legend-table">
          <div class="legend-caption danger">异常处置</div>
          <table>
            <tbody>
              <tr><td class="lg-key"><span class="lg-tag stale">已同步镜像·超时</span></td><td class="lg-val">打开客户端采集 → 仍无回执联系运维</td></tr>
              <tr><td class="lg-key"><span class="lg-tag danger">入库失败 / 退单</span></td><td class="lg-val">查看回执错误信息 → 修改单据 → 变更重报</td></tr>
            </tbody>
          </table>
        </div>
      </div>
    </el-dialog>

    <!-- 数据链路弹窗（方案A）：一张单从系统到海关走哪几步、现在在谁手上。
         与状态图例分工：图例＝单个标签的含义（字典），链路＝步骤顺序与卡点处置（地图）；
         步骤标签复用图例 .lg-tag 同源配色，保证与列表实际标签一致（R7） -->
    <el-dialog v-model="linkOpen" title="数据链路" width="900px" append-to-body>
      <div class="link-body">
        <div class="link-flow">
          <div v-for="s in linkSteps" :key="s.no" class="link-step">
            <div class="link-card">
              <div class="link-no">第 {{ s.no }} 步</div>
              <div class="link-ic"><el-icon><component :is="s.icon" /></el-icon></div>
              <div class="link-ttl">{{ s.title }}</div>
              <span class="link-who">{{ s.who }}</span>
              <div class="link-txt">{{ s.desc }}</div>
              <div v-if="s.tags" class="link-tags">
                <span v-for="t in s.tags" :key="t.cls + t.text" class="lg-tag" :class="t.cls">{{ t.text }}</span>
              </div>
            </div>
            <span v-if="s.no < linkSteps.length" class="link-arrow">›</span>
          </div>
        </div>

        <div class="link-back">
          <el-icon><Refresh /></el-icon>
          <b>结果原路回来</b>
          <span class="link-back-txt">海关把结论回给公服 → 公服推给客户端 → 客户端写回系统。页面每 60 秒自己刷新，你不用点。</span>
          <span class="lg-tag success">入库成功 / 审核通过</span>
          <span class="lg-tag danger">退单</span>
        </div>

        <div class="link-hd">卡住了怎么看（每一步对应的现象与你要做的事）</div>
        <div class="link-brs">
          <div v-for="b in linkStucks" :key="b.cls" class="link-br" :class="b.cls">
            <div class="link-brhd"><el-icon><component :is="b.icon" /></el-icon>{{ b.title }}</div>
            <p>{{ b.txt }}</p>
          </div>
        </div>

        <div class="link-foot">
          想知道某个状态标签的含义，看
          <el-button link type="primary" @click="linkOpen = false; legendOpen = true">状态图例</el-button>
        </div>
      </div>
    </el-dialog>

    <!-- 采集状态看板（按报文类型） -->
    <el-tabs v-model="activeTab" class="mb8">
      <el-tab-pane label="日志清单" name="logs" />
      <el-tab-pane label="统计概览" name="stats" />
    </el-tabs>

    <div v-show="activeTab === 'stats'">
    <el-row :gutter="10" class="mb8">
      <el-col :xs="12" :md="4" :lg="4" v-for="b in bizTypes" :key="b.value">
        <el-card shadow="hover" class="board-card">
          <template #header><b>{{ b.value }}</b> {{ b.label }}<span class="flow-tag sync">→ 系统申报</span></template>
          <div v-if="syncBoard[b.value]">
            <div v-for="s in customsOrder" :key="s" class="board-line">
              <el-tag :type="customsType(s)" size="small">{{ customsLabel(s) }}</el-tag>
              <span class="board-cnt" v-loading="!syncBoard[b.value]">{{ syncBoard[b.value][s] || 0 }}</span>
            </div>
          </div>
          <div v-else class="board-empty">暂无数据</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 回执结果看板（镜像回执），点击状态行可跳到日志清单过滤 -->
    <el-row :gutter="10" class="mb8">
      <el-col :xs="12" :md="4" :lg="4" v-for="b in bizTypes" :key="'r' + b.value">
        <el-card shadow="hover" class="board-card">
          <template #header><b>{{ b.value }}</b><span class="flow-tag rcv">← 海关回执</span></template>
          <div v-if="board[b.value]">
            <div v-for="(v, k) in board[b.value]" :key="k" class="board-line clickable" title="点击按该回执状态过滤日志清单" @click="filterLogsByStatus(k)">
              <el-tag :type="declResultType(k)" :icon="declResultIcon(k)" size="small">{{ declResultLabel(k) }}</el-tag>
              <span class="board-cnt">{{ v }}</span>
            </div>
          </div>
          <div v-else class="board-empty">暂无回执</div>
        </el-card>
      </el-col>
    </el-row>

    </div>

    <div v-show="activeTab === 'logs'">
        <el-form :inline="true" label-width="90px">
      <el-form-item label="申报时间">
        <el-date-picker v-model="logDateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="-" start-placeholder="开始" end-placeholder="结束" style="width: 240px" />
      </el-form-item>
      <el-form-item label="单证编号">
        <el-input v-model="logQuery.bizNo" clearable placeholder="入库/发料/收料/出库单号" style="width: 190px" @keyup.enter="getLogs" />
      </el-form-item>
      <el-form-item label="预录入编号">
        <el-input v-model="logQuery.uuid" clearable placeholder="海关回执编号，可不填完整" style="width: 180px" @keyup.enter="getLogs" />
      </el-form-item>
      <el-form-item label="执行类型">
        <el-select v-model="logQuery.executeTypeList" clearable multiple collapse-tags placeholder="全部" style="width: 140px">
          <el-option label="备案" value="1" /><el-option label="变更" value="2" /><el-option label="作废" value="3" />
        </el-select>
      </el-form-item>
      <el-form-item label="回执状态">
        <el-select v-model="logQuery.resultStatusList" clearable multiple collapse-tags placeholder="全部" style="width: 170px">
          <el-option v-for="r in resultStatusOptions" :key="r.value" :label="r.label" :value="r.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="getLogs">查询</el-button>
        <el-button icon="Refresh" @click="resetLogs">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5"><el-button type="info" plain icon="Download" v-hasPermi="['bonded:declare:list']" @click="handleExport">{{ exportText }}</el-button></el-col>
    </el-row>

    <br-table-skeleton v-if="firstLoading" :rows="6" :cols="8" />
    <el-table v-else ref="logsTableRef" v-loading="loading" :data="logs" row-key="id" @filter-change="onFilterChange" @selection-change="s => logSelection = s">
      <template #empty><br-empty description="暂无申报记录" /></template>
      <el-table-column type="selection" width="46" align="center" :reserve-selection="true" />
      <el-table-column label="报文类型" prop="bizType" width="100" align="center" column-key="bizType" :filters="bizTypeFilters" />
      <el-table-column label="单证类型" width="130" align="center">
        <template #default="s">{{ bizLabel(s.row.bizType) }}</template>
      </el-table-column>
      <el-table-column label="单证编号" min-width="180" show-overflow-tooltip align="center">
        <template #default="s">
          <el-link v-if="s.row.bizId" type="primary" :underline="false" @click="goDoc(s.row)">{{ s.row.bizNo || (s.row.bizTable + ' #' + s.row.bizId) }}</el-link>
          <span v-else>{{ s.row.bizNo || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="执行类型" width="110" align="center" column-key="executeType" :filters="executeTypeFilters">
        <template #default="s">{{ { '1': '备案', '2': '变更', '3': '作废' }[s.row.executeType] || s.row.executeType }}</template>
      </el-table-column>
      <el-table-column label="预录入编号" prop="uuid" width="190" show-overflow-tooltip align="center">
        <template #default="s">{{ s.row.uuid || '-' }}</template>
      </el-table-column>
      <el-table-column label="申报时间" width="150" align="center">
        <template #default="s">
          <el-tooltip :content="fmtTimeFull(s.row.createTime)" placement="top"><span>{{ fmtTimeShort(s.row.createTime) }}</span></el-tooltip>
        </template>
      </el-table-column>
      <el-table-column width="130" align="center" column-key="resultStatus" :filters="resultStatusFilters">
        <template #header><StatusHelp title="回执状态" :help="receiptStatusHelp" /></template>
        <template #default="s"><br-status-tag kind="result" :code="s.row.resultStatus" /></template>
      </el-table-column>
      <el-table-column label="回执时间" width="150" align="center">
        <template #default="s">
          <el-tooltip :content="fmtTimeFull(s.row.resultTime)" placement="top"><span>{{ s.row.resultTime ? fmtTimeShort(s.row.resultTime) : '-' }}</span></el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="回执消息" prop="msg" min-width="200" show-overflow-tooltip align="center">
        <template #default="s">{{ s.row.msg || '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="100" align="center" fixed="right">
        <template #default="s">
          <el-button link type="primary" @click="openReceipt(s.row)">回执详情</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="logTotal > 0" :total="logTotal" v-model:page="logQuery.pageNum" v-model:limit="logQuery.pageSize" @pagination="getLogs" />

    <!-- 回执详情：复用业务列表页同一弹窗组件（含回执时间线），focus-id 定位当前条 -->
    <DeclareReceiptDialog v-model="receiptOpen" :biz-table="receiptRow?.bizTable" :biz-id="receiptRow?.bizId" :biz-no="receiptRow?.bizNo" :focus-id="receiptRow?.id" />
    </div>
  </div>
</template>

<script setup name="DeclareBoard">
import { declareBoard, listDeclareLog, getPushSwitch, setPushSwitch, pushPending, queryReceipt, queryStatus, syncBoard as fetchSyncBoard } from '@/api/bonded/biz'
import { declareBizTypes as bizTypes, declareResultMap, declResultLabel, declResultType, declResultIcon, receiptStatusHelp, fmtTimeShort, fmtTimeFull, enumToFilters, applyFilterChange, packListQuery, exportFileName, cstLabel, cstType } from '@/utils/bonded'
import StatusHelp from '../components/StatusHelp.vue'
import BrStatusTag from '../components/BrStatusTag.vue'
import DeclareReceiptDialog from '../components/DeclareReceiptDialog.vue'
import useUserStore from '@/store/modules/user'
import { ElMessage } from 'element-plus'

const { proxy } = getCurrentInstance()
const board = ref({})
const activeTab = ref('logs')
// 状态图例弹窗开关
const legendOpen = ref(false)
// 数据链路弹窗开关 + 静态文案（纯展示，不涉及接口与状态计算）
const linkOpen = ref(false)
const linkSteps = [
  { no: 1, icon: 'Document', title: '你把单录进来', who: '你 · 在本系统', desc: '保存单据，主管在系统里审核通过。' },
  { no: 2, icon: 'Tickets', title: '系统整理成报文', who: '系统 · 自动', desc: '按海关格式排好，放进待取队列。', tags: [{ cls: 'info', text: '未同步镜像' }] },
  { no: 3, icon: 'Monitor', title: '客户端取走', who: '海关客户端 · 企业电脑', desc: '那台装了客户端的电脑开机，它自己来拿。', tags: [{ cls: 'primary', text: '已同步镜像' }] },
  { no: 4, icon: 'Stamp', title: '盖章上传', who: '客户端 → 海南公服', desc: '用企业证书加密签名后传给公服平台。' },
  { no: 5, icon: 'OfficeBuilding', title: '海关审核', who: '公服 → 海关', desc: '公服发预录入编号，转海关审核。', tags: [{ cls: 'primary', text: '已同步海关' }, { cls: 'warn', text: '海关处理中' }] }
]
const linkStucks = [
  { cls: 'warn', icon: 'Clock', title: '停在第 2~3 步', txt: '状态红字「已同步镜像·超时」＝企业那台电脑的客户端没开机。开机后系统自动继续，不用重报。' },
  { cls: 'bad', icon: 'CircleClose', title: '停在第 5 步被退回', txt: '状态「退单 / 入库失败」＝海关不认这张单。点开日志看「回执消息」，改完单据走变更重报。' },
  { cls: 'ok', icon: 'CircleCheck', title: '走完全程', txt: '状态「入库成功 / 审核通过」＝海关已受理完毕，库存和单据状态自动更新。' }
]
const logs = ref([]); const loading = ref(false); const logTotal = ref(0)
// 首次进页显示骨架，之后的查询/翻页沿用表格转圈（避免近即时操作闪烁）
const firstLoading = ref(true)
const logQuery = reactive({ pageNum: 1, pageSize: 10, bizTypeList: [], resultStatusList: [], bizNo: null, uuid: null, executeTypeList: [] })
const logDateRange = ref([])
const logsTableRef = ref(null)
// 勾选导出：logSelection 非空只导所选日志，否则导当前筛选命中的全部
const logSelection = ref([])
const exportText = computed(() => logSelection.value.length ? `导出（所选 ${logSelection.value.length} 条）` : `导出（全部 ${logTotal.value} 条）`)

// 表头列筛选项（与顶部下拉共用同一参数）
const bizTypeFilters = enumToFilters(bizTypes)
const executeTypeFilters = enumToFilters([{ value: '1', label: '备案' }, { value: '2', label: '变更' }, { value: '3', label: '作废' }])
const resultStatusFilters = enumToFilters(declareResultMap)
const resultStatusOptions = resultStatusFilters.map(f => ({ value: f.value, label: f.text }))

// 单证类型标签 / 单证详情跳转路由（EPD101 → 物料详情）
const bizLabel = v => (bizTypes.find(b => b.value === v) || {}).label || v || '-'
const docRouteMap = {
  EPD101: '/bonded/material-detail/index/',
  PTO2: '/bonded/inbound-detail/index/',
  RRD2: '/bonded/issue-detail/index/',
  MSO2: '/bonded/receive-detail/index/',
  SDO2: '/bonded/outbound-detail/index/'
}
const router = useRouter()
function goDoc(row) { const base = docRouteMap[row.bizType]; if (base && row.bizId) router.push(base + row.bizId) }

// 回执详情弹窗
const receiptOpen = ref(false)
const receiptRow = ref(null)
function openReceipt(row) { receiptRow.value = row; receiptOpen.value = true }

// 自动申报开关
const autoPush = ref(false)
const canEdit = ref(false)
const pushing = ref(false)
const querying = ref(false)
// 主动查询可用性：公服 url/appKey 已配置才启用按钮
const queryReady = ref(false)
function getQueryStatus() {
  queryStatus().then(r => { queryReady.value = !!r.data }).catch(() => { queryReady.value = false })
}

// 海关采集状态标签：统一走 utils/bonded 的 customsStatusMap（本页不再自造口径）
const customsOrder = ['00', '10', '20', '21', '90', '2Y', '22', '23', '2N', '24', '29']
const customsLabel = cstLabel
const customsType = cstType

const syncBoard = ref({})

function getBoard() {
  declareBoard().then(r => {
    const m = {}
    for (const row of r.data) {
      const key = row.bizType; const st = row.resultStatus || 'PENDING'
      if (!m[key]) { m[key] = {} }
      m[key][st] = Number(row.cnt)
    }
    board.value = m
  })
}

function getSyncBoard() {
  fetchSyncBoard().then(r => {
    const m = {}
    for (const row of r.data) {
      const key = row.bizType
      if (!m[key]) { m[key] = {} }
      m[key][row.k] = Number(row.cnt)
    }
    syncBoard.value = m
  })
}

function getLogs() {
  loading.value = true
  const [beginTime, endTime] = logDateRange.value || []
  listDeclareLog({ ...packListQuery(logQuery), beginTime: beginTime || null, endTime: endTime || null }).then(r => { logs.value = r.rows; logTotal.value = r.total; loading.value = false; firstLoading.value = false })
}

// 表头列筛选（远端）：勾选值写入 logQuery 对应 xxxList，按全量数据过滤
function onFilterChange(filters) { applyFilterChange(logQuery, filters); logQuery.pageNum = 1; getLogs() }

// 重置清条件、保留每页条数；顶部多选与表头筛选共用 xxxList，一并清空
function resetLogs() {
  Object.assign(logQuery, { pageNum: 1, bizTypeList: [], resultStatusList: [], executeTypeList: [], bizNo: null, uuid: null })
  logDateRange.value = []
  logsTableRef.value?.clearSelection()
  logsTableRef.value?.clearFilter()
  logSelection.value = []
  getLogs()
}

// 导出申报日志（单 sheet）：勾选直接下载所选，未勾选先确认再导当前筛选命中的全部
function handleExport() {
  const ids = logSelection.value.map(s => s.id)
  const [beginTime, endTime] = logDateRange.value || []
  const params = ids.length ? { ids: ids.join(',') } : { ...packListQuery(logQuery), beginTime: beginTime || null, endTime: endTime || null }
  const run = () => proxy.download('/bonded/declare/log/export', params, exportFileName('申报日志', ids.length))
  if (ids.length) return run()
  if (!logTotal.value) return proxy.$modal.msgError('当前筛选没有可导出的申报日志，请调整筛选条件')
  proxy.$modal.confirm(`未勾选记录，将导出当前筛选命中的 ${logTotal.value} 条申报日志，是否继续？`).then(run).catch(() => {})
}

// 看板联动：点击回执结果状态 → 切到日志清单并按该状态过滤
function filterLogsByStatus(k) {
  activeTab.value = 'logs'
  logQuery.resultStatusList = [k]
  logQuery.pageNum = 1
  getLogs()
}

function initSwitch() {
  getPushSwitch().then(r => { autoPush.value = r.data === true })
  // 有编辑权限才显示开关操作（无权限时接口 403，按钮隐藏即可）
  canEdit.value = useUserStore().permissions.some(p => p === '*:*:*' || p === 'bonded:declare:edit')
}

function onSwitchChange(v) {
  setPushSwitch(v).then(() => {
    ElMessage.success(v ? '自动申报已开启：审核通过/物料保存将自动申报（写入镜像库）' : '自动申报已关闭：单据滞留待申报，可随时补报')
  }).catch(() => { autoPush.value = !v })
}

function onPushPending() {
  pushing.value = true
  pushPending().then(r => {
    ElMessage.success(r.msg)
    getSyncBoard()
  }).finally(() => { pushing.value = false })
}

function onQueryReceipt() {
  querying.value = true
  queryReceipt().then(r => {
    ElMessage.success(r.msg)
  }).finally(() => { querying.value = false })
}

initSwitch()
getBoard(); getSyncBoard(); getLogs(); getQueryStatus()
// 60s 自动刷新看板
setInterval(() => { getBoard(); getSyncBoard(); getQueryStatus() }, 60000)
</script>

<style scoped>
.mb16 { margin-bottom: 16px; }
.switch-bar { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; }
.switch-title { font-weight: 600; margin-right: 8px; }
.switch-desc { color: var(--el-text-color-secondary); font-size: 12px; margin-left: 10px; }
.board-line { display: flex; justify-content: space-between; align-items: center; padding: 3px 0; }
.board-line.clickable { cursor: pointer; border-radius: 4px; padding: 3px 6px; transition: background-color 0.15s; }
.board-line.clickable:hover { background: var(--el-fill-color-light); }
.board-cnt { font-weight: bold; font-size: 15px; }
.board-empty { color: var(--el-text-color-secondary); font-size: 13px; }
.flow-tag { float: right; font-size: 12px; color: var(--el-text-color-secondary); font-weight: normal; }
.flow-tag.sync { color: var(--br-primary-text); }
.flow-tag.rcv { color: var(--el-color-success); margin-left: 8px; }

/* 图例弹窗：三组分栏小表格，固定两列（状态 | 说明），行底线分隔；窄屏自动换行堆叠。
   徽标色与全站 light tag 同源（--br-tag-text-* 加深档），图例与列表实际标签永远一致（R7） */
.legend-tables { display: flex; align-items: flex-start; gap: 16px; flex-wrap: wrap; }
.legend-table { flex: 1 1 300px; min-width: 0; }
.legend-caption { font-size: 13px; font-weight: 600; padding-left: 8px; border-left: 3px solid; margin-bottom: 4px; }
.legend-caption.sync { color: var(--el-color-primary); border-color: var(--el-color-primary); }
.legend-caption.cst { color: var(--br-text); border-color: var(--br-text); }
.legend-caption.danger { color: var(--el-color-danger); border-color: var(--el-color-danger); }
.legend-table table { width: 100%; border-collapse: collapse; font-size: 12px; line-height: 1.5; }
.legend-table td { padding: 5px 8px 5px 0; border-bottom: 1px solid var(--el-border-color-lighter); vertical-align: middle; }
.legend-table tr:last-child td { border-bottom: none; }
.lg-key { width: 130px; white-space: nowrap; }
.lg-val { color: var(--el-text-color-secondary); }
.lg-tag { display: inline-flex; padding: 1px 8px; border-radius: 4px; font-size: 12px; white-space: nowrap; }
.lg-tag.info { color: var(--br-tag-text-info); background: var(--el-fill-color-light); }
.lg-tag.primary { color: var(--br-tag-text-primary); background: var(--el-color-primary-light-9); }
.lg-tag.warn { color: var(--br-tag-text-warning); background: var(--el-color-warning-light-9); }
.lg-tag.success { color: var(--br-tag-text-success); background: var(--el-color-success-light-9); }
.lg-tag.danger { color: var(--br-tag-text-danger); background: var(--el-color-danger-light-9); }
.lg-tag.stale { color: var(--br-tag-text-danger); background: var(--el-color-danger-light-9); border: 1px dashed var(--el-color-danger); }

/* 数据链路弹窗：横向 5 步（窄屏自动换行）+ 回程虚线条 + 三个卡点分支。
   配色只走既有令牌（与图例、列表 tag 同源）；内容区 60vh 内滚动，口径同回执详情弹窗 */
.link-body { max-height: 60vh; overflow-y: auto; padding-right: 4px; }
.link-flow { display: flex; align-items: stretch; flex-wrap: wrap; gap: 10px 0; }
.link-step { flex: 1 1 150px; min-width: 150px; position: relative; padding-right: 14px; display: flex; }
.link-step:last-child { padding-right: 0; }
.link-card { flex: 1; border: 1px solid var(--el-border-color-lighter); border-radius: 10px; padding: 10px; background: var(--el-bg-color); }
.link-no { font-size: 11px; color: var(--br-muted); letter-spacing: 0.5px; }
.link-ic { width: 26px; height: 26px; border-radius: 8px; display: flex; align-items: center; justify-content: center; margin: 4px 0 6px; font-size: 15px; color: var(--br-tag-text-primary); background: var(--el-color-primary-light-9); }
.link-ttl { font-size: 13px; font-weight: 600; margin-bottom: 3px; }
.link-who { display: inline-block; font-size: 11px; padding: 0 6px; border-radius: 4px; margin-bottom: 5px; color: var(--br-tag-text-primary); background: var(--el-color-primary-light-9); }
.link-txt { font-size: 12px; line-height: 1.5; color: var(--br-muted); }
.link-tags { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 4px; }
.link-arrow { position: absolute; right: 1px; top: 40px; font-size: 15px; color: var(--el-text-color-placeholder); }
.link-back { margin-top: 14px; padding: 10px 12px; display: flex; align-items: center; gap: 10px; flex-wrap: wrap; border: 1px dashed var(--el-border-color); border-radius: 10px; background: var(--el-fill-color-light); }
.link-back b { font-size: 13px; }
.link-back .link-back-txt { flex: 1 1 320px; min-width: 0; font-size: 12px; color: var(--br-muted); }
.link-hd { font-size: 12px; font-weight: 600; color: var(--br-muted); margin: 16px 0 6px; }
.link-brs { display: flex; gap: 10px; flex-wrap: wrap; }
.link-br { flex: 1 1 240px; min-width: 0; padding: 9px 11px; border: 1px solid var(--el-border-color-lighter); border-left-width: 3px; border-radius: 8px; }
.link-br p { margin: 0; font-size: 12px; line-height: 1.5; color: var(--br-muted); }
.link-brhd { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 600; margin-bottom: 4px; }
.link-br.warn { border-left-color: var(--el-color-warning); }
.link-br.warn .link-brhd { color: var(--br-tag-text-warning); }
.link-br.bad { border-left-color: var(--el-color-danger); }
.link-br.bad .link-brhd { color: var(--br-tag-text-danger); }
.link-br.ok { border-left-color: var(--el-color-success); }
.link-br.ok .link-brhd { color: var(--br-tag-text-success); }
.link-foot { margin-top: 14px; padding-top: 10px; border-top: 1px solid var(--el-border-color-lighter); font-size: 12px; color: var(--br-muted); }
</style>