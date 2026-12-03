<template>
  <div class="app-container" v-loading="loading">
    <el-card shadow="never">
      <template #header>
        <div class="card-header-row">
          <span class="card-title">发料单详情</span>
          <el-button link type="primary" icon="Back" @click="cancel">返回列表</el-button>
        </div>
      </template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="发料单号">{{ form.issueNo }}</el-descriptions-item>
        <el-descriptions-item label="维修工单号">{{ form.workNo }}</el-descriptions-item>
        <el-descriptions-item label="发料日期">{{ form.issueTime }}</el-descriptions-item>
        <el-descriptions-item label="单据状态">
          <br-status-tag kind="doc" :code="form.docStatus" :secondary="form.customsStatus" />
        </el-descriptions-item>
        <el-descriptions-item label="海关状态">
          <br-status-tag kind="customs" :code="form.customsStatus" clickable @click="openReceipt(form)" />
        </el-descriptions-item>
        <el-descriptions-item label="预录入编号">{{ form.lastUuid || '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>
    <el-card shadow="never" class="mt8">
      <template #header>
        <span>发料明细</span>
      </template>
      <el-table :data="form.items || []" border>
        <el-table-column label="物料编号" width="130" align="center" show-overflow-tooltip><template #default="s">{{ itemField(s.row, 'materialCd') }}</template></el-table-column>
        <el-table-column label="物料名称" min-width="150" align="center" show-overflow-tooltip><template #default="s">{{ s.row.materialName }}</template></el-table-column>
        <el-table-column label="版本号" width="80" align="center"><template #default="s">{{ itemField(s.row, 'version') }}</template></el-table-column>
        <el-table-column label="规格型号" width="140" align="center" show-overflow-tooltip><template #default="s">{{ itemSpec(s.row) }}</template></el-table-column>
        <el-table-column label="是否保税" width="90" align="center"><template #default="s">{{ itemBonded(s.row) }}</template></el-table-column>
        <el-table-column label="来源类型" width="120" align="center">
          <template #default="s">{{ { g: 'g-入库清单', i: 'i-工单收料' }[s.row.goodsSourceType] || s.row.goodsSourceType }}</template>
        </el-table-column>
        <el-table-column label="来源单号" prop="goodsSourceNo" width="150" align="center"/>
        <el-table-column label="计量单位" width="110" align="center"><template #default="s">{{ itemUnit(s.row) }}</template></el-table-column>
        <el-table-column label="发料数量" width="110" align="center" class-name="num-cell">
          <template #default="s">{{ fmtThousand(s.row.issueQty) }}</template>
        </el-table-column>
        <el-table-column label="单价" width="110" align="center" class-name="num-cell">
          <template #default="s">{{ fmtThousand(s.row.price) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
    <DeclareReceiptDialog v-model="receiptVisible" biz-table="br_issue" :biz-id="receiptBizId" :biz-no="receiptBizNo" />
  </div>
</template>

<script setup name="IssueDetail">
import { getIssue } from '@/api/bonded/biz'
import BrStatusTag from '../components/BrStatusTag.vue'
import DeclareReceiptDialog from '../components/DeclareReceiptDialog.vue'
import { fmtThousand } from '@/utils/bonded'
import { useMaterialCache } from '@/composables/useMaterialCache'
import { customsUnitLabel } from '@/utils/customsUnits'

const { proxy } = getCurrentInstance()
const route = useRoute()
const router = useRouter()

const loading = ref(true)
const form = ref({})

// 物料档案统一走全局缓存
const { load: loadMaterialCache, materials, byId } = useMaterialCache()
loadMaterialCache()

function findMaterial(row) {
  return byId(row?.materialId)
}
function itemField(row, key) {
  const v = row?.[key] ?? findMaterial(row)?.[key]
  return v == null || v === '' ? '-' : String(v)
}
function itemUnit(row) {
  const u = row?.calcUnit ?? findMaterial(row)?.calcUnit
  return u ? customsUnitLabel(u) : '-'
}
function itemBonded(row) {
  const v = row?.isBonded ?? findMaterial(row)?.isBonded
  return v == null || v === '' ? '-' : (v === '1' ? '保税' : '非保税')
}
function itemSpec(row) {
  return row?.gModel || row?.specificationsModels || findMaterial(row)?.gModel || '-'
}

Promise.all([
  getIssue(route.params.id),
  loadMaterialCache()
]).then(([r1]) => {
  form.value = r1.data
  loading.value = false
})

// 回执详情弹窗（只读）：与发料列表页同一入口口径
const receiptVisible = ref(false)
const receiptBizId = ref(null)
const receiptBizNo = ref('')
function openReceipt(row) {
  receiptBizId.value = row.id
  receiptBizNo.value = row.issueNo
  receiptVisible.value = true
}

function cancel() {
  proxy.$tab.closeOpenPage({ path: '/bonded/issue' })
}
</script>
