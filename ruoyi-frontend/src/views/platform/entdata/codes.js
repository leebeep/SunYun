// 平台「企业数据查询」码表：与后端 schema 注释同口径，index.vue 与详情组件共用。
// 入库/出库业务类型、收料类型等取值口径对齐企业端 utils/bonded.js 与各详情页。
export const markType = { '1': ['待修复', 'primary'], '2': ['已修复', 'success'], '3': ['无法修复', 'danger'], '4': ['维修用料', 'warning'], '5': ['旧件坏件', 'info'], '6': ['边角料', 'info'], '8': ['维修服务费', 'warning'] }
export const gType = { I: '料件', E: '成品', S: '半成品' }
export const declareStatus = { '0': ['待申报', 'info'], '1': ['申报中', 'primary'], '2': ['已通过', 'success'], '3': ['退单', 'danger'] }
export const docStatus = { '01': ['草稿', 'info'], '03': ['审核通过', 'primary'], '05': ['申报通过', 'success'], '06': ['退单', 'danger'], '07': ['已作废', 'info'] }
export const customsStatus = { '00': ['未申报', 'info'], '10': ['待采集', 'info'], '20': ['已采集', 'primary'], '90': ['采集超时', 'danger'], '21': ['申报中', 'primary'], '2Y': ['入库成功', 'success'], '2N': ['入库失败', 'danger'], '22': ['通过', 'success'], '23': ['转人工', 'warning'], '24': ['退单', 'danger'], '29': ['已作废', 'info'] }
export const orderStatus = { '01': ['立项', 'info'], '02': ['维修中', 'primary'], '03': ['已收齐', 'success'], '04': ['已出清', 'warning'], '05': ['已结案', 'success'] }
export const executeType = { '1': '备案', '2': '变更', '3': '作废' }
export const receiptBiz = { EPD101: '料件成品备案', PTO2: '入库单', RRD2: '发料单', MSO2: '收料单', SDO2: '出库单' }

// 入库/出库业务类型口径不同：入库 04=待维修货物/05=维修用料；出库 03=销毁/04=复运出境/05=复运回境内区外
export const inboundBusiType = { '04': ['待维修货物', 'primary'], '05': ['维修用料', 'success'], '99': ['其他', 'info'] }
export const outboundBusiType = { '03': ['销毁', 'info'], '04': ['复运出境', 'primary'], '05': ['复运回境内区外', 'success'], '99': ['其他', 'info'] }

// 收料明细退回类型（企业端 utils/bonded.js returnTypes）
export const returnTypes = { '1': '1-未使用料件', '5': '5-已维修货物', '6': '6-维修用料件', '7': '7-坏损零部件', '8': '8-维修服务费(自动生成)', '9': '9-边角料', 'a': 'a-残次品' }

// 库存台账业务环节（企业端 stock/detail.vue bizLabel）
export const ledgerBiz = { IN: ['入库', 'success'], ISSUE: ['发料', 'warning'], RCV: ['收料', 'primary'], OUT: ['出库', 'danger'] }

// 发料/出库明细货物来源类型
export const goodsSourceType = { g: 'g-入库清单', i: 'i-工单收料' }

// 关联申报单证类型（入库/出库口径不同）
export const inboundRelaFormType = { '01': '01-径予放行申明', '02': '02-公服入库单', '03': '03-报关单', '05': '05-异常调整', '99': '99-其他' }
export const outboundRelaFormType = { '03': '03-报关单', '04': '04-公服出库单', '99': '99-其他' }

export function tagOf(map, val) {
  const m = map[val]
  return m ? { text: m[0], type: m[1] } : { text: val || '—', type: 'info' }
}

export function labelOf(map, val) {
  return map[val] ?? val ?? '—'
}
