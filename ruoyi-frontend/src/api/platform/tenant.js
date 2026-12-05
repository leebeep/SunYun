import request from '@/utils/request'

export function listTenants(query) {
  return request({ url: '/platform/tenant/list', method: 'get', params: query })
}

export function createTenant(data) {
  return request({ url: '/platform/tenant', method: 'post', data })
}

export function updateTenant(data) {
  return request({ url: '/platform/tenant', method: 'put', data })
}

export function listClients(query) {
  return request({ url: '/platform/client/list', method: 'get', params: query })
}

export function updateClient(data) {
  return request({ url: '/platform/client', method: 'put', data })
}

export function resetMirrorPassword(tenantId) {
  return request({ url: `/platform/client/${tenantId}/reset-password`, method: 'post' })
}

// 平台运营看板（首页）：租户/用户/单量/客户端跨租户聚合统计
export function platformDashboard() {
  return request({ url: '/platform/dashboard/stats', method: 'get' })
}

// 生成企业海关客户端隧道接入包（zip 以 Base64 返回，前端解码保存）
export function makeTunnelPackage(tenantId, data) {
  return request({ url: `/platform/client/${tenantId}/tunnel-package`, method: 'post', data })
}

// 平台默认隧道网关地址（后台配置一次全平台生效），生成包对话框预填用；租户台账值优先
export function getTunnelDefault() {
  return request({ url: '/platform/tunnel/default', method: 'get' })
}

export function saveTunnelDefault(data) {
  return request({ url: '/platform/tunnel/default', method: 'put', data })
}

// 各租户业务库/镜像库当前结构版本与待升级脚本数（只读）
export function schemaStatus() {
  return request({ url: '/platform/schema/status', method: 'get' })
}

// 全部启用租户批量执行结构增量升级
export function upgradeAllSchema() {
  return request({ url: '/platform/schema/upgrade', method: 'post' })
}

// 单租户执行结构增量升级（失败重试 / 存量库补打基线标记）
export function upgradeTenantSchema(tenantCode) {
  return request({ url: `/platform/schema/upgrade/${tenantCode}`, method: 'post' })
}
