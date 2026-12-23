<template>
  <div class="insights-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">数据复盘</h1>
        <p class="page-desc">把投递过程里发生的事摊开看：在哪一环流失、最近有没有推进、哪些要求总是卡住你。</p>
      </div>
      <div class="page-actions">
        <button class="btn btn-ghost" :disabled="loading" @click="load"><RefreshCw :size="14" />刷新</button>
        <router-link to="/applications" class="btn btn-primary"><Layers :size="15" />回顾投递看板</router-link>
      </div>
    </div>

    <div v-if="error && !loading" class="empty">
      <div class="empty-title">复盘数据加载失败</div>
      <div class="empty-desc">{{ error }}</div>
      <button class="btn btn-ghost" @click="load">重新加载</button>
    </div>

    <div v-else-if="loading" class="panel panel-pad">
      <div class="skeleton sk-line w40"></div>
      <div class="skeleton sk-line w80 mt-16"></div>
      <div class="skeleton sk-line w60"></div>
      <div class="skeleton sk-line w80"></div>
    </div>

    <template v-else-if="data">
      <div class="ledger">
        <div class="ledger-item">
          <span class="ledger-label">岗位记录</span>
          <div class="ledger-value mono">{{ data.totals.jobs ?? 0 }}</div>
          <span class="ledger-sub">已录入的 JD 数量</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">简历版本</span>
          <div class="ledger-value mono">{{ data.totals.resumes ?? 0 }}</div>
          <span class="ledger-sub">含历史版本</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">匹配分析</span>
          <div class="ledger-value mono">{{ data.totals.analyses ?? 0 }}</div>
          <span class="ledger-sub">成功完成的次数</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">面试场次</span>
          <div class="ledger-value mono">{{ data.totals.interviews ?? 0 }}</div>
          <span class="ledger-sub">已安排的面试</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">Offer</span>
          <div class="ledger-value mono">{{ data.totals.offers ?? 0 }}</div>
          <span class="ledger-sub">当前处于 Offer 阶段</span>
        </div>
      </div>

      <div class="grid-2 mt-20">
        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">推进漏斗 <span class="panel-sub">曾到达每个阶段的投递数</span></h2>
          </div>
          <div ref="funnelEl" class="chart chart-tall"></div>
        </section>

        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">近 14 天动态 <span class="panel-sub">阶段变更次数</span></h2>
          </div>
          <div ref="trendEl" class="chart chart-tall"></div>
        </section>
      </div>

      <div class="grid-2 mt-20">
        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">技能缺口 Top <span class="panel-sub">最新分析中标记为缺口的要求</span></h2>
          </div>
          <div v-if="data.topGaps?.length" ref="gapsEl" class="chart"></div>
          <div v-else class="empty chart-empty">
            <div class="empty-title">暂时没有识别到缺口</div>
            <div class="empty-desc">完成几份岗位的匹配分析后，这里会按出现次数汇总那些反复卡住你的要求。</div>
          </div>
        </section>

        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">匹配分分布 <span class="panel-sub">每个岗位最新一次成功分析</span></h2>
          </div>
          <div v-if="data.totals.analyses > 0" ref="bucketEl" class="chart"></div>
          <div v-else class="empty chart-empty">
            <div class="empty-title">还没有匹配分析</div>
            <div class="empty-desc">到岗位库打开任意岗位，选择一份简历发起匹配分析，这里就会出现分数分布。</div>
          </div>
        </section>
      </div>

      <div class="grid-2 mt-20">
        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">当前阶段分布 <span class="panel-sub">每条投递此刻所在的位置</span></h2>
          </div>
          <div class="stage-list">
            <div v-for="(s, idx) in data.currentStages" :key="s.stage" class="stage-row">
              <span class="stage-label">{{ s.label }}</span>
              <div class="stage-track">
                <div class="stage-fill" :class="'stage-fill-' + idx" :style="{ width: stageWidth(s.count) + '%' }"></div>
              </div>
              <span class="stage-count mono">{{ s.count }}</span>
            </div>
          </div>
        </section>

        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">怎么看这些数字</h2>
          </div>
          <ul class="notes">
            <li><strong>漏斗按“曾经到达”统计。</strong>一条投递即使后来被淘汰，也仍然计入它走过的阶段，所以能看出是哪一环流失最多。</li>
            <li><strong>趋势只统计阶段变更。</strong>修改备注、设置下一步时间不会让折线升高，它反映的是真实推进的节奏。</li>
            <li><strong>缺口与分数只看每个岗位的最新分析。</strong>反复重跑同一岗位时，旧结果不会把数字撑大。</li>
            <li><strong>分数是后端确定性计算的。</strong>硬性要求占 70%，加分项占 30%，AI 只负责判断与给证据，不直接给分。</li>
          </ul>
        </section>
      </div>
    </template>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, GraphicComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([BarChart, LineChart, GridComponent, TooltipComponent, GraphicComponent, CanvasRenderer])
import { RefreshCw, Layers } from 'lucide-vue-next'
import { dashboardApi } from '../api'

const data = ref(null)
const loading = ref(true)
const error = ref('')

const funnelEl = ref(null)
const trendEl = ref(null)
const gapsEl = ref(null)
const bucketEl = ref(null)

let charts = []

const FONT = '"Noto Sans SC", "PingFang SC", "Microsoft YaHei", sans-serif'
const AXIS_LABEL = { color: '#7B8279', fontSize: 11, fontFamily: FONT }
const SPLIT_LINE = { lineStyle: { color: '#E9E2D5', type: 'dashed' } }
const TOOLTIP = {
  backgroundColor: '#FFFDF8',
  borderColor: '#DCD4C5',
  borderWidth: 1,
  textStyle: { color: '#1E2522', fontSize: 12, fontFamily: FONT },
  extraCssText: 'box-shadow: 0 4px 14px rgba(30,37,34,.08); border-radius: 8px;'
}

function stageWidth(count) {
  const rows = data.value?.currentStages || []
  const max = Math.max(1, ...rows.map((r) => Number(r.count) || 0))
  const n = Number(count) || 0
  return n > 0 ? Math.max(5, Math.round((n / max) * 100)) : 0
}

function funnelOption(funnel) {
  const rows = funnel || []
  const max = Math.max(1, ...rows.map((r) => Number(r.count) || 0))
  const colors = ['#B4C8BD', '#92B1A3', '#6D9888', '#467D6B', '#C0743A']
  return {
    grid: { left: 6, right: 86, top: 6, bottom: 6, containLabel: true },
    tooltip: {
      ...TOOLTIP,
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(36, 92, 75, .05)' } },
      formatter: (params) => {
        const p = params[0]
        return `${p.name}<br/>曾到达 <strong>${p.value}</strong> 条投递 · 占起始 ${p.data.rate}%`
      }
    },
    xAxis: { type: 'value', show: false, max: max * 1.01 },
    yAxis: {
      type: 'category',
      inverse: true,
      data: rows.map((r) => r.label),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { ...AXIS_LABEL, color: '#3B453F', fontSize: 12.5 }
    },
    series: [
      {
        type: 'bar',
        barWidth: 20,
        data: rows.map((r, i) => ({
          value: Number(r.count) || 0,
          rate: r.rate ?? 0,
          itemStyle: { color: colors[i] || '#467D6B', borderRadius: [0, 3, 3, 0] }
        })),
        label: {
          show: true,
          position: 'right',
          formatter: (p) => `{c|${p.value}}  {r|${p.data.rate}%}`,
          rich: {
            c: { fontFamily: 'Consolas, monospace', fontSize: 12.5, fontWeight: 600, color: '#1E2522' },
            r: { fontFamily: 'Consolas, monospace', fontSize: 11, color: '#7B8279' }
          }
        }
      }
    ]
  }
}

function trendOption(trend) {
  const labels = trend?.labels || []
  const values = trend?.values || []
  const total = values.reduce((a, b) => a + (Number(b) || 0), 0)
  return {
    grid: { left: 4, right: 14, top: 14, bottom: 4, containLabel: true },
    tooltip: {
      ...TOOLTIP,
      trigger: 'axis',
      axisPointer: { type: 'line', lineStyle: { color: '#C9BFAB', type: 'dashed' } },
      formatter: (params) => {
        const p = params[0]
        return `${p.name}<br/>阶段变更 <strong>${p.value}</strong> 次`
      }
    },
    xAxis: {
      type: 'category',
      data: labels,
      boundaryGap: false,
      axisLine: { lineStyle: { color: '#DCD4C5' } },
      axisTick: { show: false },
      axisLabel: { ...AXIS_LABEL, interval: labels.length > 10 ? 1 : 0 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: SPLIT_LINE,
      axisLabel: AXIS_LABEL
    },
    series: [
      {
        type: 'line',
        data: values.map((v) => Number(v) || 0),
        smooth: false,
        symbol: 'circle',
        symbolSize: 5,
        showSymbol: true,
        lineStyle: { color: '#245C4B', width: 2 },
        itemStyle: { color: '#245C4B', borderColor: '#FFFDF8', borderWidth: 1 },
        areaStyle: { color: 'rgba(36, 92, 75, 0.09)' }
      }
    ],
    graphic: total === 0
      ? [{
          type: 'text',
          left: 'center',
          top: 'middle',
          style: { text: '最近 14 天还没有阶段变更', fill: '#9A9D93', fontSize: 12, fontFamily: FONT }
        }]
      : []
  }
}

function gapsOption(gaps) {
  return {
    grid: { left: 4, right: 36, top: 4, bottom: 4, containLabel: true },
    tooltip: {
      ...TOOLTIP,
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(192, 116, 58, .06)' } },
      formatter: (params) => {
        const p = params[0]
        const label = (p.data && typeof p.data === 'object' && p.data.detail) || p.name
        return `${label}<br/>在 <strong>${p.value}</strong> 个岗位的最新分析中被标记为缺口`
      }
    },
    xAxis: { type: 'value', minInterval: 1, splitLine: SPLIT_LINE, axisLabel: AXIS_LABEL },
    yAxis: {
      type: 'category',
      inverse: true,
      data: gaps.map((g) => g.name),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { ...AXIS_LABEL, color: '#3B453F', fontSize: 12, width: 118, overflow: 'truncate' }
    },
    series: [
      {
        type: 'bar',
        barWidth: 14,
        data: gaps.map((g) => ({ value: Number(g.count) || 0, detail: g.detail || g.name })),
        itemStyle: { color: '#C0743A', borderRadius: [0, 3, 3, 0] },
        label: { show: true, position: 'right', color: '#7B8279', fontSize: 11, fontFamily: FONT }
      }
    ]
  }
}

function bucketOption(buckets) {
  const rows = buckets || []
  return {
    grid: { left: 4, right: 14, top: 24, bottom: 4, containLabel: true },
    tooltip: {
      ...TOOLTIP,
      trigger: 'axis',
      axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(36, 92, 75, .05)' } },
      formatter: (params) => {
        const p = params[0]
        return `匹配分 ${p.name}<br/><strong>${p.value}</strong> 个岗位`
      }
    },
    xAxis: {
      type: 'category',
      data: rows.map((r) => r.label),
      axisLine: { lineStyle: { color: '#DCD4C5' } },
      axisTick: { show: false },
      axisLabel: { ...AXIS_LABEL }
    },
    yAxis: { type: 'value', minInterval: 1, splitLine: SPLIT_LINE, axisLabel: AXIS_LABEL },
    series: [
      {
        type: 'bar',
        barWidth: '44%',
        data: rows.map((r, i) => ({
          value: Number(r.count) || 0,
          itemStyle: { color: i >= 3 ? '#245C4B' : i === 2 ? '#6D9888' : '#C6CEC6', borderRadius: [3, 3, 0, 0] }
        })),
        label: { show: true, position: 'top', color: '#3B453F', fontSize: 11, fontFamily: FONT }
      }
    ]
  }
}

function disposeCharts() {
  charts.forEach((c) => c.dispose())
  charts = []
}

function initChart(el, option) {
  if (!el) return
  const c = echarts.init(el)
  c.setOption(option)
  charts.push(c)
}

function renderCharts() {
  disposeCharts()
  const d = data.value
  if (!d) return
  initChart(funnelEl.value, funnelOption(d.funnel))
  initChart(trendEl.value, trendOption(d.trend))
  if (d.topGaps?.length) initChart(gapsEl.value, gapsOption(d.topGaps))
  if ((d.totals?.analyses ?? 0) > 0) initChart(bucketEl.value, bucketOption(d.scoreBuckets))
}

function onResize() {
  charts.forEach((c) => c.resize())
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await dashboardApi.insights()
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
  if (data.value && !error.value) {
    await nextTick()
    renderCharts()
  }
}

onMounted(() => {
  window.addEventListener('resize', onResize)
  load()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  disposeCharts()
})
</script>

<style scoped>
.ledger { display: grid; grid-template-columns: repeat(5, 1fr); background: var(--card); border: 1px solid var(--line-2); border-radius: var(--radius); }
.ledger-item { padding: 18px 22px 16px; border-left: 1px solid var(--line-2); display: flex; flex-direction: column; gap: 2px; }
.ledger-item:first-child { border-left: none; }
.ledger-label { font-size: 12px; color: var(--muted); letter-spacing: .04em; }
.ledger-value { font-family: var(--serif); font-size: 34px; line-height: 1.25; color: var(--ink); font-weight: 600; }
.ledger-sub { font-size: 11.5px; color: var(--faint); }

.grid-2 { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 18px; align-items: stretch; }
.chart { width: 100%; height: 280px; }
.chart-tall { height: 292px; }
.chart-empty { height: 280px; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 20px; }

.stage-list { display: flex; flex-direction: column; gap: 14px; padding: 8px 0 4px; }
.stage-row { display: flex; align-items: center; gap: 10px; }
.stage-label { width: 54px; flex-shrink: 0; font-size: 12.5px; color: var(--ink-2); }
.stage-track { flex: 1; height: 10px; background: #EFE9DC; border-radius: 2px; overflow: hidden; }
.stage-fill { height: 100%; border-radius: 2px; background: var(--pine); transition: width .5s ease; }
.stage-fill-0 { background: #B9CBC1; }
.stage-fill-1 { background: #8EADA0; }
.stage-fill-2 { background: #5F8B7B; }
.stage-fill-3 { background: #3C6E5E; }
.stage-fill-4 { background: #C0743A; }
.stage-count { width: 26px; text-align: right; font-family: var(--mono); font-size: 12.5px; color: var(--ink-2); }

.notes { list-style: none; margin: 0; padding: 2px 0 0; display: flex; flex-direction: column; gap: 11px; }
.notes li { position: relative; padding-left: 16px; font-size: 12.5px; color: var(--ink-2); line-height: 1.75; }
.notes li::before { content: ''; position: absolute; left: 2px; top: 9px; width: 5px; height: 5px; border-radius: 50%; background: #B7A98F; }
.notes strong { color: var(--ink); font-weight: 600; }

@media (max-width: 1080px) {
  .grid-2 { grid-template-columns: 1fr; }
  .ledger { grid-template-columns: repeat(3, 1fr); }
  .ledger-item { border-left: none; border-top: 1px solid var(--line-2); }
  .ledger-item:nth-child(-n+3) { border-top: none; }
  .ledger-item:nth-child(3n+2), .ledger-item:nth-child(3n) { border-left: 1px solid var(--line-2); }
}
@media (max-width: 640px) {
  .ledger { grid-template-columns: repeat(2, 1fr); }
  .ledger-item { border-left: none !important; border-top: 1px solid var(--line-2); padding: 14px 16px; }
  .ledger-item:nth-child(1), .ledger-item:nth-child(2) { border-top: none; }
  .ledger-item:nth-child(even) { border-left: 1px solid var(--line-2) !important; }
  .ledger-value { font-size: 29px; }
  .chart, .chart-tall, .chart-empty { height: 250px; }
}
</style>
