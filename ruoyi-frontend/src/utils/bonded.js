// ============================================================
// 保税维修公共展示工具（字段与展示规范）
// 1. 数量字段按单据语义命名：入库 storageCnt / 发料 issueQty /
//    收料 materialNum / 出库 deliveryCnt；列名对应「数量/发料数量/数量/出库数量」
// 2. 发料单不记币制（后端 BrIssueItem 无 currency 字段），其余单据金额列
//    统一「单价 | 币制 | 总价」顺序并用 fmtThousand 千分位展示
// 3. 空值规范：所有文本/数值列空值统一显示 '-'
// 4. 时间列规范：列表显示完整日期时间 fmtTimeShort（yyyy-MM-dd HH:mm），含秒全量 fmtTimeFull 用于 tooltip/详情
// 5. 表格密度：页面级表格标准密度，弹窗/嵌套子表用 size="small" 紧凑密度
// 6. 物料档案统一经 composables/useMaterialCache 读取，禁止页面自行 listMaterial
//    （出库表单的 markType='8' 服务费虚物料为例外）
// ============================================================

// 保税维修公共展示工具：海关状态映射（PRD §4.2，分阶段命名——同步*=系统链路、海关*=海关侧）
// desc 用于列头帮助与状态标签 hover 的白话释义
export const customsStatusMap = {
  '00': { label: '未同步镜像', type: 'info', desc: '尚未写入镜像库' },
  '10': { label: '已同步镜像', type: 'primary', desc: '已写镜像库，等客户端采集；超时（默认2小时）列表标红，提醒打开客户端' },
  '20': { label: '已同步海关', type: 'primary', desc: '客户端已推送，海关已受理，等审核回执；长时间无结果可主动查询' },
  '90': { label: '采集超时', type: 'danger', desc: '历史遗留状态，收到回执后会自动归位' },
  '21': { label: '海关处理中', type: 'primary', desc: '收到海关处理中回执，等待最终结果，可主动查询' },
  '2Y': { label: '海关入库成功', type: 'success', desc: '申报数据已进入海关系统' },
  '2N': { label: '海关入库失败', type: 'danger', desc: '海关退回：查看回执消息，改单后变更重报' },
  '22': { label: '海关审核通过', type: 'success', desc: '海关审核通过（终态）' },
  '23': { label: '海关转人工', type: 'warning', desc: '海关转人工审核' },
  '24': { label: '海关退单', type: 'danger', desc: '海关退单：查看回执消息，改单后变更重报；无法修正可作废后重开' },
  '29': { label: '已作废', type: 'info', desc: '作废申报已完成，单据/备案归档不可再报' }
}
export function cstLabel(s) { return customsStatusMap[s]?.label || s || '-' }
export function cstType(s) { return customsStatusMap[s]?.type || 'info' }
export function cstDesc(s) { return customsStatusMap[s]?.desc || '' }
// 列头帮助文案（海关状态列问号图标 hover）：结构化对象，StatusHelp 逐行渲染
// intro 一句定义；items 一行一个状态（type 徽标色与列表 el-tag 对应）；note 自动维护方式备注
export const customsStatusHelp = {
  intro: '申报数据从系统到海关的同步进度。状态名带「同步」的属于系统链路环节，带「海关」的属于海关侧处理环节。',
  items: [
    { code: '00', label: '未同步镜像', type: 'info', desc: '尚未写入镜像库' },
    { code: '10', label: '已同步镜像', type: 'primary', desc: '已写镜像库等客户端采集；超时（默认2小时）列表标红，提醒打开客户端' },
    { code: '20', label: '已同步海关', type: 'primary', desc: '客户端已采集推送，海关已受理（预录入编号已回写），等审核回执；长时间无结果可主动查询' },
    { code: '21', label: '海关处理中', type: 'primary', desc: '收到海关处理中回执，等待最终结果，可主动查询' },
    { code: '2Y', label: '海关入库成功', type: 'success', desc: '申报数据已进入海关系统' },
    { code: '2N', label: '海关入库失败', type: 'danger', desc: '海关退回：查看回执消息，改单后变更重报' },
    { code: '22', label: '海关审核通过', type: 'success', desc: '海关审核通过（终态）' },
    { code: '23', label: '海关转人工', type: 'warning', desc: '海关转人工审核' },
    { code: '24', label: '海关退单', type: 'danger', desc: '海关退单：查看回执消息，改单后变更重报；无法修正可作废后重开' },
    { code: '29', label: '已作废', type: 'info', desc: '作废申报完成，单据/备案归档不可再报（终态）' },
    { code: '90', label: '采集超时', type: 'danger', desc: '历史遗留状态，收到回执后会自动归位' }
  ],
  note: '回执由海关客户端采集写回，状态随之自动推进，无需人工填写。'
}
export const returnTypes = [
  { value: '1', label: '1-未使用料件' },
  { value: '5', label: '5-已维修货物' },
  { value: '6', label: '6-维修用料件' },
  { value: '7', label: '7-坏损零部件' },
  { value: '8', label: '8-维修服务费(自动生成)' },
  { value: '9', label: '9-边角料' },
  { value: 'a', label: 'a-残次品' }
]
// 出库业务类型（SDO2 busiType）
export const outboundBusiTypes = [
  { value: '03', label: '03-销毁' },
  { value: '04', label: '04-复运出境' },
  { value: '05', label: '05-复运回境内区外' },
  { value: '99', label: '99-其他' }
]
// 申报报文类型
export const declareBizTypes = [
  { value: 'EPD101', label: '料件成品备案' },
  { value: 'PTO2', label: '入库清单' },
  { value: 'RRD2', label: '工单发料' },
  { value: 'MSO2', label: '工单收料' },
  { value: 'SDO2', label: '出库清单' }
]
export const declareResultMap = {
  PENDING: { label: '待回执', type: 'primary' },
  Y: { label: '入库成功', type: 'success' },
  N: { label: '入库失败', type: 'danger' },
  '1': { label: '通过', type: 'success' },
  '2': { label: '转人工', type: 'warning' },
  '3': { label: '退单', type: 'danger' }
}
export function declResultLabel(s) { return declareResultMap[s]?.label || s || '-' }
export function declResultType(s) { return declareResultMap[s]?.type || 'info' }
// 货物类型（六类标记）选项（标签仅用于类型筛选/展示；物料名称按字面原样存取，不拼接标记后缀）
export const materialMarkTypes = [
  { value: '1', label: '待维修货物' },
  { value: '2', label: '已维修货物' },
  { value: '3', label: '无法维修货物' },
  { value: '4', label: '维修用料件' },
  { value: '5', label: '旧件或坏件' },
  { value: '6', label: '边角料' },
  { value: '8', label: '维修服务费' }
]

// 业务状态（doc_status）：02待审核/04已申报 为历史遗留死状态，已移除；
// 03=审核通过（企业内部审核、已记账并推送申报；"申报中"由海关状态10/20/21联动显示）
// desc 用于列头帮助与状态标签 hover 的白话释义
export const docStatusMap = {
  '01': { label: '草稿', type: 'info', desc: '新建未审核：可修改、可删除、可提交审核' },
  '03': { label: '审核通过', type: 'primary', desc: '企业内部审核通过并已记账推送（不是海关审核！海关结果看海关状态列）；在途（海关状态20/21）时锁定编辑' },
  '05': { label: '申报通过', type: 'success', desc: '海关回执确认成功：单据锁定，只能作废' },
  '06': { label: '退单', type: 'danger', desc: '海关退单后的本地处置态（对应海关 2N/24）：可修改单据后变更重报，或作废' },
  '07': { label: '已作废', type: 'info', desc: '作废申报完成，已冲销台账，单据归档' }
}
// 列头帮助文案（单据状态列问号图标 hover）
export const docStatusHelp = {
  intro: '单据在系统内的流转进度，决定单据当前是否允许修改、删除。',
  items: [
    { code: '01', label: '草稿', type: 'info', desc: '新建未审核：可修改、可删除、可提交审核' },
    { code: '03', label: '审核通过', type: 'primary', desc: '企业内部审核通过并已记账推送（不是海关审核！海关结果看海关状态列）；在途锁定编辑' },
    { code: '05', label: '申报通过', type: 'success', desc: '海关回执确认成功：单据锁定，只能作废（终态）' },
    { code: '06', label: '退单', type: 'danger', desc: '海关退单后的本地处置态（对应海关 2N/24）：可改单后变更重报，或作废' },
    { code: '07', label: '已作废', type: 'info', desc: '作废申报完成，已冲销台账，单据归档（终态）' }
  ],
  note: '海关回执成功/退单会联动推进本状态；列表显示「申报中」= 03 且海关状态 10/20/21 在途。'
}
export const docStatusOptions = Object.entries(docStatusMap).map(([value, v]) => ({ value, label: v.label }))
const declaringCustomsStatus = ['10', '20', '21']
export function docStatusLabel(status, customsStatus) {
  if (status === '03' && declaringCustomsStatus.includes(customsStatus)) return '申报中'
  return docStatusMap[status]?.label || status || '-'
}
export function docStatusType(status, customsStatus) {
  if (status === '03' && declaringCustomsStatus.includes(customsStatus)) return 'primary'
  return docStatusMap[status]?.type || 'info'
}

// 物料备案状态（declare_status）：我方备案申报流程，决定物料能否修改/重报
export const declareStatusMap = {
  '0': { label: '未申报', type: 'info', icon: 'EditPen', desc: '新增默认；作废完成的物料也回到此状态，可重新备案（历史见申报日志）' },
  '1': { label: '已申报', type: 'primary', icon: 'Clock', desc: '已写镜像库等回执，此时海关状态必为 10 已同步镜像 / 20 已同步海关 / 21 海关处理中 之一' },
  '2': { label: '通过', type: 'success', icon: 'CircleCheckFilled', desc: '海关备案通过：物料锁定，只能变更/作废' },
  '3': { label: '退单', type: 'danger', icon: 'CircleCloseFilled', desc: '海关退单：修正后可重新备案' }
}
export function declareStatusLabel(s) { return declareStatusMap[s]?.label || s || '-' }
export function declareStatusType(s) { return declareStatusMap[s]?.type || 'info' }
export function declareStatusIcon(s) { return declareStatusMap[s]?.icon || null }
// 列头帮助文案（备案状态列问号图标 hover）
export const declareStatusHelp = {
  intro: '物料备案的申报进度，决定物料当前是否允许修改、变更或重新申报。',
  items: [
    { code: '0', label: '未申报', type: 'info', desc: '新增默认；作废完成的物料也回到此状态，可重新备案（历史见申报日志）' },
    { code: '1', label: '已申报', type: 'primary', desc: '已写镜像库等回执，此时海关状态必为 10/20/21 之一' },
    { code: '2', label: '通过', type: 'success', desc: '海关备案通过：物料锁定，只能变更/作废' },
    { code: '3', label: '退单', type: 'danger', desc: '海关退单：修正后可重新备案' }
  ],
  note: '系统自动维护：保存即申报（自动申报开关开），回执由客户端采集写回后自动更新。'
}
// 列头帮助文案（申报日志回执状态列问号图标 hover），状态含义与 declareResultMap 对应
export const receiptStatusHelp = {
  intro: '海关回执结果：本次申报报文的处理结论。',
  items: [
    { code: 'PENDING', label: '待回执', type: 'primary', desc: '已申报等回执，由海关客户端采集写回' },
    { code: 'Y', label: '入库成功', type: 'success', desc: '申报数据已进入海关系统' },
    { code: 'N', label: '入库失败', type: 'danger', desc: '海关退回：查看回执消息，改单后变更重报' },
    { code: '1', label: '通过', type: 'success', desc: '海关审核通过（料件成品备案类报文）' },
    { code: '2', label: '转人工', type: 'warning', desc: '海关转人工审核' },
    { code: '3', label: '退单', type: 'danger', desc: '海关退单：查看回执消息 → 改单 → 变更重报' }
  ],
  note: '回执结果会联动推进对应单据的「单据状态」与物料的「备案状态」。'
}
// 维修工单状态（order_status）：列表/详情共用；desc 供列头帮助弹层使用
export const woStatusMap = {
  '01': { label: '01 立项', type: 'info', desc: '工单已创建：可编辑、可删除' },
  '02': { label: '02 维修中', type: 'primary', desc: '维修进行中，发料/收回持续流转' },
  '03': { label: '03 已收齐', type: 'success', desc: '发出料件已全部收回，待出清' },
  '04': { label: '04 已出清', type: 'warning', desc: '料件成品已出清（复运出境/销毁等），可执行结案' },
  '05': { label: '05 已结案', type: 'success', desc: '结案归档终态，不可再编辑' }
}
// 列头帮助文案（维修工单状态列问号图标 hover）
export const orderStatusHelp = {
  intro: '维修工单流转：一票工单从立项到结案的进度。',
  items: [
    { code: '01', label: '立项', type: 'info', desc: '工单已创建：可编辑、可删除' },
    { code: '02', label: '维修中', type: 'primary', desc: '维修进行中，发料/收回持续流转' },
    { code: '03', label: '已收齐', type: 'success', desc: '发出料件已全部收回，待出清' },
    { code: '04', label: '已出清', type: 'warning', desc: '料件成品已出清（复运出境/销毁等），可执行结案' },
    { code: '05', label: '已结案', type: 'success', desc: '结案归档终态，不可再编辑' }
  ],
  note: '「结案」需在 04 已出清 后执行；删除仅限 01 立项。'
}

/**
 * 申报执行策略联动：返回单据当前允许的执行策略数组（'1'备案/'2'变更/'3'作废）
 * 规则：已申报过（有预录入编号）只能变更/作废，不允许再次备案；
 * 申报在途（03+10/20/21）与已作废（07）一律禁止申报
 */
export function allowedExecTypes(row) {
  if (!row) return []
  const ds = row.docStatus
  const cs = row.customsStatus
  if (ds === '07' || cs === '29') return []
  if (ds === '03' && declaringCustomsStatus.includes(cs)) return []
  const allowed = []
  if (ds === '03' && !row.lastUuid) allowed.push('1')
  if (row.lastUuid && ['03', '05', '06'].includes(ds)) allowed.push('2', '3')
  return allowed
}

// ===== 展示辅助：状态图标 / 时间短格式 / 数字千分位 =====
// 状态图标辅助色弱用户区分语义（颜色之外的第二编码）
// 方案A 口径：图标只承载「语义族」，同一语义族全族同图标；在途/申报中由文案与配色区分，
// 不再靠 Finished↔Loading 双态（Loading 动效只留给真正在跑的操作按钮）
export const docStatusIconMap = {
  '01': 'EditPen',
  '03': 'Finished',
  '05': 'CircleCheckFilled',
  '06': 'CircleCloseFilled',
  '07': 'CircleClose'
}
export function docStatusIcon(status) { return docStatusIconMap[status] || null }
// 在途（10/20/21/90）统一 Clock；退单（24）与入库失败（2N）统一红叉，回退语义交给操作列「变更」
export const customsStatusIconMap = {
  '00': 'EditPen',
  '10': 'Clock',
  '20': 'Clock',
  '90': 'Clock',
  '21': 'Clock',
  '2Y': 'CircleCheckFilled',
  '22': 'CircleCheckFilled',
  '2N': 'CircleCloseFilled',
  '23': 'WarningFilled',
  '24': 'CircleCloseFilled',
  '29': 'CircleClose'
}
export function cstIcon(s) { return customsStatusIconMap[s] || null }
// 申报回执结果图标
export const declareResultIconMap = {
  PENDING: 'Clock',
  Y: 'CircleCheckFilled',
  '1': 'CircleCheckFilled',
  N: 'CircleCloseFilled',
  '2': 'WarningFilled',
  '3': 'CircleCloseFilled'
}
export function declResultIcon(s) { return declareResultIconMap[s || 'PENDING'] || null }

/** 列表时间格式 yyyy-MM-dd HH:mm（含秒全量用 fmtTimeFull 配 tooltip） */
export function fmtTimeShort(t) { return t ? String(t).replace('T', ' ').slice(0, 16) : '-' }
export function fmtTimeFull(t) { return t ? String(t).replace('T', ' ').slice(0, 19) : '-' }

/** 数字千分位展示（最多保留 6 位小数） */
export function fmtThousand(v) {
  if (v === null || v === undefined || v === '' || isNaN(Number(v))) return '-'
  return Number(v).toLocaleString('zh-CN', { maximumFractionDigits: 6 })
}

// ===== 表头列筛选（el-table filters + 远端 filter-change，按全量数据筛选） =====
/** 枚举映射({值:{label}})或选项数组([{value,label}]) → el-table-column 的 filters */
export function enumToFilters(source) {
  const entries = Array.isArray(source)
    ? source.map(o => [o.value, o.label])
    : Object.entries(source).map(([k, v]) => [k, v.label])
  return entries.map(([value, label]) => ({ text: String(label), value }))
}
/** filter-change 统一处理：勾选值写入 queryParams[key + 'List']，未勾选置空数组（与顶部多选共用同一键，packListQuery 时空数组不发参） */
export function applyFilterChange(queryParams, filters) {
  for (const [key, vals] of Object.entries(filters || {})) {
    queryParams[key + 'List'] = vals && vals.length ? [...vals] : []
  }
}
/** 发送查询前打包：数组参数（xxxList 多选）折叠为逗号串，由 Spring 绑定为 List；空数组置 null */
export function packListQuery(params) {
  const q = { ...params }
  for (const k of Object.keys(q)) {
    if (Array.isArray(q[k])) q[k] = q[k].length ? q[k].join(',') : null
  }
  return q
}
/** 导出文件名：`入库单_20261129_1530.xlsx`，勾选时加后缀 `_所选N条` */
export function exportFileName(title, selectedCount) {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  const stamp = `${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}_${p(d.getHours())}${p(d.getMinutes())}`
  return `${title}_${stamp}${selectedCount ? '_所选' + selectedCount + '条' : ''}.xlsx`
}
