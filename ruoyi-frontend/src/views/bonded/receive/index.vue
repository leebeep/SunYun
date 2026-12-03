<template>
  <div class="p2">
    <page-header title="收料管理" description="按工单收回维修结果：修好的货物、没用完退回的料件、换下的坏件和边角料，保存后库存增加并自动向海关申报" :help="{ intro: '收料类型共七种：未使用料件、已维修货物、维修用料件、坏损零部件、边角料、残次品、服务费', note: '服务费行按 0.1 数量自动生成，不用手填' }" />
    <el-form :inline="true" :model="queryParams" class="mb8">
      <el-form-item label="收料单号"><el-input v-model="queryParams.receiveNo" placeholder="可输入部分单号" clearable style="width: 180px" @keyup.enter="handleQuery" /></el-form-item>
      <el-form-item label="维修工单号"><el-input v-model="queryParams.workNo" placeholder="可输入部分工单号" clearable style="width: 150px" @keyup.enter="handleQuery" /></el-form-item>
      <el-form-item label="单据状态">
        <el-select v-model="queryParams.docStatusList" placeholder="全部" clearable multiple collapse-tags style="width: 160px">
          <el-option v-for="opt in docStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
        </el-select>
      </el-form-item>
      <template v-if="searchExpanded">
        <el-form-item label="海关状态">
          <el-select v-model="queryParams.customsStatusList" placeholder="全部" clearable multiple collapse-tags style="width: 160px">
            <el-option v-for="c in cstOptions" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="收料日期">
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
      <el-col :span="1.5"><el-button plain icon="Upload" v-hasPermi="['bonded:rcv:import']" @click="handleImport">导入</el-button></el-col>
      <el-col :span="1.5"><el-button type="info" plain icon="Download" v-hasPermi="['bonded:rcv:export']" @click="handleExport">{{ exportText }}</el-button></el-col>
    </el-row>
    <br-table-skeleton v-if="firstLoading" :rows="6" :cols="8" />
    <el-table v-else ref="tableRef" v-loading="loading" :data="rows" row-key="id" @filter-change="onFilterChange" @selection-change="s => selection = s">
      <template #empty><br-empty description="暂无收料单" action-text="新增收料单" @action="handleAdd" /></template>
      <el-table-column type="selection" width="46" align="center" :reserve-selection="true" />
      <el-table-column label="收料单号" prop="receiveNo" width="160" align="center">
        <template #default="s"><el-link type="primary" :underline="false" @click="handleDetail(s.row)">{{ s.row.receiveNo }}</el-link></template>
      </el-table-column>
      <el-table-column label="维修工单号" prop="workNo" width="150" align="center"/>
      <el-table-column label="物料编号" width="130" show-overflow-tooltip align="center">
        <template #default="s">{{ itemCdSummary(s.row) }}</template>
      </el-table-column>
      <el-table-column label="物料名称" min-width="150" show-overflow-tooltip align="center">
        <template #default="s">{{ itemSummary(s.row) }}</template>
      </el-table-column>
      <el-table-column label="收料日期" width="150" align="center">
        <template #default="s">
          <el-tooltip :content="fmtTimeFull(s.row.receiveTime)" placement="top"><span>{{ fmtTimeShort(s.row.receiveTime) }}</span></el-tooltip>
        </template>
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
          <el-button v-if="canExec(s.row, '2')" link type="warning" icon="EditPen" v-hasPermi="['bonded:rcv:declare']" @click="handleDeclare('2', s.row)">变更</el-button>
          <el-button v-if="canExec(s.row, '3')" link type="danger" icon="Delete" v-hasPermi="['bonded:rcv:declare']" @click="handleDeclare('3', s.row)">作废</el-button>
          <el-button link type="primary" icon="Edit" v-hasPermi="['bonded:rcv:edit']" :disabled="!(s.row.docStatus === '01' || s.row.docStatus === '06' || (s.row.docStatus === '03' && (s.row.customsStatus === '00' || s.row.customsStatus === '10')))" @click="handleEdit(s.row)">修改</el-button>
          <el-button link type="danger" icon="Delete" v-hasPermi="['bonded:rcv:remove']" :disabled="!canDelete(s.row)" :title="deleteDisabledTitle(s.row)" @click="handleDelete(s.row)">删除</el-button>
          <el-button link type="primary" icon="CopyDocument" @click="handleCopy(s.row)">复制</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />
    <DeclareReceiptDialog v-model="receiptVisible" biz-table="br_receive" :biz-id="receiptBizId" :biz-no="receiptBizNo" />
    <excel-import-dialog ref="importRef" title="收料单导入" action="/bonded/receive/importData" template-action="/bonded/receive/importTemplate" template-file-name="收料单批量导入模板_V1.0.xlsx" :show-update-support="false" @success="getList" />
  </div>
</template>

<script setup name="Receive">
import { listReceive, delReceive, declareReceive } from '@/api/bonded/biz'
import StatusHelp from '../components/StatusHelp.vue'
import BrStatusTag from '../components/BrStatusTag.vue'
import { cstLabel, customsStatusMap, docStatusOptions, docStatusHelp, customsStatusHelp, allowedExecTypes, fmtTimeShort, fmtTimeFull, enumToFilters, applyFilterChange, packListQuery, exportFileName } from '@/utils/bonded'
import DeclareReceiptDialog from '../components/DeclareReceiptDialog.vue'
import ExcelImportDialog from '@/components/ExcelImportDialog'
import { addDateRange } from '@/utils/ruoyi'
import { useMaterialCache } from '@/composables/useMaterialCache'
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
const { load: loadMaterialCache, cdOf } = useMaterialCache()
loadMaterialCache()
const cstOptions = Object.entries(customsStatusMap).map(([value, v]) => ({ value, label: v.label }))
const docStatusFilters = enumToFilters(docStatusOptions)
const customsFilters = enumToFilters(customsStatusMap)
const queryParams = reactive({ pageNum: 1, pageSize: 10, receiveNo: null, workNo: null, docStatusList: [], customsStatusList: [] })

function getList() { loading.value = true; listReceive(addDateRange(packListQuery(queryParams), dateRange.value, 'ReceiveTime')).then(r => { rows.value = r.rows; total.value = r.total; loading.value = false; firstLoading.value = false }) }
function handleQuery() { queryParams.pageNum = 1; getList() }
function onFilterChange(filters) { applyFilterChange(queryParams, filters); handleQuery() }
function resetQuery() {
  // 重置清条件、保留每页条数；顶部多选与表头筛选共用 xxxList，一并清空
  Object.assign(queryParams, { pageNum: 1, receiveNo: null, workNo: null, docStatusList: [], customsStatusList: [] })
  dateRange.value = []
  tableRef.value?.clearSelection()
  tableRef.value?.clearFilter()
  selection.value = []
  handleQuery()
}

// ===== 行操作（保存即生效：单据保存成功即登记台账并按开关写入镜像库，无独立审核环节） =====

// 列表接口已带 items：materialId/materialName/materialNum/returnType/calcUnit/gModel/isBonded；物料编号由物料档案缓存补齐
function itemCd(it) { return it.materialCd || cdOf(it.materialId) || '-' }
function itemSummary(row) {
  const items = row.items || []
  const first = items[0]?.materialName || ''
  return items.length > 1 ? first + ' 等 ' + items.length + ' 行' : (first || '-')
}
function itemCdSummary(row) {
  const items = row.items || []
  const first = items.length ? itemCd(items[0]) : ''
  return items.length > 1 ? first + ' 等 ' + items.length + ' 项' : (first || '-')
}

function handleAdd() { router.push('/bonded/receive-form/index') }
const importRef = ref(null)
function handleImport() { importRef.value.open() }
// 导出（双 sheet：收料单表头 / 收料单明细）：勾选直接下载所选，未勾选先确认再导当前筛选命中的全部
function handleExport() {
  const ids = selection.value.map(s => s.id)
  const params = ids.length ? { ids: ids.join(',') } : addDateRange(packListQuery(queryParams), dateRange.value, 'ReceiveTime')
  const run = () => proxy.download('bonded/receive/export', params, exportFileName('收料单', ids.length))
  if (ids.length) return run()
  if (!total.value) return proxy.$modal.msgError('当前筛选没有可导出的收料单，请调整筛选条件')
  proxy.$modal.confirm(`未勾选记录，将导出当前筛选命中的 ${total.value} 条收料单及其全部明细，是否继续？`).then(run).catch(() => {})
}
function handleEdit(row) { router.push('/bonded/receive-form/index/' + row.id) }
// 复制：以历史单据为模板进入录入页（新单号/当前时间）
function handleCopy(row) { router.push({ path: '/bonded/receive-form/index', query: { copyFrom: row.id } }) }
function handleDetail(row) { router.push('/bonded/receive-detail/index/' + row.id) }
function handleDeclare(executeType, row) {
  const nameMap = { '2': '变更申请', '3': '作废申报' }
  proxy.$modal.confirm(`确认对收料单【${row.receiveNo}】执行【${nameMap[executeType]}】？申报数据将写入海关镜像表。`).then(() => declareReceive(executeType, row.id)).then(() => { getList(); proxy.$modal.msgSuccess(`${nameMap[executeType]}已提交`) }).catch(() => {})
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
  proxy.$modal.confirm(`确认删除收料单【${row.receiveNo}】？生效未申报单据删除时将自动冲销已登记的台账。`).then(() => delReceive(row.id)).then(() => { getList(); proxy.$modal.msgSuccess('删除成功') }).catch(() => {})
}
const receiptVisible = ref(false)
const receiptBizId = ref(null)
const receiptBizNo = ref('')
function openReceipt(row) {
  receiptBizId.value = row.id
  receiptBizNo.value = row.receiveNo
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
