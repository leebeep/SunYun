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
