<template>
  <div class="app-container" v-loading="loading">
    <el-card shadow="never">
      <template #header>
        <div class="card-header-row">
          <span class="card-title">物料清单详情</span>
          <el-button link type="primary" icon="Back" @click="cancel">返回列表</el-button>
        </div>
      </template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="物料编号">{{ form.materialCd }}</el-descriptions-item>
        <el-descriptions-item label="版本号">{{ form.version }}</el-descriptions-item>
        <el-descriptions-item label="物料名称">{{ form.materialName }}</el-descriptions-item>
        <el-descriptions-item label="物料属性">{{ markLabel(form.markType) }}</el-descriptions-item>
        <el-descriptions-item label="料件成品标志">{{ { I: 'I-料件', E: 'E-成品', S: 'S-半成品' }[form.gType] }}</el-descriptions-item>
        <el-descriptions-item label="是否保税">
          <el-tag :type="form.isBonded === '1' ? 'primary' : 'info'">{{ form.isBonded === '1' ? '保税' : '非保税' }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="HS编码">{{ form.codeTs }}</el-descriptions-item>
        <el-descriptions-item label="HS商品名称">{{ form.gName }}</el-descriptions-item>
        <el-descriptions-item label="规格型号">{{ form.gModel }}</el-descriptions-item>
        <el-descriptions-item label="计量单位">{{ customsUnitLabel(form.calcUnit) }}</el-descriptions-item>
        <el-descriptions-item label="法定计量单位">{{ form.unit1 ? customsUnitLabel(form.unit1) : '-' }}</el-descriptions-item>
        <el-descriptions-item label="法定第二单位">{{ form.unit2 ? customsUnitLabel(form.unit2) : '-' }}</el-descriptions-item>
        <el-descriptions-item label="货物毛重">{{ form.totalGrossWt }}</el-descriptions-item>
        <el-descriptions-item label="货物净重">{{ form.totalNetWt }}</el-descriptions-item>
        <el-descriptions-item label="征免方式">{{ dutyLabel(form.dutyMode) }}</el-descriptions-item>
        <el-descriptions-item label="备案状态">
          <br-status-tag kind="declare" :code="form.declareStatus" />
        </el-descriptions-item>
        <el-descriptions-item label="海关状态">
          <br-status-tag kind="customs" :code="form.customsStatus" />
        </el-descriptions-item>
        <el-descriptions-item label="预录入编号">{{ form.uuid }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ form.remark }}</el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<script setup name="MaterialDetail">
import { getMaterial } from '@/api/bonded/material'
import { customsUnitLabel } from '@/utils/customsUnits'
import { dutyModeLabel } from '@/utils/customsDict'
import BrStatusTag from '../components/BrStatusTag.vue'

const { proxy } = getCurrentInstance()
const route = useRoute()
const router = useRouter()

const loading = ref(true)
const form = ref({})

const markTypeOptions = [
  { value: '1', label: '待维修货物' },
  { value: '2', label: '已维修货物' },
  { value: '3', label: '无法维修货物' },
  { value: '4', label: '维修用料件' },
  { value: '5', label: '旧件或坏件' },
  { value: '6', label: '边角料' },
  { value: '8', label: '维修服务费' }
]


const dutyMap = {
  '1': '1-照章征税', '2': '2-折半征税', '3': '3-全免', '4': '4-特案', '5': '5-免税',
  '6': '6-保证金', '7': '7-保函', '8': '8-全额退税', '9': '9-其他'
}

function markLabel(markType) {
  const item = markTypeOptions.find(d => d.value === markType)
  return item ? item.label : markType
}

function dutyLabel(dutyMode) {
  return dutyModeLabel(dutyMode)
}

getMaterial(route.params.id).then(res => {
  form.value = res.data
  loading.value = false
})

function cancel() {
  proxy.$tab.closeOpenPage({ path: '/bonded/material' })
}
</script>
