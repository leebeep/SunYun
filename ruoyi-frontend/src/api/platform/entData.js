import request from '@/utils/request'

// 企业申报概览（方案C第一层）：每企业物料备案分布/单据量/待回执/最近回执
export function entDataOverview() {
  return request({ url: '/platform/data/overview', method: 'get' })
}

// 物料备案（下钻只读分页列表）
export function listEntMaterial(tenantCode, query) {
  return request({ url: `/platform/data/${tenantCode}/material/list`, method: 'get', params: query })
}

// 业务单证（下钻只读分页列表）：query.type = inbound/receive/issue/outbound
export function listEntDocs(tenantCode, query) {
  return request({ url: `/platform/data/${tenantCode}/docs/list`, method: 'get', params: query })
}

// 维修工单（下钻只读分页列表）
export function listEntWorkOrder(tenantCode, query) {
  return request({ url: `/platform/data/${tenantCode}/workorder/list`, method: 'get', params: query })
}

// 海关镜像回执（下钻只读分页列表，5 张镜像表 UNION）
export function listEntReceipt(tenantCode, query) {
  return request({ url: `/platform/data/${tenantCode}/receipt/list`, method: 'get', params: query })
}

// 库存结存（下钻只读分页列表）：每物料一行，海关口径与企业端同源
export function listEntStock(tenantCode, query) {
  return request({ url: `/platform/data/${tenantCode}/stock/list`, method: 'get', params: query })
}

// 库存台账流水（只读下钻分页，按物料）
export function listEntStockLedger(tenantCode, query) {
  return request({ url: `/platform/data/${tenantCode}/stock/ledger`, method: 'get', params: query })
}

// 业务单证详情（只读）：type = inbound/receive/issue/outbound，主表全字段 + items 物料明细
export function getEntDoc(tenantCode, type, id) {
  return request({ url: `/platform/data/${tenantCode}/docs/${type}/${id}`, method: 'get' })
}

// 物料备案详情（只读，完整申报字段）
export function getEntMaterial(tenantCode, id) {
  return request({ url: `/platform/data/${tenantCode}/material/${id}`, method: 'get' })
}

// 镜像回执行详情（只读）：bizType + 预录入编号定位最新一条
export function getEntReceipt(tenantCode, bizType, uuid) {
  return request({ url: `/platform/data/${tenantCode}/receipt/${bizType}/${encodeURIComponent(uuid)}`, method: 'get' })
}
