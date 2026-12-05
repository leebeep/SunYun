<template>
  <div v-loading="loading">
    <el-card shadow="never">
      <template #header><span>{{ conf[type].title }}</span></template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="单据号">{{ form.doc_no || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="form.rela_ent_nm" label="关联企业">{{ form.rela_ent_nm }}</el-descriptions-item>
        <el-descriptions-item label="工单号">{{ form.work_no || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="busiMap" label="业务类型">
          <el-tag size="small" :type="tagOf(busiMap, form.busi_type).type">{{ tagOf(busiMap, form.busi_type).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item :label="conf[type].time">{{ form.doc_time || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="type !== 'receive' && type !== 'issue'" label="关联申报单证类型">
          {{ labelOf(type === 'inbound' ? inboundRelaFormType : outboundRelaFormType, form.rela_customs_form_type) }}
        </el-descriptions-item>
        <el-descriptions-item v-if="type !== 'receive' && type !== 'issue'" label="关联申报单证编号">{{ form.rela_customs_form_num || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="type === 'outbound'" label="出库业务单证编号">{{ form.busi_form_num || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="type === 'outbound'" label="核扣记录编号">{{ form.calculating_record_no || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="type === 'receive'" label="维修服务费总额">
          {{ form.service_fee != null && Number(form.service_fee) > 0 ? form.service_fee : '无' }}
        </el-descriptions-item>
        <el-descriptions-item v-if="type === 'receive'" label="服务费币制">{{ form.currency ? currencyLabel(form.currency) : '无' }}</el-descriptions-item>
        <el-descriptions-item label="单据状态">
          <el-tag size="small" :type="tagOf(docStatus, form.doc_status).type">{{ tagOf(docStatus, form.doc_status).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="海关状态">
          <el-tag size="small" :type="tagOf(customsStatus, form.customs_status).type">{{ tagOf(customsStatus, form.customs_status).text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="预录入编号">{{ form.last_uuid || '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never" class="mt8">
      <template #header><span>{{ conf[type].items }}</span></template>
      <el-table :data="form.items || []" border>
        <el-table-column type="index" label="序号" width="55" align="center" />
        <el-table-column label="物料编号" width="130" align="center" show-overflow-tooltip>
          <template #default="s">{{ s.row.material_cd || '-' }}</template>
        </el-table-column>
        <el-table-column label="物料名称" min-width="150" align="center" show-overflow-tooltip>
          <template #default="s">{{ s.row.material_name || '-' }}</template>
        </el-table-column>
        <el-table-column label="版本号" width="80" align="center">
          <template #default="s">{{ s.row.version || '-' }}</template>
        </el-table-column>
        <el-table-column label="规格型号" width="140" align="center" show-overflow-tooltip>
          <template #default="s">{{ s.row.specifications_models || s.row.g_model || '-' }}</template>
        </el-table-column>
        <el-table-column label="是否保税" width="90" align="center">
          <template #default="s">{{ s.row.is_bonded == null || s.row.is_bonded === '' ? '-' : (s.row.is_bonded === '1' ? '保税' : '非保税') }}</template>
        </el-table-column>

        <!-- 入库明细 -->
        <template v-if="type === 'inbound'">
          <el-table-column label="数量" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.storage_cnt) }}</template>
          </el-table-column>
          <el-table-column label="计量单位" width="100" align="center">
            <template #default="s">{{ s.row.calc_unit ? customsUnitLabel(s.row.calc_unit) : '-' }}</template>
          </el-table-column>
          <el-table-column label="单价" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.price) }}</template>
          </el-table-column>
          <el-table-column label="币制" width="90" align="center">
            <template #default="s">{{ currencyLabel(s.row.currency) }}</template>
          </el-table-column>
          <el-table-column label="总价" width="120" align="center" class-name="num-cell">
            <template #default="s">{{ itemTotal(s.row.storage_cnt, s.row.price) }}</template>
          </el-table-column>
          <el-table-column label="法定计量单位1" width="110" align="center">
            <template #default="s">{{ s.row.unit1 ? customsUnitLabel(s.row.unit1) : '-' }}</template>
          </el-table-column>
          <el-table-column label="第一法定数量" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.unit1_num) }}</template>
          </el-table-column>
          <el-table-column label="法定计量单位2" width="110" align="center">
            <template #default="s">{{ s.row.unit2 ? customsUnitLabel(s.row.unit2) : '-' }}</template>
          </el-table-column>
          <el-table-column label="第二法定数量" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.unit2_num) }}</template>
          </el-table-column>
          <el-table-column v-if="form.rela_customs_form_type === '01'" label="品牌类型" prop="brand_type" width="100" align="center" show-overflow-tooltip />
          <el-table-column v-if="form.rela_customs_form_type === '01'" label="监管方式" prop="trade_mode_cd" width="100" align="center" show-overflow-tooltip />
          <el-table-column v-if="form.rela_customs_form_type === '01'" label="启抵国" prop="arriving_country_code" width="90" align="center" show-overflow-tooltip />
          <el-table-column v-if="form.rela_customs_form_type === '01'" label="原产国" prop="end_country_code" width="90" align="center" show-overflow-tooltip />
          <el-table-column v-if="form.busi_type === '99'" label="入库说明" prop="busi_desc" width="140" align="center" show-overflow-tooltip />
        </template>

        <!-- 收料明细 -->
        <template v-else-if="type === 'receive'">
          <el-table-column label="收料类型" width="180" align="center">
            <template #default="s">{{ labelOf(returnTypes, s.row.return_type) }}</template>
          </el-table-column>
          <el-table-column label="计量单位" width="100" align="center">
            <template #default="s">{{ s.row.calc_unit ? customsUnitLabel(s.row.calc_unit) : '-' }}</template>
          </el-table-column>
          <el-table-column label="数量" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.material_num) }}</template>
          </el-table-column>
          <el-table-column label="说明" width="180" align="center" show-overflow-tooltip>
            <template #default="s"><span v-if="s.row.return_type === '8'" style="color: #909399">系统自动生成，数量 0.1</span></template>
          </el-table-column>
        </template>

        <!-- 发料明细 -->
        <template v-else-if="type === 'issue'">
          <el-table-column label="来源类型" width="120" align="center">
            <template #default="s">{{ labelOf(goodsSourceType, s.row.goods_source_type) }}</template>
          </el-table-column>
          <el-table-column label="来源单号" prop="goods_source_no" width="150" align="center" show-overflow-tooltip />
          <el-table-column label="计量单位" width="100" align="center">
            <template #default="s">{{ s.row.calc_unit ? customsUnitLabel(s.row.calc_unit) : '-' }}</template>
          </el-table-column>
          <el-table-column label="发料数量" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.issue_qty) }}</template>
          </el-table-column>
          <el-table-column label="单价" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.price) }}</template>
          </el-table-column>
        </template>

        <!-- 出库明细 -->
        <template v-else>
          <el-table-column label="来源类型" width="120" align="center">
            <template #default="s">{{ labelOf(goodsSourceType, s.row.goods_source_type) }}</template>
          </el-table-column>
          <el-table-column label="来源单号" prop="goods_source_no" width="150" align="center" show-overflow-tooltip />
          <el-table-column label="计量单位" width="100" align="center">
            <template #default="s">{{ s.row.calc_unit ? customsUnitLabel(s.row.calc_unit) : '-' }}</template>
          </el-table-column>
          <el-table-column label="出库数量" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.delivery_cnt) }}</template>
          </el-table-column>
          <el-table-column label="单价" width="110" align="center" class-name="num-cell">
            <template #default="s">{{ fmtThousand(s.row.price) }}</template>
          </el-table-column>
          <el-table-column label="币制" width="90" align="center">
            <template #default="s">{{ currencyLabel(s.row.currency) }}</template>
          </el-table-column>
          <el-table-column label="出库说明" prop="busi_desc" width="140" align="center" show-overflow-tooltip />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="PlatformEntDocDetail">
import { getEntDoc } from '@/api/platform/entData'
import { docStatus, customsStatus, inboundBusiType, outboundBusiType, inboundRelaFormType, outboundRelaFormType, returnTypes, goodsSourceType, tagOf, labelOf } from '../codes'
import { fmtThousand } from '@/utils/bonded'
import { currencyLabel } from '@/utils/customsDict'
import { customsUnitLabel } from '@/utils/customsUnits'

const props = defineProps({
  tenantCode: { type: String, required: true },
  type: { type: String, required: true },
  id: { type: [Number, String], required: true }
})

const conf = {
  inbound: { title: '入库单详情', time: '入库时间', items: '物料明细' },
  receive: { title: '收料单详情', time: '收料日期', items: '收料明细' },
  issue: { title: '发料单详情', time: '发料日期', items: '发料明细' },
  outbound: { title: '出库单详情', time: '出库时间', items: '出库明细' }
}

const busiMap = computed(() => (props.type === 'inbound' ? inboundBusiType : props.type === 'outbound' ? outboundBusiType : null))

const loading = ref(true)
const form = ref({})

function itemTotal(cnt, price) {
  const t = (Number(cnt) || 0) * (Number(price) || 0)
  return cnt != null && price != null ? String(parseFloat(t.toFixed(6))) : '-'
}

getEntDoc(props.tenantCode, props.type, props.id).then(r => {
  form.value = r.data || {}
  loading.value = false
})
</script>
