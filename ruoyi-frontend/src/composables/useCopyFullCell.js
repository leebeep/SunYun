// ===== 截断单元格「复制取全值」拦截 =====
// 背景：show-overflow-tooltip 列用 ellipsis 裁尾，被裁掉的字符不参与 hit-test，
// 在同一格内拖选或双击选词只能复制到可见前缀（跨格框选时浏览器按整格扩选，本就是全值）。
// 目标：展示层零改动（列宽、悬浮 tooltip、观感都不动），仅当"选区落在同一个被裁格子内
// 且确实没选全"时，把剪贴板重写为该格的完整文本。
// 用 copy 事件的 clipboardData 而非 navigator.clipboard：前者走浏览器原生复制通道，
// 生产在 ICP 备案前以 http://IP 交付（非 secure context）时同样可用。
// 锚点：Element Plus 对带 show-overflow-tooltip 的 .cell 自动加 el-tooltip 类
// （table-column/render-helper），据此识别被裁格子，无需给各页面列模板逐个加标记。
const CELL_SELECTOR = '.el-table .cell.el-tooltip, .log-uuid, .tl-msg'

function toEl(node) { return node && node.nodeType === 1 ? node : node?.parentElement || null }
function cellOf(node) { return toEl(node)?.closest?.(CELL_SELECTOR) || null }
// 折叠空白：单元格文本里混有换行缩进，不归一会把"已选全"误判成"没选全"
function norm(s) { return (s || '').replace(/\s+/g, ' ').trim() }

function onCopy(e) {
  const sel = window.getSelection()
  // 输入框内的复制不产生 document 选区（rangeCount=0），天然走这里返回
  if (!sel || sel.isCollapsed || sel.rangeCount !== 1) return
  const range = sel.getRangeAt(0)
  const start = cellOf(range.startContainer)
  // 只处理整段选区落在同一个格子内的情况，跨格跨行交给浏览器原生扩选
  if (!start || start !== cellOf(range.endContainer)) return
  // 含按钮的格子（操作列）补全会把按钮文案一起复制走
  if (start.querySelector('button')) return
  const full = norm(start.textContent)
  const picked = norm(sel.toString())
  if (!full || !picked || picked === full || !full.includes(picked)) return
  if (!e.clipboardData) return
  e.preventDefault()
  e.clipboardData.setData('text/plain', full)
}

export function installCopyFullCell() {
  document.addEventListener('copy', onCopy)
}
