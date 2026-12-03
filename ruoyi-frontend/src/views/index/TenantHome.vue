<template>
  <div class="dashboard">
    <!-- 欢迎横幅 -->
    <section class="hero">
      <div class="hero-text">
        <h2>{{ greeting }}，{{ userStore.name }}</h2>
        <p>{{ todayText }} · 隼云ERP</p>
      </div>
      <div class="hero-brief" v-loading="loading">
        <div class="hero-item">
          <div class="hero-num">{{ stats.workOrder.active }}</div>
          <div class="hero-label">进行中工单</div>
        </div>
        <div class="hero-item">
          <div class="hero-num">{{ declarePending }}</div>
          <div class="hero-label">待回执申报</div>
        </div>
        <div class="hero-item">
          <div class="hero-num">{{ todoDocs }}</div>
          <div class="hero-label">待办单据</div>
        </div>
      </div>
    </section>

    <!-- 企业信息核实卡：企业登录即见开户资料，便于核对其与备案信息一致 -->
    <el-card v-if="tenantInfo.tenantCode" shadow="never" class="panel ent-card">
      <template #header>
        <span class="panel-title">企业信息核实</span>
        <el-tag size="small" effect="plain" class="panel-tag">{{ tenantInfo.tenantCode }}</el-tag>
        <el-tag v-if="tenantInfo.status === '0'" type="success" size="small" effect="plain" class="panel-tag">正常</el-tag>
        <el-tag v-else type="danger" size="small" effect="plain" class="panel-tag">已停用</el-tag>
      </template>
      <el-descriptions :column="3" size="small" border>
        <el-descriptions-item label="企业名称" :span="2">{{ tenantInfo.tenantName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="企业编码">{{ tenantInfo.tenantCode }}</el-descriptions-item>
        <el-descriptions-item label="统一社会信用代码">{{ tenantInfo.creditCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="海关企业代码">{{ tenantInfo.enterpCd || '-' }}</el-descriptions-item>
        <el-descriptions-item label="有效期至">{{ tenantInfo.expireTime || '长期' }}</el-descriptions-item>
        <el-descriptions-item label="在册用户">{{ tenantInfo.userCount ?? '-' }}{{ tenantInfo.maxUsers ? ` / 上限 ${tenantInfo.maxUsers}` : '' }}</el-descriptions-item>
        <el-descriptions-item label="联系人">{{ tenantInfo.contactName || '-' }}<span v-if="tenantInfo.contactPhone"> · {{ tenantInfo.contactPhone }}</span></el-descriptions-item>
        <el-descriptions-item label="开户时间">{{ tenantInfo.createTime || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div class="ent-hint">
        <el-icon><InfoFilled /></el-icon>
        请核对以上开户信息与贵司海关备案资料一致；如有出入，请联系平台管理员核实修改。
      </div>
    </el-card>

    <!-- 指标卡片:加载中整卡降透明度,避免逐卡转圈造成布局闪烁(P9/A1) -->
    <el-row :gutter="16" class="kpi-row" :class="{ 'is-loading': loading }">
      <el-col :xs="12" :sm="8" :lg="4" v-for="k in kpis" :key="k.key">
        <div class="kpi-card" :class="'kpi-' + k.tone" @click="go(k.path)">
          <div class="kpi-icon"><el-icon :size="20"><component :is="k.icon" /></el-icon></div>
          <div class="kpi-main">
            <div class="kpi-num">{{ k.value }}</div>
            <div class="kpi-title">{{ k.title }}</div>
            <div class="kpi-sub">{{ k.sub }}</div>
          </div>
        </div>
      </el-col>
    </el-row>

    <!-- 快捷导航与申报回执概览已移除：KPI 卡片即入口，回执明细见联网日志 -->

    <el-row :gutter="16">
      <!-- 近 7 日出入库趋势 -->
      <el-col :xs="24" :lg="14">
        <el-card shadow="never" class="panel">
          <template #header><span class="panel-title">近 7 日出入库趋势</span></template>
          <div class="chart-wrap" v-loading="loading">
            <div v-show="hasTrend" ref="trendRef" class="trend-chart" />
            <!-- 空数据态(P9/A2):无趋势数据时给出引导,而非空白图表 -->
            <BrEmpty v-if="!loading && !hasTrend" class="chart-empty" description="近 7 日暂无出入库记录" :image-size="64" />
          </div>
        </el-card>
      </el-col>
      <!-- 六类账存 -->
      <el-col :xs="24" :lg="10">
        <el-card shadow="never" class="panel">
          <template #header>
            <span class="panel-title">货物数量统计</span>
            <el-tag v-if="stockAlert" type="danger" size="small" effect="plain" class="panel-tag">存在差异数量</el-tag>
          </template>
          <div class="stock-list" v-loading="loading">
            <template v-if="stockCards.length">
              <div class="stock-row" v-for="c in stockCards" :key="c.markType">
                <span class="stock-name">{{ markLabel(c.markType) }}</span>
                <span class="stock-qty" :class="{ alert: isAlert(c.markType, c.balance) }">{{ c.balance ?? 0 }}</span>
              </div>
            </template>
            <!-- 空数据态(P9/A2) -->
            <BrEmpty v-else-if="!loading" class="stock-empty" description="暂无账存数据" :image-size="64" />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <!-- 业务流程 -->
      <el-col :span="24">
        <el-card shadow="never" class="panel">
          <template #header><span class="panel-title">业务流程</span></template>
          <div class="flow-strip">
            <template v-for="(s, i) in flowSteps" :key="s.label">
              <div class="flow-node" @click="go(s.path)">
                <el-icon :size="24"><component :is="s.icon" /></el-icon>
                <span>{{ s.label }}</span>
              </div>
              <el-icon v-if="i < flowSteps.length - 1" :size="20" class="flow-arrow"><Right /></el-icon>
            </template>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup name="TenantHome">
import * as echarts from 'echarts'
import { useResizeObserver } from '@vueuse/core'
import { dashboardStats, tenantInfo as fetchTenantInfo } from '@/api/bonded/biz'
import useUserStore from '@/store/modules/user'
import useSettingsStore from '@/store/modules/settings'

const router = useRouter()
const userStore = useUserStore()
const settingsStore = useSettingsStore()

const loading = ref(true)
const stats = ref({ workOrder: {}, flow: {}, declare: {}, stockCards: [], trend: [], recentLogs: [] })
const tenantInfo = ref({})

const markMap = {
  '1': '待维修货物', '2': '已维修货物', '3': '无法维修货物',
  '4': '维修用料件', '5': '旧件或坏件', '6': '边角料', '8': '维修服务费'
}
const markLabel = t => markMap[t] || t
// 1/2/3/5/6 类账存应为 0，非 0 即差异
const isAlert = (t, v) => t !== '4' && t !== '8' && Number(v) !== 0
const stockAlert = computed(() => stats.value.stockCards.some(c => isAlert(c.markType, c.balance)))
const declarePending = computed(() => stats.value.declare.pending || 0)
const todoDocs = computed(() => {
  const f = stats.value.flow
  return (f.IN?.pendingDeclare || 0) + (f.OUT?.pendingDeclare || 0)
})
const stockCards = computed(() => stats.value.stockCards || [])

// 业务流程（对应 README 业务链路，节点可点击进入对应单证页面）
const flowSteps = [
  { label: '物料备案', icon: 'Document', path: '/bonded/material' },
  { label: '入库', icon: 'Download', path: '/bonded/inbound' },
  { label: '工单发料', icon: 'SetUp', path: '/bonded/issue' },
  { label: '维修', icon: 'Tools', path: '/bonded/workorder' },
  { label: '工单收料', icon: 'Box', path: '/bonded/receive' },
  { label: '出库', icon: 'Upload', path: '/bonded/outbound' }
]

const kpis = computed(() => {
  const m = stats.value.material || {}
  const byStatus = m.byStatus || {}
  const w = stats.value.workOrder || {}
  const f = stats.value.flow
  const stockTotal = (stats.value.stockCards || []).reduce((s, c) => s + Number(c.balance || 0), 0)
  // KPI 配色（R11 方案甲，2026-12-01 定案）：图标块默认统一主色，颜色只在数值需要关注时出现——
  // 待回执 >0 转 warning；异常 / 退单 / 库存差异转 danger。颜色重新变成信号，六卡不再像彩虹
  const declareFail = Number(stats.value.declare.fail || 0)
  const declareTone = declareFail > 0 ? 'risk' : (declarePending.value > 0 ? 'attention' : 'normal')
  const outBack = Number(f.OUT?.back || 0)
  return [
    { key: 'material', icon: 'Document', tone: 'normal', title: '物料清单', value: m.total ?? '-', sub: `待申报 ${byStatus['0'] || 0} · 通过 ${byStatus['2'] || 0}`, path: '/bonded/material' },
    { key: 'workorder', icon: 'Tickets', tone: 'normal', title: '维修工单', value: w.active ?? '-', sub: `累计 ${w.total ?? 0} 单`, path: '/bonded/issue' },
    { key: 'in', icon: 'Download', tone: 'normal', title: '入库单', value: f.IN?.total ?? '-', sub: `今日 ${f.IN?.today || 0} · 待申报 ${f.IN?.pendingDeclare || 0}`, path: '/bonded/inbound' },
    { key: 'out', icon: 'Upload', tone: outBack > 0 ? 'risk' : 'normal', title: '出库单', value: f.OUT?.total ?? '-', sub: `今日 ${f.OUT?.today || 0} · 退单 ${f.OUT?.back || 0}`, path: '/bonded/outbound' },
    { key: 'declare', icon: 'Message', tone: declareTone, title: '申报待回执', value: stats.value.declare.pending ?? '-', sub: `异常 ${stats.value.declare.fail || 0}`, path: '/bonded/declare' },
    { key: 'stock', icon: 'DataLine', tone: stockAlert.value ? 'risk' : 'normal', title: '在库总量', value: stockTotal, sub: '六类货物合计', path: '/bonded/stock' }
  ]
})

const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '夜深了'
  if (h < 12) return '上午好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})
const todayText = computed(() => {
  const d = new Date()
  const weeks = ['日', '一', '二', '三', '四', '五', '六']
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月 ${d.getDate()} 日 星期${weeks[d.getDay()]}`
})

function go(path) { router.push(path) }

// ---------- 趋势图 ----------
// 统一色板(P9):专业企业蓝(主) + 琥珀(强调),明暗两套取值与 --br-* 令牌同源;
// echarts 无法读取 CSS 变量,故以常量镜像令牌值,在 option 中显式设置而非依赖默认白底。
const CHART_PALETTE = {
  light: {
    series: ['#2563eb', '#d97706'],            // 蓝 / 琥珀(与 KPI 强调色同语义)
    text: '#5c6b80',                            // = var(--br-muted) 明（P11 收深后取值，镜像需同步）
    axisLine: '#e2e8f0',
    splitLine: '#e2e8f0',
    tooltipBg: '#ffffff',                       // = var(--br-card) 明
    tooltipBorder: '#e8ecf1',                   // = var(--br-border) 明
    tooltipText: '#1e293b'                      // = var(--br-text) 明
  },
  dark: {
    series: ['#60a5fa', '#fbbf24'],            // 暗底提亮的蓝 / 琥珀
    text: '#9ca3af',                            // = var(--br-muted) 暗
    axisLine: '#2b2f36',
    splitLine: '#2b2f36',
    tooltipBg: '#1a1f26',                       // = var(--br-card) 暗
    tooltipBorder: '#2b2f36',                   // = var(--br-border) 暗
    tooltipText: '#e5e7eb'                      // = var(--br-text) 暗
  }
}
const trendRef = ref(null)
let chart = null
const chartTheme = computed(() => (settingsStore.isDark ? CHART_PALETTE.dark : CHART_PALETTE.light))
const hasTrend = computed(() => (stats.value.trend || []).length > 0)

function renderChart() {
  if (!trendRef.value) return
  const dates = stats.value.trend.map(t => t.date)
  const inQty = stats.value.trend.map(t => Number(t.inQty) || 0)
  const outQty = stats.value.trend.map(t => Number(t.outQty) || 0)
  // 无数据时销毁实例(空态由模板 BrEmpty 承接),数据来源与 series 结构不变
  if (!dates.length) {
    if (chart) { chart.dispose(); chart = null }
    return
  }
  const th = chartTheme.value
  const option = {
    backgroundColor: 'transparent',
    color: th.series,
    tooltip: {
      trigger: 'axis',
      backgroundColor: th.tooltipBg,
      borderColor: th.tooltipBorder,
      textStyle: { color: th.tooltipText, fontSize: 12 }
    },
    legend: { data: ['入库', '出库'], right: 8, textStyle: { color: th.text } },
    grid: { left: 8, right: 24, top: 36, bottom: 0, containLabel: true },
    xAxis: { type: 'category', data: dates, axisLine: { lineStyle: { color: th.axisLine } }, axisLabel: { color: th.text } },
    yAxis: { type: 'value', minInterval: 1, axisLabel: { color: th.text }, splitLine: { lineStyle: { color: th.splitLine } } },
    series: [
      { name: '入库', type: 'bar', barMaxWidth: 18, itemStyle: { color: th.series[0], borderRadius: [4, 4, 0, 0] }, data: inQty },
      { name: '出库', type: 'line', smooth: true, symbolSize: 6, itemStyle: { color: th.series[1] }, lineStyle: { width: 2, color: th.series[1] }, data: outQty }
    ]
  }
  if (!chart) chart = echarts.init(trendRef.value)
  chart.setOption(option, true)
}

function getStats() {
  loading.value = true
  dashboardStats().then(r => {
    stats.value = r.data || {}
    nextTick(renderChart)
  }).finally(() => { loading.value = false })
  // 企业信息核实卡（平台管理员返回空对象，卡片自动隐藏）
  fetchTenantInfo().then(r => { tenantInfo.value = r.data || {} })
}

watch(() => settingsStore.isDark, () => nextTick(renderChart))
useResizeObserver(trendRef, () => chart && chart.resize())

onMounted(getStats)
onBeforeUnmount(() => { chart && chart.dispose(); chart = null })
</script>

<style scoped>
.dashboard {
  padding: var(--br-space-4);
  background: var(--br-bg);
  min-height: calc(100vh - 84px);
}

/* 欢迎横幅：填充主色渐变（--br-primary 明暗同值，暗色不再被提亮档污染） */
.hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--br-space-4);
  padding: var(--br-space-4) var(--br-space-5);
  margin-bottom: var(--br-space-3);
  border-radius: var(--br-radius-xl);
  /* 品牌定案(12-01)：主色实底渐变降为浅蓝底，视觉重心让给 KPI；暗色下 light-9 自动变深块 */
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-8);
  color: var(--br-text);
}
.hero h2 { margin: 0 0 var(--br-space-1); font-size: 18px; font-weight: 700; color: var(--br-tag-text-primary); }
.hero p { margin: 0; font-size: 13px; color: var(--br-muted); }
.hero-brief { display: flex; gap: var(--br-space-6); }
.hero-item { text-align: center; cursor: default; }
.hero-num { font-size: 24px; font-weight: 700; line-height: 1.2; font-variant-numeric: tabular-nums; color: var(--br-text); }
.hero-label { font-size: 12px; margin-top: 2px; color: var(--br-muted); }

/* 企业信息核实卡 */
.ent-card { margin-bottom: var(--br-space-3); border-radius: var(--br-radius-xl); border: 1px solid var(--br-border); background: var(--br-card); }
.ent-card :deep(.el-card__header) { padding: var(--br-space-3) var(--br-space-5); border-bottom: 1px solid var(--br-border); display: flex; align-items: center; }
.ent-card :deep(.el-card__body) { padding: var(--br-space-3) var(--br-space-5); }
.ent-hint {
  display: flex; align-items: center; gap: 6px;
  margin-top: var(--br-space-3);
  font-size: 12px; color: var(--br-muted);
}

/* 指标卡片:层级 = 数值(主) > 标题(次) > 说明(弱);强调色全部走 EP 语义变量,暗黑自动适配 */
.kpi-row { margin-bottom: var(--br-space-3); }
.kpi-card {
  display: flex;
  align-items: center;
  gap: var(--br-space-3);
  padding: var(--br-space-3) 14px;
  margin-bottom: var(--br-space-2);
  background: var(--br-card);
  border: 1px solid var(--br-border);
  border-radius: var(--br-radius-xl);
  cursor: pointer;
  transition: box-shadow .2s, transform .2s, border-color .2s;
}
.kpi-card:hover {
  box-shadow: 0 6px 16px rgba(15, 23, 42, .1);
  border-color: var(--el-color-primary-light-7);
  transform: translateY(-2px);
}
.kpi-icon {
  width: 42px; height: 42px; flex-shrink: 0;
  display: flex; align-items: center; justify-content: center;
  border-radius: var(--br-radius-lg);
}
/* 图标块默认统一主色；条件色只承载「需要关注」的信号（R11 方案甲）：
   attention=待回执>0（琥珀），risk=异常/退单/库存差异（红）——颜色即信号 */
.kpi-normal .kpi-icon { background: var(--el-color-primary-light-9); color: var(--br-primary-text); }
.kpi-attention .kpi-icon { background: var(--el-color-warning-light-9); color: var(--br-tag-text-warning); }
.kpi-risk .kpi-icon { background: var(--el-color-danger-light-9); color: var(--br-tag-text-danger); }
/* 加载反馈(P9/A1):整组降透明度替代逐卡转圈,布局不塌陷、不闪烁 */
.kpi-row.is-loading .kpi-main { opacity: .5; }
.kpi-row.is-loading .kpi-card { pointer-events: none; }
.kpi-num {
  font-size: 24px; font-weight: 700; color: var(--br-text); line-height: 1.15;
  font-variant-numeric: tabular-nums;
}
.kpi-title { font-size: 13px; font-weight: 600; color: var(--br-text); margin-top: var(--br-space-1); }
.kpi-sub { font-size: 12px; color: var(--br-muted); margin-top: 2px; }

/* 面板 */
.panel { margin-bottom: var(--br-space-3); border-radius: var(--br-radius-xl); border: 1px solid var(--br-border); background: var(--br-card); }
.panel :deep(.el-card__header) { padding: var(--br-space-3) var(--br-space-5); border-bottom: 1px solid var(--br-border); display: flex; align-items: center; justify-content: space-between; }
.panel :deep(.el-card__body) { padding: var(--br-space-3) var(--br-space-5); }
.panel-title { font-size: 16px; font-weight: 600; color: var(--br-text); }
.panel-tag { margin-left: 10px; }

/* 趋势图:容器恒定高度,空态与图表等高占位避免卡片塌陷(P9/A1/A2) */
.chart-wrap { min-height: 196px; }
.trend-chart { height: 196px; }
.chart-empty { height: 196px; margin: 0; display: flex; align-items: center; justify-content: center; }
.chart-empty :deep(.el-empty__description) { font-size: 13px; color: var(--br-muted); }

/* 六类账存 */
.stock-list { display: flex; flex-direction: column; min-height: 120px; }
.stock-row {
  display: flex; justify-content: space-between; align-items: center;
  padding: 6px var(--br-space-1); border-bottom: 1px dashed var(--br-border); font-size: 13px;
  color: var(--br-text);
}
.stock-row:last-child { border-bottom: none; }
.stock-qty { font-weight: 700; font-variant-numeric: tabular-nums; }
.stock-qty.alert { color: var(--el-color-danger); }
.stock-empty :deep(.el-empty__description) { font-size: 13px; color: var(--br-muted); }

/* 业务流程 */
.flow-strip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--br-space-1) var(--br-space-4);
}
.flow-node {
  display: flex; flex-direction: column; align-items: center; gap: var(--br-space-2);
  padding: var(--br-space-3) 18px; border-radius: var(--br-radius-lg);
  color: var(--br-text); font-size: 13px;
  border: 1px solid transparent;
  cursor: pointer;
  transition: background .2s, border-color .2s, color .2s;
}
.flow-node .el-icon { color: var(--br-primary-text); }
.flow-node:hover { background: var(--br-hover); border-color: var(--br-border); }
.flow-arrow { color: var(--br-muted); flex-shrink: 0; }

/* 动效降级(与全局规范同源) */
@media (prefers-reduced-motion: reduce) {
  .kpi-card, .flow-node { transition: none; }
  .kpi-card:hover { transform: none; }
}
</style>
