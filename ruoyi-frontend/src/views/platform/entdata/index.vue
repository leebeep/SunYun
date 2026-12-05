<template>
  <div class="app-container">
    <!-- ============ 第一层：申报概览 ============ -->
    <template v-if="view === 'overview'">
      <el-row :gutter="14" class="stat-row">
        <el-col :span="6"><el-card shadow="hover"><div class="num">{{ totals.tenants || 0 }}</div><div class="label">接入企业</div></el-card></el-col>
        <el-col :span="6"><el-card shadow="hover"><div class="num">{{ totals.docsTotal || 0 }}</div><div class="label">业务单据总量（入库/收料/发料/出库）</div></el-card></el-col>
        <el-col :span="6"><el-card shadow="hover"><div class="num danger">{{ totals.receiptsPending || 0 }}</div><div class="label">海关回执待回（镜像表未回执）</div></el-card></el-col>
        <el-col :span="6"><el-card shadow="hover"><div class="num warn">{{ (totals.matPending || 0) + (totals.matDoing || 0) }}</div><div class="label">物料备案在途（待申报/申报中）</div></el-card></el-col>
      </el-row>

      <el-card shadow="never">
        <template #header>
          <span>企业申报概览</span>
          <span class="kpi">逐库聚合 · 点企业行进入只读明细</span>
        </template>
        <el-table v-loading="loading" :data="overviewRows" border>
          <el-table-column label="企业" min-width="220">
            <template #default="{ row }">
              <div><b>{{ row.tenantName }}</b></div>
              <div class="kpi">{{ row.tenantCode }} · {{ row.bizDbName }}<el-tag v-if="row.tenantStatus !== '0'" size="small" type="danger" style="margin-left:6px">已停用</el-tag></div>
            </template>
          </el-table-column>
          <el-table-column label="物料备案分布" min-width="260">
            <template #default="{ row }">
              <template v-if="row.ok !== false">
                <el-tag size="small" type="info">待申报 {{ row.matPending }}</el-tag>
                <el-tag size="small" style="margin-left:4px">申报中 {{ row.matDoing }}</el-tag>
                <el-tag size="small" type="success" style="margin-left:4px">已通过 {{ row.matPassed }}</el-tag>
                <el-tag v-if="row.matRejected > 0" size="small" type="danger" style="margin-left:4px">退单 {{ row.matRejected }}</el-tag>
              </template>
              <span v-else class="kpi">—</span>
            </template>
          </el-table-column>
          <el-table-column label="收料 / 发料单" width="130" align="center">
            <template #default="{ row }">{{ row.ok === false ? '—' : `${row.recvCount} / ${row.issueCount}` }}</template>
          </el-table-column>
          <el-table-column label="单据总量" prop="docsTotal" width="100" align="center" />
          <el-table-column label="待回执" width="110" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.ok !== false && row.receiptsPending > 0" size="small" type="danger">{{ row.receiptsPending }} 条滞留</el-tag>
              <el-tag v-else-if="row.ok !== false" size="small" type="success">0</el-tag>
              <span v-else class="kpi">—</span>
            </template>
          </el-table-column>
          <el-table-column label="最近回执" width="170">
            <template #default="{ row }">{{ row.ok === false ? '—' : (row.lastReceiptTime || '暂无回执') }}</template>
          </el-table-column>
          <el-table-column label="操作" width="120" align="center">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">查看明细 →</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </template>

    <!-- ============ 第二层：单企业只读明细 ============ -->
    <template v-else>
      <div class="crumb">
        <el-button link type="primary" icon="Back" @click="view = 'overview'; subView = null">返回申报概览</el-button>
        <span class="crumb-sep">/</span>
        <b>{{ current.tenantName }}</b>
      </div>

      <!-- ===== 第三层：详情下钻（单证 / 物料 / 回执 / 库存台账） ===== -->
      <template v-if="subView">
        <div class="crumb crumb-sub">
          <el-button link type="primary" icon="Back" @click="subView = null">返回企业明细</el-button>
          <span class="crumb-sep">/</span>
          <b>{{ current.tenantName }}</b>
          <span class="crumb-sep">/</span>
          <span>{{ subViewTitle }}</span>
        </div>
        <el-alert type="warning" :closable="false" style="margin-bottom: 12px"
          title="平台只读视角 —— 详情数据为企业库快照，编辑、申报等操作请由企业端进行。" />
        <component :is="subViewComp" v-bind="subViewProps" />
      </template>

      <!-- ===== 第二层主体：Tab 列表 ===== -->
      <template v-else>
        <el-alert type="warning" :closable="false" style="margin-bottom: 12px"
          title="平台只读视角 —— 服务端仅提供查询接口，企业端的编辑、申报、作废等操作在此视图一律不可用。" />

        <el-card shadow="never">
          <div class="toolbar">
            <span><b>{{ current.tenantName }}</b></span>
            <span class="kpi">{{ current.bizDbName }} · 只读查询</span>
            <div style="flex:1"></div>
            <el-select v-model="current.tenantCode" size="default" style="width: 240px" @change="switchTenant">
              <el-option v-for="t in tenantOptions" :key="t.tenantCode" :label="`${t.tenantName}（${t.tenantCode}）`" :value="t.tenantCode" />
            </el-select>
            <el-input v-model="keyword" placeholder="单据号 / 物料编号 / 企业名称" clearable style="width: 220px" @keyup.enter="handleSearch" />
            <el-button type="primary" icon="Search" @click="handleSearch">查询</el-button>
          </div>

          <el-tabs v-model="tab" @tab-change="handleSearch">
            <el-tab-pane label="物料备案" name="material" />
            <el-tab-pane label="入库单" name="inbound" />
            <el-tab-pane label="收料单" name="receive" />
            <el-tab-pane label="发料单" name="issue" />
            <el-tab-pane label="出库单" name="outbound" />
            <el-tab-pane label="库存" name="stock" />
            <el-tab-pane label="维修工单" name="workorder" />
            <el-tab-pane label="镜像回执" name="receipt" />
          </el-tabs>

          <el-table v-loading="loading" :data="rows" border>
            <!-- 物料备案 -->
            <template v-if="tab === 'material'">
              <el-table-column label="物料编号" prop="material_cd" width="130" />
              <el-table-column label="版本" prop="version" width="70" align="center" />
              <el-table-column label="物料名称" prop="material_name" min-width="200" show-overflow-tooltip />
              <el-table-column label="六类标记" width="100" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(markType, row.mark_type).type">{{ tagOf(markType, row.mark_type).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="类型" width="80" align="center">
                <template #default="{ row }">{{ labelOf(gType, row.g_type) }}</template>
              </el-table-column>
              <el-table-column label="保税" width="70" align="center">
                <template #default="{ row }">{{ row.is_bonded === '1' ? '是' : '否' }}</template>
              </el-table-column>
              <el-table-column label="HS编码" prop="code_ts" width="110" />
              <el-table-column label="备案状态" width="100" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(declareStatus, row.declare_status).type">{{ tagOf(declareStatus, row.declare_status).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="海关状态" width="110" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(customsStatus, row.customs_status).type">{{ tagOf(customsStatus, row.customs_status).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="操作" width="80" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openMaterialDetail(row)">详情</el-button>
                </template>
              </el-table-column>
            </template>

            <!-- 四类单证 -->
            <template v-else-if="['inbound', 'receive', 'issue', 'outbound'].includes(tab)">
              <el-table-column label="单据号" prop="doc_no" width="160" />
              <el-table-column label="关联企业" prop="rela_ent_nm" min-width="160" show-overflow-tooltip />
              <el-table-column label="工单号" prop="work_no" width="150" />
              <el-table-column v-if="['inbound', 'outbound'].includes(tab)" label="业务类型" width="130" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(busiMap, row.busi_type).type">{{ tagOf(busiMap, row.busi_type).text }}</el-tag></template>
              </el-table-column>
              <el-table-column :label="['inbound', 'outbound'].includes(tab) ? '出入库时间' : (tab === 'receive' ? '收料日期' : '发料日期')" prop="doc_time" width="170" />
              <el-table-column label="单据状态" width="110" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(docStatus, row.doc_status).type">{{ tagOf(docStatus, row.doc_status).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="海关状态" width="110" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(customsStatus, row.customs_status).type">{{ tagOf(customsStatus, row.customs_status).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="预录入编号" prop="last_uuid" width="150" show-overflow-tooltip />
              <el-table-column label="操作" width="80" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openDocDetail(row)">详情</el-button>
                </template>
              </el-table-column>
            </template>

            <!-- 库存 -->
            <template v-else-if="tab === 'stock'">
              <el-table-column label="物料编号" prop="material_cd" width="130" />
              <el-table-column label="版本" prop="version" width="70" align="center" />
              <el-table-column label="物料名称" prop="material_name" min-width="180" show-overflow-tooltip />
              <el-table-column label="规格型号" prop="g_model" width="140" show-overflow-tooltip />
              <el-table-column label="HS编码" prop="code_ts" width="110" />
              <el-table-column label="六类标记" width="100" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(markType, row.mark_type).type">{{ tagOf(markType, row.mark_type).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="保税" width="70" align="center">
                <template #default="{ row }">{{ row.is_bonded === '1' ? '是' : '否' }}</template>
              </el-table-column>
              <el-table-column label="企业库存" width="130" align="right">
                <template #default="{ row }"><b>{{ fmtQty(row.qty) }}</b> {{ unitOf(row) }}</template>
              </el-table-column>
              <el-table-column label="海关库存" width="150" align="right">
                <template #default="{ row }">
                  <span>{{ fmtQty(row.customs_qty) }} {{ unitOf(row) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="最近变动" prop="last_biz_time" width="170" />
              <el-table-column label="操作" width="100" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openStockLedger(row)">台账流水</el-button>
                </template>
              </el-table-column>
            </template>

            <!-- 维修工单 -->
            <template v-else-if="tab === 'workorder'">
              <el-table-column label="工单号" prop="work_no" width="170" />
              <el-table-column label="申报批次号" prop="batch_no" width="140" />
              <el-table-column label="工单状态" width="110" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(orderStatus, row.order_status).type">{{ tagOf(orderStatus, row.order_status).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="维修服务费" width="140" align="right">
                <template #default="{ row }">{{ Number(row.service_fee || 0).toFixed(2) }} {{ row.currency || '' }}</template>
              </el-table-column>
              <el-table-column label="核销周期" prop="verify_cycle" min-width="140" show-overflow-tooltip />
              <el-table-column label="计划完工" prop="finish_date" width="170" />
            </template>

            <!-- 镜像回执 -->
            <template v-else>
              <el-table-column label="镜像表" width="180">
                <template #default="{ row }">{{ row.biz_type }}（{{ labelOf(receiptBiz, row.biz_type) }}）</template>
              </el-table-column>
              <el-table-column label="业务单号" prop="biz_no" min-width="170" />
              <el-table-column label="预录入编号" prop="uuid" width="150" show-overflow-tooltip />
              <el-table-column label="执行策略" width="90" align="center">
                <template #default="{ row }">{{ labelOf(executeType, row.execute_type) }}</template>
              </el-table-column>
              <el-table-column label="回执状态" width="110" align="center">
                <template #default="{ row }"><el-tag size="small" :type="tagOf(customsStatus, row.result_status).type">{{ tagOf(customsStatus, row.result_status).text }}</el-tag></template>
              </el-table-column>
              <el-table-column label="回执消息" prop="msg" min-width="180" show-overflow-tooltip />
              <el-table-column label="回执时间" width="170">
                <template #default="{ row }"><span :class="{ 'stuck': !row.result_time }">{{ row.result_time || '待回执' }}</span></template>
              </el-table-column>
              <el-table-column label="操作" width="80" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button v-if="row.uuid" link type="primary" @click="openReceiptDetail(row)">详情</el-button>
                  <span v-else class="kpi">—</span>
                </template>
              </el-table-column>
            </template>
          </el-table>

          <pagination v-show="total > 0" :total="total" v-model:page="pageNum" v-model:limit="pageSize" @pagination="loadTab" />
        </el-card>
      </template>
    </template>
  </div>
</template>

<script setup name="PlatformEntData">
import { entDataOverview, listEntMaterial, listEntDocs, listEntWorkOrder, listEntReceipt, listEntStock } from '@/api/platform/entData'
import { listTenants } from '@/api/platform/tenant'
import { markType, gType, declareStatus, docStatus, customsStatus, orderStatus, inboundBusiType, outboundBusiType, executeType, receiptBiz, tagOf, labelOf } from './codes'
import { customsUnitLabel } from '@/utils/customsUnits'
import DocDetail from './components/DocDetail.vue'
import MaterialDetail from './components/MaterialDetail.vue'
import ReceiptDetail from './components/ReceiptDetail.vue'
import StockLedger from './components/StockLedger.vue'

const view = ref('overview')
const loading = ref(false)
const totals = ref({})
const overviewRows = ref([])
const tenantOptions = ref([])
const current = ref({})
const tab = ref('material')
const keyword = ref('')
const rows = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
// 第三层详情：{ kind: doc|material|receipt|ledger, ...payload }，null 即第二层列表
const subView = ref(null)

const subViewMap = { doc: DocDetail, material: MaterialDetail, receipt: ReceiptDetail, ledger: StockLedger }
const docTitles = { inbound: '入库单详情', receive: '收料单详情', issue: '发料单详情', outbound: '出库单详情' }

const subViewComp = computed(() => subViewMap[subView.value?.kind])
const subViewProps = computed(() => {
  const s = subView.value
  if (!s) return {}
  const code = current.value.tenantCode
  if (s.kind === 'doc') return { tenantCode: code, type: s.type, id: s.id }
  if (s.kind === 'material') return { tenantCode: code, id: s.id }
  if (s.kind === 'receipt') return { tenantCode: code, bizType: s.bizType, uuid: s.uuid }
  return { tenantCode: code, materialId: s.materialId, material: s.material }
})
const subViewTitle = computed(() => {
  const s = subView.value
  if (!s) return ''
  if (s.kind === 'doc') return docTitles[s.type]
  if (s.kind === 'material') return '物料备案详情'
  if (s.kind === 'receipt') return '镜像回执详情'
  return '库存台账'
})

// 入库/出库业务类型口径不同：入库 04=待维修货物，出库 04=复运出境
const busiMap = computed(() => (tab.value === 'inbound' ? inboundBusiType : outboundBusiType))

function fmtQty(v) {
  return v === null || v === undefined ? '0' : Number(v).toLocaleString('zh-CN', { maximumFractionDigits: 6 })
}
function unitOf(row) {
  return row.calc_unit ? customsUnitLabel(row.calc_unit) : ''
}

function loadOverview() {
  loading.value = true
  entDataOverview().then(res => {
    totals.value = res.data.totals || {}
    overviewRows.value = res.data.rows || []
  }).finally(() => { loading.value = false })
}

function openDetail(row) {
  current.value = { ...row }
  tab.value = 'material'
  keyword.value = ''
  pageNum.value = 1
  subView.value = null
  view.value = 'detail'
  loadTab()
}

function switchTenant() {
  keyword.value = ''
  pageNum.value = 1
  subView.value = null
  const t = tenantOptions.value.find(x => x.tenantCode === current.value.tenantCode)
  current.value = { ...(t || current.value) }
  loadTab()
}

function handleSearch() {
  pageNum.value = 1
  loadTab()
}

function openDocDetail(row) {
  subView.value = { kind: 'doc', type: tab.value, id: row.id }
}
function openMaterialDetail(row) {
  subView.value = { kind: 'material', id: row.id }
}
function openReceiptDetail(row) {
  subView.value = { kind: 'receipt', bizType: row.biz_type, uuid: row.uuid }
}
function openStockLedger(row) {
  subView.value = { kind: 'ledger', materialId: row.material_id, material: { ...row } }
}

function loadTab() {
  loading.value = true
  const code = current.value.tenantCode
  const query = { keyword: keyword.value || undefined, pageNum: pageNum.value, pageSize: pageSize.value }
  let req
  if (tab.value === 'material') req = listEntMaterial(code, query)
  else if (tab.value === 'stock') req = listEntStock(code, query)
  else if (tab.value === 'workorder') req = listEntWorkOrder(code, query)
  else if (tab.value === 'receipt') req = listEntReceipt(code, query)
  else req = listEntDocs(code, { ...query, type: tab.value })
  req.then(res => {
    rows.value = res.data.rows || []
    total.value = res.data.total || 0
  }).finally(() => { loading.value = false })
}

listTenants({}).then(res => { tenantOptions.value = res.data || [] })
loadOverview()
</script>

<style scoped>
.stat-row { margin-bottom: 14px; }
.stat-row .num { font-size: 26px; font-weight: 600; color: #303133; }
.stat-row .num.danger { color: #f56c6c; }
.stat-row .num.warn { color: #e6a23c; }
.stat-row .label { color: #909399; font-size: 13px; margin-top: 6px; }
.kpi { color: #909399; font-size: 12px; margin-left: 8px; }
.crumb { margin-bottom: 10px; }
.crumb.crumb-sub { margin-top: 2px; }
.crumb-sep { margin: 0 8px; color: #c0c4cc; }
.toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; flex-wrap: wrap; }
.stuck { color: #f56c6c; font-weight: 600; }
</style>
