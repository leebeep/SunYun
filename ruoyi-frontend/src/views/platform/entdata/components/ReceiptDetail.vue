<template>
  <div v-loading="loading">
    <el-card shadow="never">
      <template #header><span>镜像回执详情（{{ labelOf(receiptBiz, bizType) }}）</span></template>
      <el-descriptions :column="2" border>
        <template v-for="f in bizFields" :key="f[1]">
          <el-descriptions-item :label="f[0]">{{ cell(f[1]) }}</el-descriptions-item>
        </template>
        <el-descriptions-item label="执行策略">{{ labelOf(executeType, form.execute_type) }}</el-descriptions-item>
        <el-descriptions-item label="回执状态">
          <el-tag size="small" :type="tagOf(customsStatus, form.result_status).type">{{ tagOf(customsStatus, form.result_status).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="预录入编号">{{ form.uuid || '—' }}</el-descriptions-item>
        <el-descriptions-item label="回执时间">{{ form.result_time || '待回执' }}</el-descriptions-item>
        <el-descriptions-item label="回执消息" :span="2">
          <span style="white-space: pre-wrap; word-break: break-all">{{ form.msg || '—' }}</span>
        </el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<script setup name="PlatformEntReceiptDetail">
import { getEntReceipt } from '@/api/platform/entData'
import { receiptBiz, executeType, customsStatus, tagOf, labelOf } from '../codes'

const props = defineProps({
  tenantCode: { type: String, required: true },
  bizType: { type: String, required: true },
  uuid: { type: String, required: true }
})

// 各镜像表的关键业务字段（label, key），通用回执字段统一在下方渲染
const bizFieldsByType = {
  EPD101: [
    ['物料编号', 'int_product_no'], ['物料名称', 'int_product_name'], ['版本号', 'version'],
    ['料件成品标志', 'g_type'], ['HS编码', 'code_ts'], ['HS商品名称', 'g_name'], ['规格型号', 'g_model'],
    ['计量单位', 'calc_unit'], ['企业编号', 'enterp_cd'], ['企业名称', 'enterp_nm'],
    ['申报类型', 'dcl_typecd'], ['是否保税', 'is_bonded'], ['备注', 'note']
  ],
  PTO2: [
    ['入库单编号', 'take_order_cd'], ['关联企业', 'rela_ent_nm'], ['物料编号', 'material_cd'],
    ['物料名称', 'material_desc'], ['版本号', 'material_version'], ['规格型号', 'specifications_models'],
    ['入库数量', 'storage_cnt'], ['单价', 'price'], ['币制', 'currency'], ['入库时间', 'in_out_time'],
    ['入库业务类型', 'busi_type'], ['货物来源单证编号', 'goods_source_no']
  ],
  RRD2: [
    ['发料单号', 'finish_material_num'], ['发料日期', 'finish_material_tm'], ['工单单号', 'work_no'],
    ['料件编号', 'material_cd'], ['料件名称', 'material_desc'], ['发料数量', 'issue_material_qty'],
    ['单价', 'price'], ['货物来源单证编号', 'goods_source_no']
  ],
  MSO2: [
    ['收料单号', 'return_material_no'], ['收料日期', 'return_time'], ['工单单号', 'work_no'],
    ['料件编号', 'material_cd'], ['料件名称', 'material_desc'], ['收料数量', 'material_num'], ['收料类型', 'return_type']
  ],
  SDO2: [
    ['出库单编号', 'releaseno'], ['关联企业', 'rela_ent_nm'], ['物料编号', 'material_cd'],
    ['物料名称', 'material_desc'], ['出库数量', 'delivery_cnt'], ['单价', 'price'], ['币制', 'currency'],
    ['出库时间', 'in_out_time'], ['出库说明', 'busi_desc']
  ]
}

const loading = ref(true)
const form = ref({})

const bizFields = computed(() => bizFieldsByType[props.bizType] || [])

function cell(key) {
  const v = form.value[key]
  return v == null || v === '' ? '—' : String(v)
}

getEntReceipt(props.tenantCode, props.bizType, props.uuid).then(r => {
  form.value = r.data || {}
  loading.value = false
})
</script>
