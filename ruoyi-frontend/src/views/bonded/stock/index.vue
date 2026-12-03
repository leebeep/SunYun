<template>
  <div class="p2">
    <page-header title="库存看板" description="每种物料还剩多少：企业账面数量和海关已确认数量对照着看" :help="{ intro: '海关已确认只统计海关回执「通过」的入库和出库', note: '两边差额就是还没被海关确认的那部分' }" />
    <el-form :inline="true" label-width="80px">
      <el-form-item label="物料编号"><el-input v-model="queryParams.materialCd" placeholder="可输入部分编号" clearable style="width: 140px" @keyup.enter="getList" /></el-form-item>
      <el-form-item label="物料名称"><el-input v-model="queryParams.materialName" placeholder="可输入部分名称" clearable style="width: 150px" @keyup.enter="getList" /></el-form-item>
      <el-form-item label="规格型号"><el-input v-model="queryParams.gModel" placeholder="可输入部分规格" clearable style="width: 130px" @keyup.enter="getList" /></el-form-item>
      <el-form-item label="HS编码"><el-input v-model="queryParams.codeTs" placeholder="可输入部分HS编码" clearable style="width: 130px" @keyup.enter="getList" /></el-form-item>
      <template v-if="searchExpanded">
        <el-form-item label="物料属性">
          <el-select v-model="queryParams.markTypeList" clearable multiple collapse-tags placeholder="全部" style="width: 150px">
            <el-option v-for="d in markTypes" :key="d.value" :label="d.label" :value="d.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="变动时间">
          <el-date-picker v-model="dateRange" type="daterange" range-separator="-" start-placeholder="开始" end-placeholder="结束" value-format="YYYY-MM-DD" style="width: 220px" />
        </el-form-item>
      </template>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="getList">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        <el-button link type="primary" @click="searchExpanded = !searchExpanded">
          {{ searchExpanded ? '收起' : '展开' }}<el-icon class="el-icon--right"><component :is="searchExpanded ? 'ArrowUp' : 'ArrowDown'" /></el-icon>
        </el-button>
      </el-form-item>
    </el-form>
    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5"><el-button type="info" plain icon="Download" v-hasPermi="['bonded:stock:list']" @click="handleExport">{{ exportText }}</el-button></el-col>
    </el-row>
    <!-- 结存汇总视图：每物料一行；台账流水点击物料编号进详情查看 -->
    <br-table-skeleton v-if="firstLoading" :rows="6" :cols="8" />
    <el-table v-else ref="tableRef" v-loading="loading" :data="rows" row-key="materialId" @filter-change="onFilterChange" @selection-change="s => selection = s">
      <template #empty><br-empty description="暂无库存记录" /></template>
      <el-table-column type="selection" width="46" align="center" :reserve-selection="true" />
      <el-table-column type="index" label="序号" width="55" align="center" :index="indexMethod" />
      <el-table-column label="物料编号" prop="materialCd" min-width="150" show-overflow-tooltip align="center">
        <template #default="s"><el-link type="primary" :underline="false" @click="goDetail(s.row.materialId)">{{ s.row.materialCd }}</el-link></template>
      </el-table-column>
      <el-table-column label="物料名称" min-width="220" align="center" show-overflow-tooltip><template #default="s">{{ s.row.materialName }}</template></el-table-column>
      <el-table-column label="规格型号" min-width="120" show-overflow-tooltip align="center">
        <template #default="s">{{ s.row.gModel || '-' }}</template>
      </el-table-column>
      <el-table-column label="HS编码" min-width="110" show-overflow-tooltip align="center">
        <template #default="s">{{ s.row.codeTs || '-' }}</template>
      </el-table-column>
      <el-table-column label="物料属性" width="110" align="center" column-key="markType" :filters="markTypeFilters">
        <template #default="s">{{ markTypes.find(d => d.value === s.row.markType)?.label || s.row.markType }}</template>
      </el-table-column>
      <el-table-column label="是否保税" width="90" align="center" column-key="isBonded" :filters="isBondedFilters">
        <template #default="s"><el-tag size="small" :type="s.row.isBonded === '1' ? 'primary' : 'info'">{{ s.row.isBonded === '1' ? '保税' : '非保税' }}</el-tag></template>
      </el-table-column>
      <el-table-column label="企业库存" prop="qty" width="120" align="center" class-name="num-cell">
        <template #default="s"><span :class="{ 'qty-minus': Number(s.row.qty) < 0 }">{{ fmtThousand(s.row.qty) }}</span></template>
      </el-table-column>
      <el-table-column label="海关库存" prop="customsQty" width="120" align="center" class-name="num-cell">
        <template #default="s">
          <el-tooltip content="海关确认口径：按终审通过（海关状态22）的入库/出库单自动计算 = 入库成功累计 − 出库成功累计" placement="top">
            <span>{{ fmtThousand(s.row.customsQty) }}</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="最近变动时间" width="140" align="center">
        <template #default="s">
          <el-tooltip :content="fmtTimeFull(s.row.lastBizTime)" placement="top"><span>{{ fmtTimeFull(s.row.lastBizTime) }}</span></el-tooltip>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />
  </div>
</template>

<script setup name="Stock">
import { fmtThousand, fmtTimeFull, enumToFilters, applyFilterChange, packListQuery, exportFileName } from '@/utils/bonded'
import { listStock } from '@/api/bonded/biz'

const markTypes = [
  { value: '1', label: '待维修货物' }, { value: '2', label: '已维修货物' }, { value: '3', label: '无法维修货物' },
  { value: '4', label: '维修用料件' }, { value: '5', label: '旧件或坏件' }, { value: '6', label: '边角料' },
  { value: '8', label: '维修服务费' }
]
const markTypeFilters = enumToFilters(markTypes)
const isBondedFilters = enumToFilters([{ value: '1', label: '保税' }, { value: '0', label: '非保税' }])
const { proxy } = getCurrentInstance()

const rows = ref([]); const loading = ref(false); const total = ref(0)
// 首次进页显示骨架，之后的查询/翻页沿用表格转圈（避免近即时操作闪烁）
const firstLoading = ref(true)
const queryParams = reactive({ pageNum: 1, pageSize: 10, materialCd: null, materialName: null, gModel: null, codeTs: null, markTypeList: [] })
const dateRange = ref([])
const searchExpanded = ref(false)
// 勾选导出：结存行以物料为维度，故回传 materialIds（后端非空时忽略其它筛选）
const tableRef = ref(null)
const selection = ref([])
const exportText = computed(() => selection.value.length ? `导出（所选 ${selection.value.length} 条）` : `导出（全部 ${total.value} 条）`)

function indexMethod(index) { return (queryParams.pageNum - 1) * queryParams.pageSize + index + 1 }
function getList() {
  loading.value = true
  const params = { ...queryParams }
  if (dateRange.value && dateRange.value.length === 2) { params.beginTime = dateRange.value[0]; params.endTime = dateRange.value[1] }
  listStock(packListQuery(params)).then(r => { rows.value = r.rows; total.value = r.total; loading.value = false; firstLoading.value = false })
}
function onFilterChange(filters) { applyFilterChange(queryParams, filters); queryParams.pageNum = 1; getList() }
function resetQuery() {
  // 重置清条件、保留每页条数；顶部多选与表头筛选共用 xxxList，一并清空（含未上检索栏的是否保税表头项）
  Object.assign(queryParams, { pageNum: 1, materialCd: null, materialName: null, gModel: null, codeTs: null, markTypeList: [], isBondedList: [] })
  dateRange.value = []
  tableRef.value?.clearSelection()
  tableRef.value?.clearFilter()
  selection.value = []
  getList()
}
// 导出结存（单 sheet，列同 BrMaterialStock 的 @Excel）：勾选只导所选物料，未勾选先确认再导全部
function handleExport() {
  const ids = selection.value.map(s => s.materialId)
  let params
  if (ids.length) {
    params = { materialIds: ids.join(',') }
  } else {
    params = { ...queryParams }
    if (dateRange.value && dateRange.value.length === 2) { params.beginTime = dateRange.value[0]; params.endTime = dateRange.value[1] }
    params = packListQuery(params)
  }
  const run = () => proxy.download('/bonded/stock/export', params, exportFileName('库存结存', ids.length))
  if (ids.length) return run()
  if (!total.value) return proxy.$modal.msgError('当前筛选没有可导出的库存记录，请调整筛选条件')
  proxy.$modal.confirm(`未勾选记录，将导出当前筛选命中的 ${total.value} 条库存结存，是否继续？`).then(run).catch(() => {})
}
function goDetail(materialId) { proxy.$router.push({ path: '/bonded/stockDetail', query: { materialId } }) }

getList()
</script>

<style scoped>
.qty-minus { color: var(--br-tag-text-danger); font-weight: 600; }
</style>
