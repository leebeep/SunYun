<template>
  <div class="p2">
    <page-header title="入库管理" description="待修货物、维修用料进厂登记：保存后库存增加，并自动向海关申报" :help="{ intro: '入库类型分「待维修货物／维修用料」两种', note: '关闭「联网自动申报」参数时先记账，参数恢复后系统自动补报' }" />
    <el-form :inline="true" :model="queryParams" class="mb8">
      <el-form-item label="入库单号"><el-input v-model="queryParams.inboundNo" placeholder="可输入部分单号" clearable style="width: 180px" @keyup.enter="handleQuery" /></el-form-item>
      <el-form-item label="入库业务类型">
        <el-select v-model="queryParams.busiTypeList" placeholder="全部" clearable multiple collapse-tags style="width: 170px">
          <el-option label="04-待维修货物" value="04" /><el-option label="05-维修用料" value="05" /><el-option label="99-其他" value="99" />
        </el-select>
      </el-form-item>
      <el-form-item label="单据状态">
        <el-select v-model="queryParams.docStatusList" placeholder="全部" clearable multiple collapse-tags style="width: 150px">
          <el-option v-for="opt in docStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
        </el-select>
      </el-form-item>
      <template v-if="searchExpanded">
        <el-form-item label="关联申报单证类型">
          <el-select v-model="queryParams.relaCustomsFormTypeList" placeholder="全部" clearable multiple collapse-tags style="width: 190px">
            <el-option label="01-径予放行申明" value="01" /><el-option label="02-公服入库单" value="02" />
            <el-option label="03-报关单" value="03" /><el-option label="05-异常调整" value="05" /><el-option label="99-其他" value="99" />
          </el-select>
        </el-form-item>
        <el-form-item label="海关状态">
          <el-select v-model="queryParams.customsStatusList" placeholder="全部" clearable multiple collapse-tags style="width: 160px">
            <el-option v-for="c in cstOptions" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="入库时间">
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="-" start-placeholder="开始" end-placeholder="结束" style="width: 240px" />
        </el-form-item>
      </template>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        <el-button link type="primary" @click="searchExpanded = !searchExpanded">
          {{ searchExpanded ? '收起' : '展开' }}<el-icon class="el-icon--right"><component :is="searchExpanded ? 'ArrowUp' : 'ArrowDown'" /></el-icon>
        </el-button>
      </el-form-item>
    </el-form>
    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5"><el-button type="primary" plain icon="Plus" @click="handleAdd">新增</el-button></el-col>
      <el-col :span="1.5"><el-button plain icon="Upload" v-hasPermi="['bonded:in:import']" @click="handleImport">导入</el-button></el-col>
      <el-col :span="1.5"><el-button type="info" plain icon="Download" v-hasPermi="['bonded:in:export']" @click="handleExport">{{ exportText }}</el-button></el-col>
    </el-row>
    <br-table-skeleton v-if="firstLoading" :rows="6" :cols="8" />
    <el-table v-else ref="tableRef" v-loading="loading" :data="rows" row-key="id" @filter-change="onFilterChange" @selection-change="s => selection = s">
      <template #empty><br-empty description="暂无入库单" action-text="新增入库单" @action="handleAdd" /></template>
      <el-table-column type="selection" width="46" align="center" :reserve-selection="true" />
      <el-table-column label="入库单号" prop="inboundNo" width="140" align="center">
        <template #default="s"><el-link type="primary" :underline="false" @click="handleDetail(s.row)">{{ s.row.inboundNo }}</el-link></template>
      </el-table-column>
      <el-table-column label="入库业务类型" width="140" align="center" column-key="busiType" :filters="busiTypeFilters">
        <template #default="s"><el-tag :type="{ '04': 'primary', '05': 'success', '99': 'info' }[s.row.busiType]">{{ { '04': '待维修货物', '05': '维修用料', '99': '其他' }[s.row.busiType] || s.row.busiType }}</el-tag></template>
      </el-table-column>
      <el-table-column label="物料编号" width="130" show-overflow-tooltip align="center">
        <template #default="s">{{ itemCdSummary(s.row) }}</template>
      </el-table-column>
      <el-table-column label="物料名称" min-width="150" show-overflow-tooltip align="center">
        <template #default="s">{{ itemSummary(s.row) }}</template>
      </el-table-column>
      <el-table-column label="入库时间" width="150" align="center">
        <template #default="s">
          <el-tooltip :content="fmtTimeFull(s.row.inOutTime)" placement="top"><span>{{ fmtTimeShort(s.row.inOutTime) }}</span></el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="关联申报单证类型" width="170" align="center" show-overflow-tooltip column-key="relaCustomsFormType" :filters="relaFormTypeFilters">
        <template #default="s">{{ { '01': '01-径予放行申明', '02': '02-公服入库单', '03': '03-报关单', '05': '05-异常调整', '99': '99-其他' }[s.row.relaCustomsFormType] || s.row.relaCustomsFormType }}</template>
      </el-table-column>
      <el-table-column label="执行策略" width="90" align="center">
        <template #default="s"><el-tag size="small" :type="{ '1': 'primary', '2': 'warning', '3': 'danger' }[s.row.executeType] || 'info'">{{ { '1': '备案', '2': '变更', '3': '作废' }[s.row.executeType] || '-' }}</el-tag></template>
      </el-table-column>
      <el-table-column width="130" align="center" column-key="docStatus" :filters="docStatusFilters">
        <template #header><StatusHelp title="单据状态" :help="docStatusHelp" /></template>
        <template #default="s"><br-status-tag kind="doc" :code="s.row.docStatus" :secondary="s.row.customsStatus" /></template>
      </el-table-column>
      <el-table-column width="160" align="center" column-key="customsStatus" :filters="customsFilters">
        <template #header><StatusHelp title="海关状态" :help="customsStatusHelp" /></template>
        <template #default="s"><br-status-tag kind="customs" :code="s.row.customsStatus" :stale="s.row.stale" clickable @click="openReceipt(s.row)" /></template>
      </el-table-column>
      <el-table-column label="操作" width="300" align="center" fixed="right">
        <template #default="s">
          <el-button v-if="canExec(s.row, '2')" link type="warning" icon="EditPen" v-hasPermi="['bonded:in:declare']" @click="handleDeclare('2', s.row)">变更</el-button>
          <el-button v-if="canExec(s.row, '3')" link type="danger" icon="Delete" v-hasPermi="['bonded:in:declare']" @click="handleDeclare('3', s.row)">作废</el-button>
          <el-button link type="primary" icon="Edit" v-hasPermi="['bonded:in:edit']" :disabled="!(s.row.docStatus === '01' || s.row.docStatus === '06' || (s.row.docStatus === '03' && (s.row.customsStatus === '00' || s.row.customsStatus === '10')))" @click="handleEdit(s.row)">修改</el-button>
          <el-button link type="danger" icon="Delete" v-hasPermi="['bonded:in:remove']" :disabled="!canDelete(s.row)" :title="deleteDisabledTitle(s.row)" @click="handleDelete(s.row)">删除</el-button>
          <el-button link type="primary" icon="CopyDocument" @click="handleCopy(s.row)">复制</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />
    <DeclareReceiptDialog v-model="receiptVisible" biz-table="br_inbound" :biz-id="receiptBizId" :biz-no="receiptBizNo" />
    <excel-import-dialog ref="importRef" title="入库单导入" action="/bonded/inbound/importData" template-action="/bonded/inbound/importTemplate" template-file-name="入库单批量导入模板_V1.0.xlsx" :show-update-support="false" @success="getList" />
  </div>
</template>

<script setup name="Inbound">
import { listInbound, delInbound, declareInbound } from '@/api/bonded/biz'
import StatusHelp from '../components/StatusHelp.vue'
import BrStatusTag from '../components/BrStatusTag.vue'
import { cstLabel, customsStatusMap, docStatusOptions, docStatusHelp, customsStatusHelp, allowedExecTypes, fmtTimeShort, fmtTimeFull, enumToFilters, applyFilterChange, packListQuery, exportFileName } from '@/utils/bonded'
import DeclareReceiptDialog from '../components/DeclareReceiptDialog.vue'
import ExcelImportDialog from '@/components/ExcelImportDialog'
import { addDateRange } from '@/utils/ruoyi'
const { proxy } = getCurrentInstance()
const router = useRouter()
const rows = ref([]); const loading = ref(false); const total = ref(0)
// 勾选导出：selection 非空只导所选单据，否则导当前筛选命中的全部（后端 ids 优先，忽略其它筛选）
const tableRef = ref(null)
const selection = ref([])
const exportText = computed(() => selection.value.length ? `导出（所选 ${selection.value.length} 条）` : `导出（全部 ${total.value} 条）`)
// 首次进页显示骨架，之后的查询/翻页沿用表格转圈（避免近即时操作闪烁）
const firstLoading = ref(true)
// 行内申报按钮联动：按单据状态决定是否显示 变更(2)/作废(3)；首报由保存时自动申报/批量补报承担
const canExec = (row, t) => allowedExecTypes(row).includes(t)
const dateRange = ref([])
const searchExpanded = ref(false)
const cstOptions = Object.entries(customsStatusMap).map(([value, v]) => ({ value, label: v.label }))
const busiTypeFilters = enumToFilters([{ value: '04', label: '04-待维修货物' }, { value: '05', label: '05-维修用料' }, { value: '99', label: '99-其他' }])
const relaFormTypeFilters = enumToFilters([
  { value: '01', label: '01-径予放行申明' }, { value: '02', label: '02-公服入库单' }, { value: '03', label: '03-报关单' },
  { value: '05', label: '05-异常调整' }, { value: '99', label: '99-其他' }
])
const docStatusFilters = enumToFilters(docStatusOptions)
const customsFilters = enumToFilters(customsStatusMap)
const queryParams = reactive({ pageNum: 1, pageSize: 10, inboundNo: null, busiTypeList: [], relaCustomsFormTypeList: [], docStatusList: [], customsStatusList: [] })

function getList() {
  loading.value = true
  const params = addDateRange(packListQuery(queryParams), dateRange.value, 'InoutTime')
  listInbound(params).then(r => {
    rows.value = r.rows; total.value = r.total; loading.value = false; firstLoading.value = false
  })
}
function handleQuery() { queryParams.pageNum = 1; getList() }
function onFilterChange(filters) { applyFilterChange(queryParams, filters); handleQuery() }
function resetQuery() {
  // 重置清条件、保留每页条数；顶部多选与表头筛选共用 xxxList，一并清空
  Object.assign(queryParams, { pageNum: 1, inboundNo: null, busiTypeList: [], relaCustomsFormTypeList: [], docStatusList: [], customsStatusList: [] })
  dateRange.value = []
  tableRef.value?.clearSelection()
  tableRef.value?.clearFilter()
  selection.value = []
  handleQuery()
}

// ===== 行操作（保存即生效：单据保存成功即登记台账并按开关写入镜像库，无独立审核环节） =====

// 明细摘要（列表接口已带 items：materialCd/materialName/storageCnt/price/currency/specificationsModels）
function itemSummary(row) {
  const items = row.items || []
  const first = items[0]?.materialName || ''
  return items.length > 1 ? first + ' 等 ' + items.length + ' 行' : (first || '-')
}
function itemCdSummary(row) {
  const items = row.items || []
  const first = items[0]?.materialCd || ''
  return items.length > 1 ? first + ' 等 ' + items.length + ' 项' : (first || '-')
}

function handleAdd() { router.push('/bonded/inbound-form/index') }
const importRef = ref(null)
function handleImport() { importRef.value.open() }
// 导出（双 sheet：入库单表头 / 入库单明细）：勾选直接下载所选，未勾选先确认再导当前筛选命中的全部
function handleExport() {
  const ids = selection.value.map(s => s.id)
  const params = ids.length ? { ids: ids.join(',') } : addDateRange(packListQuery(queryParams), dateRange.value, 'InoutTime')
  const run = () => proxy.download('bonded/inbound/export', params, exportFileName('入库单', ids.length))
  if (ids.length) return run()
  if (!total.value) return proxy.$modal.msgError('当前筛选没有可导出的入库单，请调整筛选条件')
  proxy.$modal.confirm(`未勾选记录，将导出当前筛选命中的 ${total.value} 条入库单及其全部明细，是否继续？`).then(run).catch(() => {})
}
function handleEdit(row) { router.push('/bonded/inbound-form/index/' + row.id) }
// 复制：以历史单据为模板进入录入页（新单号/当前时间，来源待选）
function handleCopy(row) { router.push({ path: '/bonded/inbound-form/index', query: { copyFrom: row.id } }) }
function handleDetail(row) { router.push('/bonded/inbound-detail/index/' + row.id) }
function handleDeclare(executeType, row) {
  const nameMap = { '2': '变更申请', '3': '作废申报' }
  proxy.$modal.confirm(`确认对入库单【${row.inboundNo}】执行【${nameMap[executeType]}】？申报数据将写入海关镜像表。`).then(() => declareInbound(executeType, row.id)).then(() => { getList(); proxy.$modal.msgSuccess(`${nameMap[executeType]}已提交`) }).catch(() => {})
}
// 删除口径：公服未受理建档(lastUuid 空)且海关状态在 20 已同步海关之前(00/10/90)
const DELETABLE_CUSTOMS = ['00', '10', '90']
const canDelete = row => !row.lastUuid && DELETABLE_CUSTOMS.includes(row.customsStatus)
function deleteDisabledTitle(row) {
  if (row.lastUuid) return '公服已受理建档，不可删除，请走变更/作废申报'
  if (!DELETABLE_CUSTOMS.includes(row.customsStatus)) return `海关状态【${cstLabel(row.customsStatus)}】，不可删除，请走变更/作废申报`
  return ''
}

function handleDelete(row) {
  if (!canDelete(row)) return proxy.$modal.msgError(deleteDisabledTitle(row))
  proxy.$modal.confirm(`确认删除入库单【${row.inboundNo}】？生效未申报单据删除时将自动冲销已登记的库存台账。`).then(() => delInbound(row.id)).then(() => { getList(); proxy.$modal.msgSuccess('删除成功') }).catch(() => {})
}
const receiptVisible = ref(false)
const receiptBizId = ref(null)
const receiptBizNo = ref('')
function openReceipt(row) {
  receiptBizId.value = row.id
  receiptBizNo.value = row.inboundNo
  receiptVisible.value = true
}

// keep-alive 缓存页：从录入页返回时重新加载数据（首次激活与 setup 的 getList 重叠，跳过）
let activatedOnce = false
onActivated(() => {
  if (activatedOnce) getList()
  activatedOnce = true
})

getList()
</script>
