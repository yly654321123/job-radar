<template>
  <div class="workbench">
    <div class="page-head">
      <div>
        <h1 class="page-title">工作台</h1>
        <p class="page-desc">{{ greeting }}，{{ auth.displayName }}。先处理下面几件最值得做的事。</p>
      </div>
      <div class="page-actions">
        <button class="btn btn-ghost" :disabled="loading" @click="load"><RefreshCw :size="14" />刷新</button>
        <router-link to="/jobs?new=1" class="btn btn-primary"><Plus :size="15" />新增岗位</router-link>
      </div>
    </div>

    <div v-if="error && !loading" class="empty">
      <div class="empty-title">工作台数据加载失败</div>
      <div class="empty-desc">{{ error }}</div>
      <button class="btn btn-ghost" @click="load">重新加载</button>
    </div>

    <template v-else>
      <div class="ledger">
        <div class="ledger-item">
          <span class="ledger-label">进行中投递</span>
          <div class="ledger-value mono">{{ loading ? '—' : data.stats.activeApplications }}</div>
          <span class="ledger-sub">待投递至 Offer 阶段</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">待跟进</span>
          <div class="ledger-value mono">{{ loading ? '—' : data.followUps.length }}</div>
          <span class="ledger-sub">已设置下一步的投递</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">即将面试</span>
          <div class="ledger-value mono">{{ loading ? '—' : data.upcomingInterviews.length }}</div>
          <span class="ledger-sub">待参加的面试安排</span>
        </div>
        <div class="ledger-item">
          <span class="ledger-label">本周已投递</span>
          <div class="ledger-value mono">{{ loading ? '—' : data.stats.weeklyApplied }}</div>
          <span class="ledger-sub">本周记录为已投递</span>
        </div>
      </div>

      <div v-if="loading" class="grid-main mt-20">
        <div class="panel panel-pad">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w80 mt-16"></div>
          <div class="skeleton sk-line w60"></div>
          <div class="skeleton sk-line w80"></div>
        </div>
        <div class="panel panel-pad">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w80 mt-16"></div>
          <div class="skeleton sk-line w60"></div>
        </div>
      </div>

      <template v-else>
        <div class="grid-main mt-20">
          <section class="panel panel-pad">
            <div class="panel-head">
              <h2 class="panel-title">待跟进 <span class="panel-sub">按下一步时间排序</span></h2>
              <router-link to="/applications" class="panel-link">打开投递看板<ChevronRight :size="14" /></router-link>
            </div>
            <div v-if="!data.followUps.length" class="empty">
              <div class="empty-title">暂时没有待跟进的投递</div>
              <div class="empty-desc">给进行中的投递设置一个“下一步”日期和备注，这里就会提醒你按时推进。</div>
              <router-link to="/applications" class="btn btn-ghost">前往投递看板</router-link>
            </div>
            <div v-else class="follow-list">
              <button v-for="f in data.followUps" :key="f.applicationId" class="follow-row" @click="goBoard(f.applicationId)">
                <span class="date-block" :class="{ overdue: f.overdue }">
                  <strong class="mono">{{ dayParts(f.nextActionAt).day }}</strong>
                  <small>{{ dayParts(f.nextActionAt).month }} · {{ dayParts(f.nextActionAt).weekday }}</small>
                </span>
                <span class="follow-body">
                  <strong>{{ f.company || '未填写公司' }} · {{ f.jobTitle || '未命名岗位' }}</strong>
                  <small>{{ f.nextActionNote || '未填写下一步备注' }}</small>
                </span>
                <span class="follow-side">
                  <span class="tag" :class="stageTone(f.stage)">{{ stageLabel(f.stage) }}</span>
                  <small :class="f.overdue ? 'overdue-text' : 'muted'">{{ relativeDay(f.nextActionAt) }} {{ fmtTime(f.nextActionAt) }}</small>
                </span>
              </button>
            </div>
          </section>

          <section class="panel panel-pad">
            <div class="panel-head">
              <h2 class="panel-title">即将面试</h2>
              <router-link to="/interviews" class="panel-link">全部日程<ChevronRight :size="14" /></router-link>
            </div>
            <div v-if="!data.upcomingInterviews.length" class="empty">
              <div class="empty-title">暂无面试安排</div>
              <div class="empty-desc">收到面试邀请后，在投递看板的记录里添加面试时间，这里会提前提醒你。</div>
            </div>
            <div v-else class="interview-list">
              <router-link v-for="it in data.upcomingInterviews" :key="it.id" to="/interviews" class="interview-row">
                <span class="date-block">
                  <strong class="mono">{{ dayParts(it.interviewTime).day }}</strong>
                  <small>{{ dayParts(it.interviewTime).month }} · {{ dayParts(it.interviewTime).weekday }}</small>
                </span>
                <span class="follow-body">
                  <strong>{{ it.company }} · {{ it.jobTitle }}</strong>
                  <small>{{ it.format }} · 第 {{ it.roundNo }} 轮 · {{ relativeDay(it.interviewTime) }} {{ fmtTime(it.interviewTime) }}</small>
                </span>
                <ChevronRight :size="15" class="muted" />
              </router-link>
            </div>
            <div v-if="data.upcomingInterviews.length" class="interview-note">
              <span class="muted">最近一场：</span>{{ data.upcomingInterviews[0].company }} {{ relativeDay(data.upcomingInterviews[0].interviewTime) }} {{ fmtTime(data.upcomingInterviews[0].interviewTime) }}
            </div>
          </section>
        </div>

        <div class="grid-bottom mt-20">
          <section class="panel panel-pad">
            <div class="panel-head">
              <h2 class="panel-title">优先投递建议 <span class="panel-sub">待投递中匹配分 ≥ 70 的岗位</span></h2>
              <router-link to="/jobs" class="panel-link">全部岗位<ChevronRight :size="14" /></router-link>
            </div>
            <div v-if="!data.highMatch.length" class="empty">
              <div class="empty-title">还没有高匹配的待投岗位</div>
              <div class="empty-desc">到岗位库录入 JD 并完成一次匹配分析，匹配度较高的待投岗位会汇总在这里。</div>
              <router-link to="/jobs?new=1" class="btn btn-ghost">新增岗位</router-link>
            </div>
            <div v-else class="match-list">
              <div v-for="m in data.highMatch" :key="m.jobId" class="match-row">
                <div class="match-score">
                  <strong class="mono" :class="scoreTone(m.totalScore)">{{ fmtScore(m.totalScore) }}</strong>
                  <small>匹配分</small>
                </div>
                <div class="match-info">
                  <strong>{{ m.company || '未填写公司' }} · {{ m.jobTitle || '未命名岗位' }}</strong>
                  <small>{{ m.city || '城市未填' }} · {{ engineLabel(m.engine) }}</small>
                </div>
                <router-link :to="`/jobs/${m.jobId}?tab=analysis`" class="btn btn-ghost btn-sm">查看报告</router-link>
              </div>
            </div>
          </section>

          <section class="panel panel-pad">
            <div class="panel-head">
              <h2 class="panel-title">推进漏斗</h2>
              <span class="panel-sub">按投递事件统计</span>
            </div>
            <div class="funnel">
              <div v-for="(f, idx) in data.stats.funnel" :key="f.stage" class="funnel-row">
                <span class="funnel-label">{{ f.label }}</span>
                <div class="funnel-track">
                  <div class="funnel-fill" :style="{ width: funnelWidth(f.count) + '%' }" :class="'funnel-fill-' + idx"></div>
                </div>
                <span class="funnel-count mono">{{ f.count }}</span>
              </div>
            </div>
            <p class="funnel-note">统计口径：曾经到达该阶段的投递数量（含后续被淘汰的投递）；演示账号的初始记录为系统预置样例。</p>
          </section>
        </div>
      </template>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { RefreshCw, Plus, ChevronRight } from 'lucide-vue-next'
import { dashboardApi } from '../api'
import { useAuthStore } from '../stores/auth'
import {
  stageLabel, stageTone, dayParts, relativeDay, fmtTime, scoreTone, engineLabel
} from '../utils/format'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(true)
const error = ref('')
const data = ref({
  stats: { activeApplications: 0, offers: 0, upcomingInterviews: 0, weeklyApplied: 0, funnel: [] },
  upcomingInterviews: [],
  followUps: [],
  highMatch: []
})

const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '夜深了'
  if (h < 11) return '上午好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})

function fmtScore(s) {
  if (s == null) return '—'
  return Number(s).toFixed(1)
}

function funnelWidth(count) {
  const rows = data.value?.stats?.funnel || []
  const max = Math.max(1, ...rows.map((r) => Number(r.count) || 0))
  return Math.max(count > 0 ? 6 : 0, Math.round((Number(count) / max) * 100))
}

function goBoard(appId) {
  router.push({ path: '/applications', query: { open: appId } })
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await dashboardApi.workbench()
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.ledger {
  display: grid; grid-template-columns: repeat(4, 1fr);
  background: var(--card); border: 1px solid var(--line-2); border-radius: var(--radius);
}
.ledger-item { padding: 18px 24px 16px; border-left: 1px solid var(--line-2); display: flex; flex-direction: column; gap: 2px; }
.ledger-item:first-child { border-left: none; }
.ledger-label { font-size: 12px; color: var(--muted); letter-spacing: .04em; }
.ledger-value { font-family: var(--serif); font-size: 36px; line-height: 1.25; color: var(--ink); font-weight: 600; }
.ledger-sub { font-size: 11.5px; color: var(--faint); }

.grid-main { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr); gap: 18px; align-items: start; }
.grid-bottom { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr); gap: 18px; align-items: start; }

.follow-list, .interview-list, .match-list { display: flex; flex-direction: column; }
.follow-row, .interview-row {
  display: flex; align-items: center; gap: 14px; width: 100%;
  padding: 12px 4px; background: none; border: none; border-top: 1px solid var(--line-2);
  text-align: left; font-family: inherit; color: inherit; cursor: pointer; text-decoration: none;
}
.follow-row:first-child, .interview-row:first-child { border-top: none; }
.follow-row:hover, .interview-row:hover { background: #FAF6EE; }
.follow-row { border-radius: 6px; }
.date-block {
  flex-shrink: 0; width: 68px; padding: 6px 0; border-right: 1px solid var(--line-2);
  display: flex; flex-direction: column; align-items: flex-start; gap: 1px;
}
.date-block strong { font-family: var(--serif); font-size: 23px; line-height: 1.15; color: var(--ink); font-weight: 600; }
.date-block small { font-size: 10.5px; color: var(--muted); white-space: nowrap; }
.date-block.overdue strong, .date-block.overdue small { color: var(--red); }
.follow-body { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.follow-body strong { font-size: 13.5px; font-weight: 500; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.follow-body small { font-size: 12.5px; color: var(--muted); line-height: 1.55; overflow: hidden; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.follow-side { flex-shrink: 0; display: flex; flex-direction: column; align-items: flex-end; gap: 5px; }
.overdue-text { color: var(--red); font-size: 11.5px; }
.follow-side small { font-size: 11.5px; }
.interview-note { margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--line-2); font-size: 12px; color: var(--ink-2); }

.match-row { display: flex; align-items: center; gap: 14px; padding: 11px 2px; border-top: 1px solid var(--line-2); }
.match-row:first-child { border-top: none; }
.match-score { width: 64px; flex-shrink: 0; display: flex; flex-direction: column; align-items: flex-start; }
.match-score strong { font-family: var(--serif); font-size: 23px; line-height: 1.2; font-weight: 600; }
.match-score small { font-size: 10.5px; color: var(--faint); margin-top: 1px; }
.match-info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.match-info strong { font-size: 13.5px; font-weight: 500; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.match-info small { font-size: 12px; color: var(--muted); }

.funnel { display: flex; flex-direction: column; gap: 13px; padding-top: 4px; }
.funnel-row { display: flex; align-items: center; gap: 10px; }
.funnel-label { width: 50px; font-size: 12.5px; color: var(--ink-2); flex-shrink: 0; }
.funnel-track { flex: 1; height: 10px; background: #EFE9DC; border-radius: 2px; overflow: hidden; }
.funnel-fill { height: 100%; border-radius: 2px; background: var(--pine); transition: width .5s ease; }
.funnel-fill-0 { background: #B9CBC1; }
.funnel-fill-1 { background: #8EADA0; }
.funnel-fill-2 { background: #5F8B7B; }
.funnel-fill-3 { background: #3C6E5E; }
.funnel-fill-4 { background: #C0743A; }
.funnel-count { width: 22px; text-align: right; font-family: var(--mono); font-size: 12.5px; color: var(--ink-2); }
.funnel-note { margin-top: 15px; padding-top: 12px; border-top: 1px dashed var(--line-2); font-size: 11.5px; color: var(--faint); line-height: 1.7; }

@media (max-width: 1080px) {
  .grid-main, .grid-bottom { grid-template-columns: 1fr; }
}
@media (max-width: 720px) {
  .ledger { grid-template-columns: repeat(2, 1fr); }
  .ledger-item { border-left: none; border-top: 1px solid var(--line-2); }
  .ledger-item:nth-child(1), .ledger-item:nth-child(2) { border-top: none; }
  .ledger-item:nth-child(even) { border-left: 1px solid var(--line-2); }
  .ledger-item { padding: 14px 16px; }
  .ledger-value { font-size: 30px; }
}
</style>
