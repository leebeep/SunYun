<template>
  <div v-loading="loading">
    <el-card shadow="never">
      <template #header><span>物料备案详情</span></template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="物料编号">{{ form.material_cd || '—' }}</el-descriptions-item>
        <el-descriptions-item label="版本号">{{ form.version || '—' }}</el-descriptions-item>
        <el-descriptions-item label="物料名称">{{ form.material_name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="物料属性">
          <el-tag size="small" :type="tagOf(markType, form.mark_type).type">{{ tagOf(markType, form.mark_type).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="料件成品标志">{{ labelOf(gType, form.g_type) }}</el-descriptions-item>
        <el-descriptions-item label="是否保税">
          <el-tag size="small" :type="form.is_bonded === '1' ? 'primary' : 'info'">{{ form.is_bonded === '1' ? '保税' : '非保税' }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="HS编码">{{ form.code_ts || '—' }}</el-descriptions-item>
        <el-descriptions-item label="HS商品名称">{{ form.g_name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="规格型号">{{ form.g_model || '—' }}</el-descriptions-item>
        <el-descriptions-item label="计量单位">{{ form.calc_unit ? customsUnitLabel(form.calc_unit) : '—' }}</el-descriptions-item>
        <el-descriptions-item label="法定计量单位">{{ form.unit1 ? customsUnitLabel(form.unit1) : '-' }}</el-descriptions-item>
        <el-descriptions-item label="法定第二单位">{{ form.unit2 ? customsUnitLabel(form.unit2) : '-' }}</el-descriptions-item>
        <el-descriptions-item label="货物毛重">{{ form.total_gross_wt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="货物净重">{{ form.total_net_wt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="征免方式">{{ dutyModeLabel(form.duty_mode) }}</el-descriptions-item>
        <el-descriptions-item label="执行策略">{{ labelOf(executeType, form.execute_type) }}</el-descriptions-item>
        <el-descriptions-item label="备案状态">
          <el-tag size="small" :type="tagOf(declareStatus, form.declare_status).type">{{ tagOf(declareStatus, form.declare_status).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="海关状态">
          <el-tag size="small" :type="tagOf(customsStatus, form.customs_status).type">{{ tagOf(customsStatus, form.customs_status).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="预录入编号">{{ form.uuid || '-' }}</el-descriptions-item>
        <el-descriptions-item label="录入时间">{{ form.create_time || '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ form.remark || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<script setup name="PlatformEntMaterialDetail">
import { getEntMaterial } from '@/api/platform/entData'
import { markType, gType, declareStatus, customsStatus, executeType, tagOf, labelOf } from '../codes'
import { dutyModeLabel } from '@/utils/customsDict'
import { customsUnitLabel } from '@/utils/customsUnits'

const props = defineProps({
  tenantCode: { type: String, required: true },
  id: { type: [Number, String], required: true }
})

const loading = ref(true)
const form = ref({})

getEntMaterial(props.tenantCode, props.id).then(r => {
  form.value = r.data || {}
  loading.value = false
})
</script>
