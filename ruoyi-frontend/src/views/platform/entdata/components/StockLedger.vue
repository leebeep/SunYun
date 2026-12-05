<template>
  <div v-loading="loading">
    <el-card shadow="never">
      <template #header><span>物料库存台账</span></template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="物料编号">{{ material.material_cd || '—' }}</el-descriptions-item>
        <el-descriptions-item label="版本号">{{ material.version || '—' }}</el-descriptions-item>
        <el-descriptions-item label="物料名称">{{ material.material_name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="物料属性">
          <el-tag size="small" :type="tagOf(markType, material.mark_type).type">{{ tagOf(markType, material.mark_type).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="是否保税">
          <el-tag size="small" :type="material.is_bonded === '1' ? 'primary' : 'info'">{{ material.is_bonded === '1' ? '保税' : '非保税' }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="HS编码">{{ material.code_ts || '—' }}</el-descriptions-item>
        <el-descriptions-item label="当前结存">
          <span class="stock-qty">{{ fmtQty(material.qty) }}</span> {{ material.calc_unit ? customsUnitLabel(material.calc_unit) : '' }}
        </el-descriptions-item>
        <el-descriptions-item label="海关口径结存">
          {{ fmtQty(material.customs_qty) }} {{ material.calc_unit ? customsUnitLabel(material.calc_unit) : '' }}
          <span class="kpi" style="margin-left: 6px">（申报通过且海关通过的单据口径）</span>
        </el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never" class="mt8">
      <template #header><span>更新记录（最新在前）</span></template>
      <el-table v-loading="listLoading" :data="rows" border>
        <el-table-column type="index" label="序号" width="55" align="center" :index="indexMethod" />
        <el-table-column label="业务环节" width="100" align="center">
          <template #default="s">
            <el-tag size="small" :type="tagOf(ledgerBiz, s.row.biz_type).type">{{ tagOf(ledgerBiz, s.row.biz_type).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="120" align="center" class-name="num-cell">
          <template #default="s"><span :class="Number(s.row.qty) >= 0 ? 'qty-plus' : 'qty-minus'">{{ fmtQty(s.row.qty) }}</span></template>
        </el-table-column>
        <el-table-column label="结存" width="120" align="center" class-name="num-cell">
          <template #default="s">{{ fmtQty(s.row.balance) }}</template>
        </el-table-column>
        <el-table-column label="计量单位" width="90" align="center">
          <template #default="s">{{ s.row.calc_unit ? customsUnitLabel(s.row.calc_unit) : '—' }}</template>
        </el-table-column>
        <el-table-column label="来源单据" prop="biz_no" min-width="170" align="center" show-overflow-tooltip />
        <el-table-column label="货物来源单号" min-width="150" align="center" show-overflow-tooltip>
          <template #default="s">
            <span v-if="s.row.goods_source_no">{{ labelOf(goodsSourceType, s.row.goods_source_type) }}：{{ s.row.goods_source_no }}</span>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="工单号" prop="work_no" width="150" align="center" show-overflow-tooltip>
          <template #default="s">{{ s.row.work_no || '—' }}</template>
        </el-table-column>
        <el-table-column label="批次号" prop="batch_no" width="140" align="center" show-overflow-tooltip>
          <template #default="s">{{ s.row.batch_no || '—' }}</template>
        </el-table-column>
        <el-table-column label="发生时间" width="170" align="center">
          <template #default="s">{{ s.row.create_time || '—' }}</template>
        </el-table-column>
      </el-table>
      <pagination v-show="total > 0" :total="total" v-model:page="pageNum" v-model:limit="pageSize" @pagination="getList" />
    </el-card>
  </div>
</template>

<script setup name="PlatformEntStockLedger">
import { listEntStockLedger } from '@/api/platform/entData'
import { markType, ledgerBiz, goodsSourceType, tagOf, labelOf } from '../codes'
import { customsUnitLabel } from '@/utils/customsUnits'

const props = defineProps({
  tenantCode: { type: String, required: true },
  materialId: { type: [Number, String], required: true },
  material: { type: Object, default: () => ({}) }
})

const loading = ref(false)
const listLoading = ref(false)
const rows = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)

function fmtQty(v) {
  return v === null || v === undefined ? '0' : Number(v).toLocaleString('zh-CN', { maximumFractionDigits: 6 })
}
function indexMethod(index) {
  return (pageNum.value - 1) * pageSize.value + index + 1
}

function getList() {
  listLoading.value = true
  listEntStockLedger(props.tenantCode, { materialId: props.materialId, pageNum: pageNum.value, pageSize: pageSize.value }).then(res => {
    rows.value = res.data.rows || []
    total.value = res.data.total || 0
  }).finally(() => { listLoading.value = false })
}

getList()
</script>

<style scoped>
.stock-qty { font-size: 15px; font-weight: bold; color: var(--br-tag-text-warning); }
.qty-plus { color: var(--br-tag-text-success); font-weight: 600; }
.qty-minus { color: var(--br-tag-text-danger); font-weight: 600; }
</style>
