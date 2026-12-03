<template>
  <div class="dashboard">
    <!-- 欢迎横幅 -->
    <section class="hero">
      <div class="hero-text">
        <h2>{{ greeting }}，{{ userStore.name }}</h2>
        <p>{{ todayText }} · 隼云ERP · 平台运营看板</p>
      </div>
      <div class="hero-brief" v-loading="loading">
        <div class="hero-item">
          <div class="hero-num">{{ stat.tenants?.active ?? '-' }}<span class="hero-sub">/{{ stat.tenants?.total ?? '-' }}</span></div>
          <div class="hero-label">在营租户</div>
        </div>
        <div class="hero-item">
          <div class="hero-num">{{ stat.users ?? '-' }}</div>
          <div class="hero-label">企业用户</div>
        </div>
        <div class="hero-item">
          <div class="hero-num">{{ stat.docs?.today ?? '-' }}</div>
          <div class="hero-label">今日单量</div>
        </div>
        <div class="hero-item">
          <div class="hero-num">{{ stat.clients?.online ?? '-' }}</div>
          <div class="hero-label">客户端在线</div>
        </div>
      </div>
    </section>

    <!-- 指标卡片 -->
    <el-row :gutter="16" class="kpi-row" :class="{ 'is-loading': loading }">
      <el-col :xs="12" :sm="8" :lg="6" v-for="k in kpis" :key="k.key">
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

    <el-row :gutter="16">
      <!-- 近 7 日全平台出入库趋势 -->
      <el-col :xs="24" :lg="14">
        <el-card shadow="never" class="panel">
          <template #header><span class="panel-title">近 7 日全平台出入库趋势</span></template>
          <div class="chart-wrap" v-loading="loading">
            <div v-show="hasTrend" ref="trendRef" class="trend-chart" />
            <BrEmpty v-if="!loading && !hasTrend" class="chart-empty" description="全平台近 7 日暂无出入库记录" :image-size="64" />
          </div>
        </el-card>
      </el-col>
      <!-- 海关客户端 -->
      <el-col :xs="24" :lg="10">
        <el-card shadow="never" class="panel">
          <template #header>
            <span class="panel-title">海关客户端</span>
            <el-button link type="primary" @click="go('/platform/client')">管理 →</el-button>
          </template>
          <div class="client-list" v-loading="loading">
            <div class="client-row">
              <span>已启用隧道</span>
              <span class="client-num ok">{{ stat.clients?.enabled ?? 0 }}</span>
            </div>
            <div class="client-row">
              <span>未签发</span>
              <span class="client-num">{{ stat.clients?.total - (stat.clients?.enabled ?? 0) - (stat.clients?.revoked ?? 0) }}</span>
            </div>
            <div class="client-row">
              <span>已吊销</span>
              <span class="client-num warn">{{ stat.clients?.revoked ?? 0 }}</span>
            </div>
            <div class="client-row">
              <span>24h 内有回执心跳</span>
              <span class="client-num" :class="{ ok: (stat.clients?.online ?? 0) > 0 }">{{ stat.clients?.online ?? 0 }}</span>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <!-- 租户概览 -->
      <el-col :xs="24" :lg="14">
        <el-card shadow="never" class="panel">
          <template #header>
            <span class="panel-title">租户概览</span>
            <el-button link type="primary" @click="go('/platform/tenant')">企业租户管理 →</el-button>
          </template>
          <el-table :data="stat.tenantRows || []" v-loading="loading" size="small" class="tenant-table">
            <el-table-column label="企业" min-width="130">
              <template #default="{ row }">
                <div class="tt-name">{{ row.tenantName || '-' }}</div>
                <div class="tt-code">{{ row.tenantCode }}</div>
              </template>
            </el-table-column>
            <el-table-column label="用户" prop="userCount" width="64" align="right" />
            <el-table-column label="累计单量" prop="docTotal" width="86" align="right" />
            <el-table-column label="今日" prop="docToday" width="64" align="right" />
            <el-table-column label="隧道" width="84" align="center">
              <template #default="{ row }">
                <el-tag :type="row.tunnelStatus === '1' ? 'success' : row.tunnelStatus === '2' ? 'danger' : 'info'" size="small">
                  {{ row.tunnelStatus === '1' ? '已启用' : row.tunnelStatus === '2' ? '已吊销' : '未签发' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="有效期" width="104" align="center">
              <template #default="{ row }">{{ fmtDate(row.expireTime) }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
      <!-- 最近平台操作 -->
      <el-col :xs="24" :lg="10">
        <el-card shadow="never" class="panel">
          <template #header><span class="panel-title">最近平台操作</span></template>
          <div class="log-list" v-loading="loading">
            <template v-if="recentLogs.length">
              <div class="log-row" v-for="(l, i) in recentLogs" :key="i">
                <div class="log-main">
                  <span class="log-operator">{{ l.operator }}</span>
                  <el-tag size="small" effect="plain" class="log-action">{{ l.action }}</el-tag>
                  <span v-if="l.tenantCode" class="log-tenant">{{ l.tenantCode }}</span>
                  <el-tag v-if="l.status === '1'" type="danger" size="small" effect="plain">失败</el-tag>
                </div>
                <div class="log-detail">{{ l.detail || '-' }}</div>
                <div class="log-time">{{ l.createTime }}</div>
              </div>
            </template>
            <BrEmpty v-else-if="!loading" description="暂无平台操作记录" :image-size="64" />
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup name="PlatformHome">
import * as echarts from 'echarts'
import { useResizeObserver } from '@vueuse/core'
import { platformDashboard } from '@/api/platform/tenant'
import useUserStore from '@/store/modules/user'
import useSettingsStore from '@/store/modules/settings'

const router = useRouter()
const userStore = useUserStore()
const settingsStore = useSettingsStore()

const loading = ref(true)
const stat = ref({})

const kpis = computed(() => {
  const t = stat.value.tenants || {}
  const c = stat.value.clients || {}
  const d = stat.value.docs || {}
  const expiring = Number(t.expiring || 0)
  const revoked = Number(c.revoked || 0)
  return [
    { key: 'tenants', icon: 'Peoples', tone: 'normal', title: '企业租户', value: t.total ?? '-', sub: `在营 ${t.active ?? 0}${expiring > 0 ? ` · 30 天内到期 ${expiring}` : ''}`, path: '/platform/tenant' },
    { key: 'users', icon: 'User', tone: 'normal', title: '企业用户', value: stat.value.users ?? '-', sub: '全部租户在册用户', path: '/platform/tenant' },
    { key: 'docs', icon: 'Tickets', tone: 'normal', title: '业务单量', value: d.total ?? '-', sub: `五类单证 · 今日 ${d.today ?? 0}`, path: '/platform/tenant' },
    { key: 'clients', icon: 'Monitor', tone: revoked > 0 ? 'risk' : 'normal', title: '海关客户端', value: c.enabled ?? '-', sub: `在线 ${c.online ?? 0} · 吊销 ${revoked}`, path: '/platform/client' }
  ]
})

const recentLogs = computed(() => (stat.value.recentLogs || []).slice(0, 8))
const hasTrend = computed(() => (stat.value.trend || []).some(t => Number(t.inQty) > 0 || Number(t.outQty) > 0))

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

function fmtDate(v) {
  return v ? String(v).slice(0, 10) : '长期'
}
function go(path) { router.push(path) }

// ---------- 趋势图（与租户首页同一色板，echarts 读不到 CSS 变量故以常量镜像令牌值） ----------
const CHART_PALETTE = {
  light: {
    series: ['#2563eb', '#d97706'],
    text: '#5c6b80',
    axisLine: '#e2e8f0',
    splitLine: '#e2e8f0',
    tooltipBg: '#ffffff',
    tooltipBorder: '#e8ecf1',
    tooltipText: '#1e293b'
  },
  dark: {
    series: ['#60a5fa', '#fbbf24'],
    text: '#9ca3af',
    axisLine: '#2b2f36',
    splitLine: '#2b2f36',
    tooltipBg: '#1a1f26',
    tooltipBorder: '#2b2f36',
    tooltipText: '#e5e7eb'
  }
}
const trendRef = ref(null)
let chart = null
const chartTheme = computed(() => (settingsStore.isDark ? CHART_PALETTE.dark : CHART_PALETTE.light))

function renderChart() {
  if (!trendRef.value) return
  const trend = stat.value.trend || []
  if (!trend.length) {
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
    xAxis: { type: 'category', data: trend.map(t => t.date), axisLine: { lineStyle: { color: th.axisLine } }, axisLabel: { color: th.text } },
    yAxis: { type: 'value', minInterval: 1, axisLabel: { color: th.text }, splitLine: { lineStyle: { color: th.splitLine } } },
    series: [
      { name: '入库', type: 'bar', barMaxWidth: 18, itemStyle: { color: th.series[0], borderRadius: [4, 4, 0, 0] }, data: trend.map(t => Number(t.inQty) || 0) },
      { name: '出库', type: 'line', smooth: true, symbolSize: 6, itemStyle: { color: th.series[1] }, lineStyle: { width: 2, color: th.series[1] }, data: trend.map(t => Number(t.outQty) || 0) }
    ]
  }
  if (!chart) chart = echarts.init(trendRef.value)
  chart.setOption(option, true)
}

function getStats() {
  loading.value = true
  platformDashboard().then(r => {
    stat.value = r.data || {}
    nextTick(renderChart)
  }).finally(() => { loading.value = false })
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

/* 欢迎横幅（与租户首页同源样式） */
.hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--br-space-4);
  padding: var(--br-space-4) var(--br-space-5);
  margin-bottom: var(--br-space-3);
  border-radius: var(--br-radius-xl);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-8);
  color: var(--br-text);
}
.hero h2 { margin: 0 0 var(--br-space-1); font-size: 18px; font-weight: 700; color: var(--br-tag-text-primary); }
.hero p { margin: 0; font-size: 13px; color: var(--br-muted); }
.hero-brief { display: flex; gap: var(--br-space-6); }
.hero-item { text-align: center; cursor: default; }
.hero-num { font-size: 24px; font-weight: 700; line-height: 1.2; font-variant-numeric: tabular-nums; color: var(--br-text); }
.hero-sub { font-size: 14px; font-weight: 600; color: var(--br-muted); }
.hero-label { font-size: 12px; margin-top: 2px; color: var(--br-muted); }

/* 指标卡片（与租户首页同源样式） */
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
.kpi-normal .kpi-icon { background: var(--el-color-primary-light-9); color: var(--br-primary-text); }
.kpi-attention .kpi-icon { background: var(--el-color-warning-light-9); color: var(--br-tag-text-warning); }
.kpi-risk .kpi-icon { background: var(--el-color-danger-light-9); color: var(--br-tag-text-danger); }
.kpi-row.is-loading .kpi-main { opacity: .5; }
.kpi-row.is-loading .kpi-card { pointer-events: none; }
.kpi-num { font-size: 24px; font-weight: 700; color: var(--br-text); line-height: 1.15; font-variant-numeric: tabular-nums; }
.kpi-title { font-size: 13px; font-weight: 600; color: var(--br-text); margin-top: var(--br-space-1); }
.kpi-sub { font-size: 12px; color: var(--br-muted); margin-top: 2px; }

/* 面板 */
.panel { margin-bottom: var(--br-space-3); border-radius: var(--br-radius-xl); border: 1px solid var(--br-border); background: var(--br-card); }
.panel :deep(.el-card__header) { padding: var(--br-space-3) var(--br-space-5); border-bottom: 1px solid var(--br-border); display: flex; align-items: center; justify-content: space-between; }
.panel :deep(.el-card__body) { padding: var(--br-space-3) var(--br-space-5); }
.panel-title { font-size: 16px; font-weight: 600; color: var(--br-text); }

/* 客户端状态 */
.client-list { display: flex; flex-direction: column; min-height: 120px; }
.client-row {
  display: flex; justify-content: space-between; align-items: center;
  padding: 8px var(--br-space-1); border-bottom: 1px dashed var(--br-border);
  font-size: 13px; color: var(--br-text);
}
.client-row:last-child { border-bottom: none; }
.client-num { font-weight: 700; font-variant-numeric: tabular-nums; }
.client-num.ok { color: var(--el-color-success); }
.client-num.warn { color: var(--el-color-danger); }

/* 租户概览表 */
.tenant-table { width: 100%; }
.tt-name { font-weight: 600; color: var(--br-text); font-size: 13px; }
.tt-code { font-size: 12px; color: var(--br-muted); }

/* 最近平台操作 */
.log-list { max-height: 260px; overflow-y: auto; min-height: 120px; }
.log-row { padding: 6px var(--br-space-1); border-bottom: 1px dashed var(--br-border); font-size: 12px; }
.log-row:last-child { border-bottom: none; }
.log-main { display: flex; align-items: center; gap: 6px; }
.log-operator { font-weight: 600; color: var(--br-text); }
.log-action { font-family: var(--el-font-family, monospace); }
.log-tenant { color: var(--br-muted); }
.log-detail { color: var(--br-muted); margin-top: 2px; }
.log-time { color: var(--br-muted); margin-top: 2px; opacity: .8; }

/* 趋势图 */
.chart-wrap { min-height: 196px; }
.trend-chart { height: 196px; }
.chart-empty { height: 196px; margin: 0; display: flex; align-items: center; justify-content: center; }
.chart-empty :deep(.el-empty__description) { font-size: 13px; color: var(--br-muted); }

@media (prefers-reduced-motion: reduce) {
  .kpi-card { transition: none; }
  .kpi-card:hover { transform: none; }
}
</style>
