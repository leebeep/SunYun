<template>
  <div class="p2">
    <page-header title="物料清单" description="维修用到的料件和货物的档案：编号、HS 编码、计量单位录一次，后面所有单据都从这儿选" :help="{ intro: '保存后自动向海关申报备案', note: '「维修服务费」是系统记账用的虚物料，不用建档也不申报' }" />
    <el-card shadow="never" class="mb8">
      <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" label-width="90px">
        <el-form-item label="物料编号" prop="materialCd">
          <el-input v-model="queryParams.materialCd" placeholder="可输入部分编号" clearable style="width: 180px" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="物料名称" prop="materialName">
          <el-input v-model="queryParams.materialName" placeholder="可输入部分名称" clearable style="width: 180px" @keyup.enter="handleQuery" />
        </el-form-item>
        <el-form-item label="物料属性" prop="markType">
          <el-select v-model="queryParams.markTypeList" placeholder="全部" clearable multiple collapse-tags style="width: 220px">
            <el-option v-for="d in markTypeOptions" :key="d.value" :label="d.label" :value="d.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="海关状态" prop="customsStatus">
          <el-select v-model="queryParams.customsStatusList" placeholder="全部" clearable multiple collapse-tags style="width: 150px">
            <el-option v-for="(v, k) in customsStatusMap" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="创建时间">
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="-" start-placeholder="开始" end-placeholder="结束" style="width: 240px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
          <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="Plus" v-hasPermi="['bonded:material:add']" @click="handleAdd">新增</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button plain icon="Upload" v-hasPermi="['bonded:material:import']" @click="handleImport">导入</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="info" plain icon="Download" v-hasPermi="['bonded:material:export']" @click="handleExport">{{ exportText }}</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <br-table-skeleton v-if="firstLoading" :rows="6" :cols="8" />
    <el-table v-else ref="tableRef" v-loading="loading" :data="materialList" row-key="id" @filter-change="onFilterChange" @selection-change="s => selection = s">
      <template #empty><br-empty description="暂无物料" action-text="新增物料" @action="handleAdd" /></template>
      <el-table-column type="selection" width="46" align="center" :reserve-selection="true" />
      <el-table-column label="物料编号" prop="materialCd" width="140" show-overflow-tooltip align="center">
        <template #default="scope"><el-link type="primary" :underline="false" @click="handleDetail(scope.row)">{{ scope.row.materialCd }}</el-link></template>
      </el-table-column>
      <el-table-column label="物料名称" show-overflow-tooltip min-width="110" align="center">
        <template #default="scope">{{ scope.row.materialName }}</template>
      </el-table-column>
      <el-table-column label="物料属性" width="130" align="center" column-key="markType" :filters="markTypeFilters">
        <template #default="scope">{{ markLabel(scope.row.markType) }}</template>
      </el-table-column>
      <el-table-column label="料件成品标志" prop="gType" width="130" align="center" column-key="gType" :filters="gTypeFilters">
        <template #default="scope">{{ { I: '料件', E: '成品', S: '半成品' }[scope.row.gType] }}</template>
      </el-table-column>
      <el-table-column label="HS编码" prop="codeTs" width="112" align="center"/>
      <el-table-column label="计量单位" width="100" align="center">
        <template #default="scope">{{ customsUnitLabel(scope.row.calcUnit) }}</template>
      </el-table-column>
      <el-table-column label="保税" prop="isBonded" width="70" align="center" column-key="isBonded" :filters="isBondedFilters">
        <template #default="scope">
          <el-tag :type="scope.row.isBonded === '1' ? 'primary' : 'info'">{{ scope.row.isBonded === '1' ? '保税' : '非保税' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="执行策略" width="90" align="center" column-key="executeType" :filters="execTypeFilters">
        <template #default="scope">
          <el-tag v-if="scope.row.declareStatus !== '0'" size="small" :type="{ '1': 'primary', '2': 'warning', '3': 'danger' }[scope.row.executeType] || 'info'">{{ { '1': '备案', '2': '变更', '3': '作废' }[scope.row.executeType] || '-' }}</el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column width="130" align="center" column-key="declareStatus" :filters="declareStatusFilters">
        <template #header><StatusHelp title="备案状态" :help="declareStatusHelp" /></template>
        <template #default="scope">
          <br-status-tag kind="declare" :code="scope.row.declareStatus" />
        </template>
      </el-table-column>
      <el-table-column width="160" align="center" column-key="customsStatus" :filters="customsFilters">
        <template #header><StatusHelp title="海关状态" :help="customsStatusHelp" /></template>
        <template #default="scope">
          <br-status-tag kind="customs" :code="scope.row.customsStatus" :stale="scope.row.stale" />
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="140" align="center">
        <template #default="scope">
          <el-tooltip :content="fmtTimeFull(scope.row.createTime)" placement="top"><span>{{ fmtTimeShort(scope.row.createTime) }}</span></el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="290" align="center" class-name="small-padding fixed-width">
        <template #default="scope">
          <el-button v-if="canExec(scope.row, '1')" link type="success" icon="Stamp" v-hasPermi="['bonded:material:declare']" @click="handleDeclare('1', scope.row)">备案</el-button>
          <el-button v-if="canExec(scope.row, '2')" link type="warning" icon="EditPen" v-hasPermi="['bonded:material:declare']" @click="handleDeclare('2', scope.row)">变更</el-button>
          <el-button v-if="canExec(scope.row, '3')" link type="danger" icon="Delete" v-hasPermi="['bonded:material:declare']" @click="handleDeclare('3', scope.row)">作废</el-button>
          <el-button link type="primary" icon="Edit" v-hasPermi="['bonded:material:edit']" :disabled="['1', '2'].includes(scope.row.declareStatus)" :title="scope.row.declareStatus === '1' ? '申报在途，等待海关回执后再操作' : scope.row.declareStatus === '2' ? '已备案通过，请走变更/作废' : ''" @click="handleUpdate(scope.row)">修改</el-button>
          <el-button link type="danger" icon="Delete" v-hasPermi="['bonded:material:remove']" :disabled="!canDelete(scope.row)" :title="deleteDisabledTitle(scope.row)" @click="handleDelete(scope.row)">删除</el-button>
          <el-button link type="primary" icon="CopyDocument" @click="handleCopy(scope.row)">复制</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />
    <excel-import-dialog ref="importRef" title="物料备案导入" action="/bonded/material/importData" template-action="/bonded/material/importTemplate" template-file-name="物料备案批量导入模板_V1.0.xlsx" update-support-label="覆盖已存在物料（仅未申报/退单可覆盖）" @success="getList" />
  </div>
</template>

<script setup name="Material">
import { listMaterial, delMaterial, declareMaterial } from '@/api/bonded/material'
import { addDateRange } from '@/utils/ruoyi'
import ExcelImportDialog from '@/components/ExcelImportDialog'
import { customsUnitLabel } from '@/utils/customsUnits'
import StatusHelp from '../components/StatusHelp.vue'
import BrStatusTag from '../components/BrStatusTag.vue'
import { materialMarkTypes as markTypeOptions, cstLabel, customsStatusMap, customsStatusHelp, fmtTimeShort, fmtTimeFull,
  declareStatusHelp,
  enumToFilters, applyFilterChange, packListQuery, exportFileName } from '@/utils/bonded'

const { proxy } = getCurrentInstance()
const router = useRouter()

const materialList = ref([])
const loading = ref(true)
const showSearch = ref(true)
const total = ref(0)
// 勾选导出：selection 非空只导所选物料，否则导当前筛选命中的全部（后端 ids 优先，忽略其它筛选）
const tableRef = ref(null)
const selection = ref([])
const exportText = computed(() => selection.value.length ? `导出（所选 ${selection.value.length} 条）` : `导出（全部 ${total.value} 条）`)
// 首次进页显示骨架，之后的查询/翻页沿用表格转圈（避免近即时操作闪烁）
const firstLoading = ref(true)

const markTypeFilters = enumToFilters(markTypeOptions)
const gTypeFilters = enumToFilters([{ value: 'I', label: '料件' }, { value: 'E', label: '成品' }, { value: 'S', label: '半成品' }])
const isBondedFilters = enumToFilters([{ value: '1', label: '保税' }, { value: '0', label: '非保税' }])
const declareStatusFilters = enumToFilters([{ value: '0', label: '未申报' }, { value: '1', label: '已申报' }, { value: '2', label: '通过' }, { value: '3', label: '退单' }])
const execTypeFilters = enumToFilters([{ value: '1', label: '备案' }, { value: '2', label: '变更' }, { value: '3', label: '作废' }])
const customsFilters = enumToFilters(customsStatusMap)

// 行内申报按钮联动：与后端 checkDeclareAllowed 同规则
// 备案(1)限未申报(0)/退单(3)；变更(2)/作废(3)限备案通过(2)；服务费虚物料(markType=8)禁止申报
const canExec = (row, t) => {
  if (row.markType === '8') return false
  const st = row.declareStatus
  if (t === '1') return st === '0' || st === '3'
  return st === '2'
}

const data = reactive({
  queryParams: { pageNum: 1, pageSize: 10, materialCd: null, materialName: null, markTypeList: [], customsStatusList: [], executeTypeList: [] }
})

const { queryParams } = toRefs(data)
const dateRange = ref([])

function markLabel(markType) {
  const item = markTypeOptions.find(d => d.value === markType)
  return item ? item.label : markType
}

function getList() {
  loading.value = true
  listMaterial(addDateRange(packListQuery(queryParams.value), dateRange.value, 'CreateTime')).then(res => {
    materialList.value = res.rows
    total.value = res.total
    loading.value = false
    firstLoading.value = false
  })
}

function handleQuery() {
  queryParams.value.pageNum = 1
  getList()
}

function onFilterChange(filters) { applyFilterChange(queryParams.value, filters); handleQuery() }

function resetQuery() {
  // 重置清条件、保留每页条数；顶部多选与表头筛选共用 xxxList，一并清空（含未上检索栏的备案状态等表头项）
  Object.assign(queryParams.value, { pageNum: 1, materialCd: null, materialName: null, markTypeList: [], customsStatusList: [], executeTypeList: [], gTypeList: [], isBondedList: [], declareStatusList: [] })
  dateRange.value = []
  tableRef.value?.clearSelection()
  tableRef.value?.clearFilter()
  selection.value = []
  handleQuery()
}

function handleDeclare(executeType, row) {
  const nameMap = { '1': '备案申报', '2': '变更申报', '3': '作废申报' }
  proxy.$modal.confirm(`确认对物料【${row.materialCd}】执行【${nameMap[executeType]}】？申报数据将写入海关镜像表。`).then(() => {
    return declareMaterial(executeType, row.id)
  }).then(() => {
    getList()
    proxy.$modal.msgSuccess(`${nameMap[executeType]}已提交，等待客户端采集传输`)
  }).catch(() => {})
}

// 新增：跳转录入页
function handleAdd() {
  router.push('/bonded/material-form/index')
}

const importRef = ref(null)
function handleImport() { importRef.value.open() }

// 修改：跳转录入页
function handleUpdate(row) {
  router.push('/bonded/material-form/index/' + row.id)
}

// 复制：以历史物料为模板进入录入页（编号清空重新生成/录入，版本重置）
function handleCopy(row) {
  router.push({ path: '/bonded/material-form/index', query: { copyFrom: row.id } })
}

// 详情：跳转详情页
function handleDetail(row) {
  router.push('/bonded/material-detail/index/' + row.id)
}

// 删除口径：公服未受理建档（uuid 为空）且海关状态在 20 已同步海关之前（00 未同步镜像 / 10 已同步镜像 / 90 采集超时）
const DELETABLE_CUSTOMS = ['00', '10', '90']
const canDelete = row => !row.uuid && DELETABLE_CUSTOMS.includes(row.customsStatus)
function deleteDisabledTitle(row) {
  if (row.uuid) return '公服已受理建档，不可删除，请走变更/作废申报'
  if (!DELETABLE_CUSTOMS.includes(row.customsStatus)) return `海关状态【${cstLabel(row.customsStatus)}】，不可删除，请走变更/作废申报`
  return ''
}

function handleDelete(row) {
  if (!canDelete(row)) return proxy.$modal.msgError(deleteDisabledTitle(row))
  proxy.$modal.confirm(`确认删除物料【${row.materialCd}】？删除后不可恢复，需重新备案。`).then(() => delMaterial(row.id)).then(() => { getList(); proxy.$modal.msgSuccess('删除成功') }).catch(() => {})
}

function handleExport() {
  const ids = selection.value.map(s => s.id)
  const params = ids.length ? { ids: ids.join(',') } : addDateRange(packListQuery(queryParams.value), dateRange.value, 'CreateTime')
  const run = () => proxy.download('bonded/material/export', params, exportFileName('物料清单', ids.length))
  if (ids.length) return run()
  if (!total.value) return proxy.$modal.msgError('当前筛选没有可导出的物料，请调整筛选条件')
  proxy.$modal.confirm(`未勾选记录，将导出当前筛选命中的 ${total.value} 条物料，是否继续？`).then(run).catch(() => {})
}

// keep-alive 缓存页：从录入页返回时重新加载数据（首次激活与 setup 的 getList 重叠，跳过）
let activatedOnce = false
onActivated(() => {
  if (activatedOnce) getList()
  activatedOnce = true
})

getList()
</script>
