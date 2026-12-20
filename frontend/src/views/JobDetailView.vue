<template>
  <div class="job-detail">
    <button class="back-link" @click="router.push('/jobs')"><ArrowLeft :size="15" />返回岗位库</button>

    <div v-if="loading" class="panel panel-pad">
      <div class="skeleton sk-line w40"></div>
      <div class="skeleton sk-line w60" style="height: 22px"></div>
      <div class="skeleton sk-line w30"></div>
      <div class="skeleton sk-line w80 mt-20" style="height: 100px"></div>
    </div>

    <div v-else-if="error && !detail" class="empty">
      <div class="empty-title">岗位加载失败</div>
      <div class="empty-desc">{{ error }}</div>
      <button class="btn btn-ghost" @click="initialLoad">重新加载</button>
    </div>

    <template v-else-if="detail">
      <header class="detail-head">
        <div class="dh-main">
          <div class="dh-company">{{ job.company || '未填写公司' }}</div>
          <h1 class="dh-title">{{ job.jobTitle || '未命名岗位' }}</h1>
          <div class="dh-meta">
            <span class="dm-item"><MapPin :size="13" />{{ job.city || '城市未填' }}</span>
            <span class="dm-item">{{ salaryText(job.salaryMin, job.salaryMax) }}</span>
            <a v-if="job.sourceUrl" class="dm-item dm-link" :href="job.sourceUrl" target="_blank" rel="noopener">查看原 JD<ExternalLink :size="12" /></a>
            <span class="tag" :class="stageTone(app?.stage)">{{ stageLabel(app?.stage) }}</span>
            <span v-if="job.parseStatus !== 'PARSED'" class="tag tone-amber">要求待解析</span>
          </div>
        </div>
        <div class="dh-actions">
          <button class="btn btn-ghost btn-sm" @click="openEdit"><Pencil :size="13" />编辑信息</button>
          <button class="btn btn-ghost btn-sm" :disabled="reparsing" @click="reparse">
            <RefreshCw :size="13" />{{ reparsing ? '解析中…' : '重新解析 JD' }}
          </button>
          <button class="btn btn-danger btn-sm" @click="removeJob"><Trash2 :size="13" />删除</button>
        </div>
      </header>

      <nav class="detail-tabs">
        <button
          v-for="t in tabs"
          :key="t.key"
          class="detail-tab"
          :class="{ active: activeTab === t.key }"
          @click="activeTab = t.key"
        >
          {{ t.label }}
          <span v-if="t.key === 'requirements'" class="tab-count mono">{{ detail.requirements.length }}</span>
          <span v-if="t.key === 'analysis' && currentAnalysis?.totalScore != null" class="tab-score mono" :class="scoreTone(currentAnalysis.totalScore)">{{ fmtScore(currentAnalysis.totalScore) }}</span>
        </button>
      </nav>

      <!-- ================= 匹配报告 ================= -->
      <section v-if="activeTab === 'analysis'" class="tab-body">
        <div class="analysis-control panel panel-pad">
          <div class="ac-row">
            <div class="ac-left">
              <span class="control-label">分析使用的简历</span>
              <el-select v-model="selectedResumeId" placeholder="选择一份简历" style="width: 240px" :disabled="analyzing">
                <el-option
                  v-for="r in resumes"
                  :key="r.id"
                  :label="`${r.title} · v${r.versionNo}${r.isDefault ? '（默认）' : ''}`"
                  :value="r.id"
                />
              </el-select>
              <button class="btn btn-primary" :disabled="analyzing || !selectedResumeId" @click="startAnalyze">
                <RefreshCw :size="14" />{{ analyzing ? '提交中…' : hasAnyAnalysis ? '重新匹配分析' : '开始匹配分析' }}
              </button>
              <router-link v-if="!resumes.length" to="/resumes" class="btn btn-ghost">先去添加简历</router-link>
            </div>
            <div v-if="analyses.length > 1" class="ac-history">
              <span class="control-label">历史记录</span>
              <button
                v-for="a in analyses"
                :key="a.id"
                class="history-chip"
                :class="{ active: currentAnalysis?.id === a.id }"
                @click="viewAnalysis(a.id)"
              >
                {{ fmtDateTime(a.createdAt) }} ·
                <template v-if="a.status === 'SUCCESS'"><span class="mono" :class="scoreTone(a.totalScore)">{{ fmtScore(a.totalScore) }} 分</span></template>
                <template v-else>{{ a.status === 'PROCESSING' ? '分析中' : '失败' }}</template>
              </button>
            </div>
          </div>
          <p class="control-hint">相同简历版本、岗位要求与提示词版本会复用已有分析；修改要求或另存新简历后会重新分析。所有历史结果都会保留。</p>
        </div>

        <div v-if="analysisLoading && !currentAnalysis" class="panel panel-pad mt-16">
          <div class="skeleton sk-line w30"></div>
          <div class="skeleton sk-line w80" style="height: 48px"></div>
          <div class="skeleton sk-line w60"></div>
          <div class="skeleton sk-line w80"></div>
        </div>

        <div v-else-if="!currentAnalysis" class="empty mt-16">
          <div class="empty-title">还没有匹配分析</div>
          <div class="empty-desc">选择一份简历后开始分析。系统会把每条岗位要求与简历原文逐条对照，给出匹配证据、缺口建议与后端计算的综合得分。</div>
          <button v-if="selectedResumeId" class="btn btn-primary" :disabled="analyzing" @click="startAnalyze">
            <RefreshCw :size="14" />{{ analyzing ? '提交中…' : '开始匹配分析' }}
          </button>
        </div>

        <div v-else-if="currentAnalysis.status === 'PROCESSING'" class="panel panel-pad processing-box mt-16">
          <span class="spinner"></span>
          <div>
            <div class="processing-title">正在对照岗位要求与简历证据…</div>
            <div class="processing-desc">通常只需几秒；使用 AI 时约 10–30 秒。完成后页面会自动刷新，无需手动操作。</div>
          </div>
        </div>

        <div v-else-if="currentAnalysis.status === 'FAILED'" class="panel panel-pad mt-16">
          <div class="empty-title">这次分析没有完成</div>
          <div class="empty-desc" style="margin: 0 0 12px">{{ currentAnalysis.errorMsg || '分析过程出现异常，请重试。' }}</div>
          <button class="btn btn-primary" :disabled="analyzing" @click="startAnalyze"><RefreshCw :size="14" />重新分析</button>
        </div>

        <div v-else class="report panel mt-16">
          <div class="report-summary">
            <div class="score-block">
              <div class="score-label">综合匹配度</div>
              <div class="score-number">
                <span class="mono" :class="scoreTone(currentAnalysis.totalScore)">{{ fmtScore(currentAnalysis.totalScore) }}</span>
                <small>/ 100</small>
              </div>
              <div class="score-word">{{ scoreLabel(currentAnalysis.totalScore) }}</div>
              <div class="score-meta">
                <span class="tag" :class="currentAnalysis.engine === 'AI' ? 'tone-green' : 'tone-sand'">{{ engineLabel(currentAnalysis.engine) }}</span>
                <span class="muted small">{{ currentAnalysis.resumeTitle }} · {{ fmtDateTime(currentAnalysis.finishedAt || currentAnalysis.createdAt) }}</span>
              </div>
              <p v-if="currentAnalysis.errorMsg" class="inline-note">{{ currentAnalysis.errorMsg }}</p>
              <p v-if="isOldAnalysis" class="inline-note">正在查看历史分析记录，岗位要求或简历可能已更新。</p>
            </div>
            <div class="dim-block">
              <div class="dim-row">
                <div class="dim-head"><span>硬性要求</span><strong class="mono">{{ dim.mustScore != null ? fmtScore(dim.mustScore) + '%' : '—' }}</strong></div>
                <div class="dim-track"><div class="dim-fill fill-must" :style="{ width: pct(dim.mustScore) + '%' }"></div></div>
                <div class="dim-sub">直接匹配 {{ dim.mustMatched ?? 0 }} / {{ dim.mustTotal ?? 0 }} 条，占综合分 70%</div>
              </div>
              <div class="dim-row">
                <div class="dim-head"><span>加分项</span><strong class="mono">{{ dim.niceScore != null ? fmtScore(dim.niceScore) + '%' : '—' }}</strong></div>
                <div class="dim-track"><div class="dim-fill fill-nice" :style="{ width: pct(dim.niceScore) + '%' }"></div></div>
                <div class="dim-sub">共 {{ dim.niceTotal ?? 0 }} 条，占综合分 30%</div>
              </div>
              <div class="dim-mini">
                <div><strong class="mono">{{ dim.gapCount ?? 0 }}</strong><span>缺口项</span></div>
                <div><strong class="mono">{{ dim.mustTotal ?? 0 }}</strong><span>硬性要求</span></div>
                <div><strong class="mono">{{ dim.unverifiedCount ?? 0 }}</strong><span>未计证据项</span></div>
              </div>
            </div>
          </div>
          <div class="report-rule">
            计分规则：硬性要求 70% + 加分项 30%；匹配 = 1、部分匹配 = 0.5、缺口 = 0，按权重归一并由后端计算。每条证据都会回验是否能定位到简历原文，模型不能凭空给“无证据匹配”。
          </div>

          <div class="report-list">
            <div v-for="group in itemGroups" :key="group.key" class="req-group">
              <div class="req-group-head">
                <h3 class="section-title">{{ group.label }}<span class="section-sub">{{ group.items.length }} 条</span></h3>
                <span class="section-sub">{{ group.hint }}</span>
              </div>
              <article
                v-for="(it, idx) in group.items"
                :key="it.id || `${it.requirementId}-${idx}`"
                class="mi"
                :class="matchTone(it.matchLevel)"
              >
                <div class="mi-mark">
                  <Check v-if="it.matchLevel === 'MATCH'" :size="13" :stroke-width="2.4" />
                  <Minus v-else-if="it.matchLevel === 'PARTIAL'" :size="13" :stroke-width="2.4" />
                  <X v-else :size="13" :stroke-width="2.4" />
                </div>
                <div class="mi-body">
                  <div class="mi-top">
                    <span class="mi-status">{{ matchLabel(it.matchLevel) }}</span>
                    <span class="tag tag-ghost">{{ categoryLabel(it.reqCategory) }}</span>
                    <span v-if="it.skillName" class="mi-skill">{{ it.skillName }}</span>
                    <span class="mi-weight mono">权重 {{ Number(it.weight || 0).toFixed(1) }}</span>
                  </div>
                  <div class="mi-content">{{ it.reqContent }}</div>
                  <div v-if="it.evidenceQuote" class="mi-evidence">
                    <span class="ev-label">简历证据</span>
                    <span class="ev-quote">“{{ it.evidenceQuote }}”</span>
                    <span class="ev-verify" :class="it.evidenceVerified ? 'ok' : 'warn'">
                      <Check v-if="it.evidenceVerified" :size="11" />{{ it.evidenceVerified ? '原文已核验' : '未在原文定位' }}
                    </span>
                  </div>
                  <div v-else-if="it.matchLevel !== 'MATCH'" class="mi-evidence empty-ev">
                    <span class="ev-label">简历证据</span>
                    <span class="ev-quote muted">未在简历中找到直接证据</span>
                  </div>
                  <div v-if="it.gapAdvice" class="mi-advice">
                    <span class="adv-label">建议</span>{{ it.gapAdvice }}
                  </div>
                </div>
              </article>
            </div>
          </div>
        </div>
      </section>

      <!-- ================= 岗位要求 ================= -->
      <section v-else-if="activeTab === 'requirements'" class="tab-body">
        <div class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">岗位要求清单 <span class="panel-sub">可人工校正，保存后自动重新分析</span></h2>
            <div class="flex gap-8">
              <button class="btn btn-ghost btn-sm" @click="addReq"><Plus :size="13" />新增一条</button>
              <button class="btn btn-primary btn-sm" :disabled="reqSaving" @click="saveReqs">
                {{ reqSaving ? '保存中…' : '保存并重新分析' }}
              </button>
            </div>
          </div>
          <div class="req-editor">
            <div class="re-head">
              <span>类型</span><span>类别</span><span>技能（可留空）</span><span>要求内容</span><span>权重</span><span></span>
            </div>
            <div v-for="(r, i) in reqEdit" :key="r.key" class="re-row">
              <el-select v-model="r.reqType" size="small">
                <el-option label="硬性" value="MUST" />
                <el-option label="加分" value="NICE" />
              </el-select>
              <el-select v-model="r.category" size="small">
                <el-option v-for="(label, val) in CATEGORY_LABELS" :key="val" :label="label" :value="val" />
              </el-select>
              <el-input v-model.trim="r.skill" size="small" placeholder="如 Java" />
              <el-input v-model="r.content" size="small" placeholder="要求的具体描述" />
              <el-input v-model="r.weight" size="small" type="number" step="0.5" min="0.5" max="5" />
              <button class="icon-btn" title="删除这条要求" @click="removeReq(i)"><Trash2 :size="14" /></button>
            </div>
          </div>
          <div v-if="!reqEdit.length" class="empty mt-12">
            <div class="empty-title">还没有要求</div>
            <div class="empty-desc">点击“新增一条”手动录入，或点击右上角“重新解析 JD”。</div>
          </div>
          <p class="field-hint editor-hint">权重范围 0.5–5.0，留空按硬性 3.0 / 加分 1.5 处理；技能留空时会按内容自动匹配标准技能。保存后旧分析仍保留在历史记录中，可随时对比。</p>
        </div>
      </section>

      <!-- ================= JD 原文 ================= -->
      <section v-else-if="activeTab === 'jd'" class="tab-body">
        <div class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">JD 原文 <span class="panel-sub">{{ job.jdRaw?.length || 0 }} 字 · 录入于 {{ fmtDate(job.createdAt) }}</span></h2>
          </div>
          <pre class="jd-pre">{{ job.jdRaw }}</pre>
        </div>
      </section>

      <!-- ================= 投递记录 ================= -->
      <section v-else-if="activeTab === 'timeline'" class="tab-body">
        <div class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">投递记录 <span class="panel-sub">{{ stageLabel(app?.stage) }}</span></h2>
            <router-link v-if="app" :to="`/applications?open=${app.id}`" class="btn btn-ghost btn-sm">在投递看板中管理</router-link>
          </div>
          <template v-if="app">
            <div class="app-summary">
              <div><span class="muted small">当前阶段</span><div class="mt-8"><span class="tag" :class="stageTone(app.stage)">{{ stageLabel(app.stage) }}</span></div></div>
              <div><span class="muted small">投递时间</span><div class="summary-value">{{ app.appliedAt ? fmtDateTime(app.appliedAt) : '尚未投递' }}</div></div>
              <div><span class="muted small">下一步</span><div class="summary-value">{{ app.nextActionAt ? `${fmtShortDate(app.nextActionAt)} ${fmtTime(app.nextActionAt)} · ${app.nextActionNote || '待跟进'}` : '未设置' }}</div></div>
              <div><span class="muted small">使用简历</span><div class="summary-value">{{ app.resumeTitle || '未绑定简历' }}</div></div>
            </div>
            <div class="timeline mt-20">
              <div v-for="ev in appDetail?.events || []" :key="ev.id" class="tl-item">
                <span class="tl-dot"></span>
                <div class="tl-head">
                  <span class="tl-date mono">{{ fmtDateTime(ev.happenedAt) }}</span>
                  <span class="tl-change">
                    <template v-if="ev.fromStage">{{ stageLabel(ev.fromStage) }} → </template>{{ stageLabel(ev.toStage) }}
                  </span>
                </div>
                <div class="tl-note">{{ ev.note || '状态变更' }}</div>
              </div>
              <div v-if="appDetail && !appDetail.events?.length" class="muted small">暂无流转记录</div>
            </div>
            <template v-if="appDetail?.interviews?.length">
              <h3 class="section-title mt-24">面试安排 <span class="section-sub">{{ appDetail.interviews.length }} 场</span></h3>
              <div class="iv-list mt-12">
                <div v-for="iv in appDetail.interviews" :key="iv.id" class="iv-row">
                  <span class="iv-time mono">{{ fmtDateTime(iv.interviewTime) }}</span>
                  <span>第 {{ iv.roundNo }} 轮 · {{ iv.format }}</span>
                  <span class="tag" :class="iv.result === 'PASSED' ? 'tone-green' : iv.result === 'FAILED' ? 'tone-red' : 'tone-gray'">
                    {{ iv.result === 'PASSED' ? '已通过' : iv.result === 'FAILED' ? '未通过' : '待进行' }}
                  </span>
                  <span class="muted small grow">{{ iv.notes }}</span>
                </div>
              </div>
            </template>
          </template>
          <div v-else class="empty">
            <div class="empty-title">没有关联的投递记录</div>
            <div class="empty-desc">正常情况下每个岗位都会自动生成一条投递记录。</div>
          </div>
        </div>
      </section>

      <!-- ================= 面试准备 ================= -->
      <section v-else-if="activeTab === 'questions'" class="tab-body">
        <QuestionPanel :job-id="jobId" :has-analysis="hasSuccessAnalysis" />
      </section>
    </template>

    <el-dialog v-model="editDialog" title="编辑岗位信息" width="520px">
      <div class="form-grid">
        <label class="field"><span>公司名称</span><el-input v-model.trim="editForm.company" /></label>
        <label class="field"><span>岗位名称</span><el-input v-model.trim="editForm.jobTitle" /></label>
        <label class="field"><span>城市</span><el-input v-model.trim="editForm.city" /></label>
        <div class="field">
          <span>月薪范围（元）</span>
          <div class="salary-inputs">
            <el-input v-model="editForm.salaryMin" type="number" placeholder="最低" />
            <span class="muted">至</span>
            <el-input v-model="editForm.salaryMax" type="number" placeholder="最高" />
          </div>
        </div>
        <label class="field span-2"><span>来源链接</span><el-input v-model.trim="editForm.sourceUrl" placeholder="选填" /></label>
      </div>
      <div class="dialog-actions">
        <button class="btn btn-ghost" @click="editDialog = false">取消</button>
        <button class="btn btn-primary" :disabled="editSaving" @click="saveEdit">{{ editSaving ? '保存中…' : '保存' }}</button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowLeft, MapPin, ExternalLink, Pencil, RefreshCw, Trash2, Check, Minus, X, Plus
} from 'lucide-vue-next'
import QuestionPanel from '../components/QuestionPanel.vue'
import {
  jobApi, analysisApi, resumeApi, applicationApi, showError
} from '../api'
import {
  CATEGORY_LABELS, stageLabel, stageTone, salaryText, scoreTone, scoreLabel, engineLabel,
  matchLabel, matchTone, fmtDate, fmtDateTime, fmtShortDate, fmtTime, parseTime
} from '../utils/format'

const route = useRoute()
const router = useRouter()
const jobId = computed(() => route.params.id)

const loading = ref(true)
const error = ref('')
const detail = ref(null)
const job = computed(() => detail.value?.job || {})
const app = computed(() => detail.value?.application || null)
const analyses = computed(() => detail.value?.analyses || [])
const hasAnyAnalysis = computed(() => analyses.value.length > 0)
const hasSuccessAnalysis = computed(() => analyses.value.some((a) => a.status === 'SUCCESS') || currentAnalysis.value?.status === 'SUCCESS')

const validTabs = ['analysis', 'requirements', 'jd', 'timeline', 'questions']
const activeTab = ref(validTabs.includes(String(route.query.tab)) ? String(route.query.tab) : 'analysis')
const tabs = [
  { key: 'analysis', label: '匹配报告' },
  { key: 'requirements', label: '岗位要求' },
  { key: 'jd', label: 'JD 原文' },
  { key: 'timeline', label: '投递记录' },
  { key: 'questions', label: '面试准备' }
]

const resumes = ref([])
const selectedResumeId = ref(null)
const currentAnalysis = ref(null)
const analysisLoading = ref(false)
const analyzing = ref(false)
const reparsing = ref(false)
const reqSaving = ref(false)
const reqEdit = ref([])
let pollTimer = null

const appDetail = ref(null)

const editDialog = ref(false)
const editSaving = ref(false)
const editForm = reactive({ company: '', jobTitle: '', city: '', salaryMin: '', salaryMax: '', sourceUrl: '' })

const dim = computed(() => currentAnalysis.value?.dimension || {})
const isOldAnalysis = computed(() => currentAnalysis.value && analyses.value.length && currentAnalysis.value.id !== analyses.value[0].id)
const itemGroups = computed(() => {
  const items = currentAnalysis.value?.items || []
  return [
    { key: 'MUST', label: '硬性要求', hint: '决定能否进入下一轮', items: items.filter((i) => i.reqType === 'MUST') },
    { key: 'NICE', label: '加分项', hint: '拉开差距的部分', items: items.filter((i) => i.reqType !== 'MUST') }
  ].filter((g) => g.items.length)
})

function fmtScore(s) {
  return s == null ? '—' : Number(s).toFixed(1)
}
function pct(v) {
  if (v == null) return 0
  return Math.max(0, Math.min(100, Number(v)))
}
function categoryLabel(c) {
  return CATEGORY_LABELS[c] || '其他'
}
function uid() {
  return `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

function syncReqEdit() {
  reqEdit.value = (detail.value?.requirements || []).map((r) => ({
    key: r.id || uid(),
    reqType: r.reqType || 'MUST',
    category: r.category || 'OTHER',
    skill: r.skillName || '',
    content: r.content || '',
    weight: r.weight != null ? Number(r.weight) : 3
  }))
}

async function fetchResumes() {
  try {
    resumes.value = await resumeApi.list()
    if (!selectedResumeId.value) {
      const def = resumes.value.find((r) => r.isDefault) || resumes.value[0]
      if (def) selectedResumeId.value = def.id
    }
  } catch (e) {
    resumes.value = []
  }
}

async function initialLoad() {
  loading.value = true
  error.value = ''
  try {
    const [data] = await Promise.all([jobApi.detail(jobId.value), fetchResumes()])
    detail.value = data
    if (data.application?.resumeId && resumes.value.some((r) => r.id === data.application.resumeId)) {
      selectedResumeId.value = data.application.resumeId
    }
    syncReqEdit()
    if (data.analyses?.length) {
      await viewAnalysis(data.analyses[0].id)
    }
    if (activeTab.value === 'timeline' && data.application?.id) ensureAppDetail()
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

async function refreshDetailQuiet() {
  try {
    const data = await jobApi.detail(jobId.value)
    detail.value = data
  } catch (e) {
    // 静默刷新失败不影响当前报告展示
  }
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function startPolling(id) {
  stopPolling()
  let ticks = 0
  pollTimer = setInterval(async () => {
    ticks++
    if (ticks > 80) {
      stopPolling()
      return
    }
    try {
      const a = await analysisApi.get(id)
      if (a.status !== 'PROCESSING') {
        currentAnalysis.value = a
        stopPolling()
        refreshDetailQuiet()
      }
    } catch (e) {
      // 忽略偶发网络抖动，继续轮询
    }
  }, 1500)
}

async function viewAnalysis(id) {
  stopPolling()
  analysisLoading.value = true
  try {
    const a = await analysisApi.get(id)
    currentAnalysis.value = a
    if (a.status === 'PROCESSING') startPolling(id)
  } catch (e) {
    showError(e)
  } finally {
    analysisLoading.value = false
  }
}

async function startAnalyze() {
  if (!selectedResumeId.value) {
    ElMessage.warning('请先选择一份简历')
    return
  }
  analyzing.value = true
  try {
    const res = await jobApi.analyze(jobId.value, selectedResumeId.value)
    ElMessage.success(res.cached ? '条件未变化，已复用已有分析结果' : '已开始匹配分析')
    await refreshDetailQuiet()
    await viewAnalysis(res.analysisId)
  } catch (e) {
    showError(e)
  } finally {
    analyzing.value = false
  }
}

function addReq() {
  reqEdit.value.push({ key: uid(), reqType: 'MUST', category: 'OTHER', skill: '', content: '', weight: 3 })
}
function removeReq(i) {
  reqEdit.value.splice(i, 1)
}

async function saveReqs() {
  const rows = reqEdit.value
    .filter((r) => r.content && r.content.trim())
    .map((r) => ({
      reqType: r.reqType,
      category: r.category,
      skill: r.skill || '',
      content: r.content.trim(),
      weight: r.weight === '' || r.weight == null ? null : Number(r.weight)
    }))
  if (!rows.length) {
    ElMessage.warning('至少保留一条有效的岗位要求')
    return
  }
  for (const r of rows) {
    if (r.weight != null && (isNaN(r.weight) || r.weight < 0.5 || r.weight > 5)) {
      ElMessage.warning('权重需在 0.5 到 5.0 之间')
      return
    }
  }
  reqSaving.value = true
  try {
    detail.value = await jobApi.saveRequirements(jobId.value, rows)
    syncReqEdit()
    ElMessage.success('要求已保存，正在重新匹配分析')
    activeTab.value = 'analysis'
    await startAnalyze()
  } catch (e) {
    showError(e)
  } finally {
    reqSaving.value = false
  }
}

async function reparse() {
  try {
    await ElMessageBox.confirm(
      '将按 JD 原文重新提取要求，覆盖当前要求清单并重新分析；历史分析仍会保留。确定继续吗？',
      '重新解析 JD',
      { type: 'warning', confirmButtonText: '重新解析', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  reparsing.value = true
  try {
    detail.value = await jobApi.reparse(jobId.value)
    syncReqEdit()
    ElMessage.success(`已重新解析出 ${detail.value.requirements.length} 条要求`)
    activeTab.value = 'analysis'
    await startAnalyze()
  } catch (e) {
    showError(e)
  } finally {
    reparsing.value = false
  }
}

function openEdit() {
  Object.assign(editForm, {
    company: job.value.company || '',
    jobTitle: job.value.jobTitle || '',
    city: job.value.city || '',
    salaryMin: job.value.salaryMin ?? '',
    salaryMax: job.value.salaryMax ?? '',
    sourceUrl: job.value.sourceUrl || ''
  })
  editDialog.value = true
}

async function saveEdit() {
  const min = editForm.salaryMin === '' ? null : Number(editForm.salaryMin)
  const max = editForm.salaryMax === '' ? null : Number(editForm.salaryMax)
  if (min != null && max != null && min > max) {
    ElMessage.warning('薪资下限不能高于上限')
    return
  }
  editSaving.value = true
  try {
    detail.value = await jobApi.update(jobId.value, {
      company: editForm.company,
      jobTitle: editForm.jobTitle,
      city: editForm.city,
      salaryMin: min,
      salaryMax: max,
      sourceUrl: editForm.sourceUrl
    })
    editDialog.value = false
    ElMessage.success('岗位信息已更新')
  } catch (e) {
    showError(e)
  } finally {
    editSaving.value = false
  }
}

async function removeJob() {
  try {
    await ElMessageBox.confirm(
      '删除岗位会一并删除它的要求、匹配分析、投递记录与面试题，且无法恢复。确定删除吗？',
      '删除岗位',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    await jobApi.remove(jobId.value)
    ElMessage.success('岗位已删除')
    router.push('/jobs')
  } catch (e) {
    showError(e)
  }
}

async function ensureAppDetail() {
  if (!app.value?.id) return
  try {
    appDetail.value = await applicationApi.detail(app.value.id)
  } catch (e) {
    appDetail.value = null
  }
}

watch(activeTab, (tab) => {
  if (tab === 'timeline') ensureAppDetail()
})

onMounted(initialLoad)
onBeforeUnmount(stopPolling)
</script>

<style scoped>
.back-link {
  display: inline-flex; align-items: center; gap: 5px; background: none; border: none; padding: 0;
  color: var(--muted); font-family: inherit; font-size: 12.5px; cursor: pointer; margin-bottom: 16px;
}
.back-link:hover { color: var(--pine); }

.detail-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 20px; flex-wrap: wrap; margin-bottom: 20px; }
.dh-main { min-width: 0; }
.dh-company { font-size: 12.5px; color: var(--muted); letter-spacing: .04em; margin-bottom: 3px; }
.dh-title { font-family: var(--serif); font-size: 27px; font-weight: 600; letter-spacing: .02em; line-height: 1.35; color: var(--ink); }
.dh-meta { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-top: 10px; font-size: 12.5px; color: var(--ink-2); }
.dm-item { display: inline-flex; align-items: center; gap: 4px; }
.dm-link { color: var(--pine); text-decoration: none; }
.dm-link:hover { text-decoration: underline; }
.dh-actions { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }

.detail-tabs { display: flex; gap: 26px; border-bottom: 1px solid var(--line); margin-bottom: 18px; overflow-x: auto; }
.detail-tab {
  background: none; border: none; padding: 0 0 10px; font-family: var(--serif); font-size: 15px; color: var(--muted);
  cursor: pointer; border-bottom: 2px solid transparent; margin-bottom: -1px; white-space: nowrap;
  display: inline-flex; align-items: center; gap: 6px; letter-spacing: .02em;
}
.detail-tab:hover { color: var(--ink); }
.detail-tab.active { color: var(--ink); font-weight: 600; border-bottom-color: var(--pine); }
.tab-count { font-family: var(--mono); font-size: 11px; background: #EAE3D5; color: var(--muted); padding: 1px 6px; border-radius: 99px; font-weight: 400; }
.tab-score { font-size: 12px; font-weight: 600; }

.analysis-control { padding: 16px 20px; }
.ac-row { display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; }
.ac-left { display: flex; align-items: center; gap: 9px; flex-wrap: wrap; }
.control-label { font-size: 12px; color: var(--muted); letter-spacing: .02em; }
.ac-history { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.history-chip {
  border: 1px solid var(--line); background: var(--card); border-radius: 6px; padding: 3px 8px;
  font-family: inherit; font-size: 11.5px; color: var(--muted); cursor: pointer;
}
.history-chip:hover { border-color: var(--pine); }
.history-chip.active { border-color: var(--pine); background: var(--pine-soft); color: var(--ink); }
.control-hint { font-size: 11.5px; color: var(--faint); margin-top: 10px; line-height: 1.65; }

.processing-box { display: flex; align-items: center; gap: 16px; padding: 26px 24px; }
.spinner {
  width: 26px; height: 26px; border-radius: 50%; flex-shrink: 0;
  border: 2px solid #DFD7C8; border-top-color: var(--pine); animation: spin 0.9s linear infinite;
}
@keyframes spin { to { transform: rotate(360deg); } }
.processing-title { font-family: var(--serif); font-size: 16px; font-weight: 600; color: var(--ink); }
.processing-desc { font-size: 12.5px; color: var(--muted); margin-top: 4px; line-height: 1.7; }

.report { overflow: hidden; }
.report-summary { display: grid; grid-template-columns: 300px minmax(0, 1fr); gap: 28px; padding: 24px 26px; border-bottom: 1px solid var(--line-2); }
.score-block { border-right: 1px solid var(--line-2); padding-right: 24px; }
.score-label { font-size: 12px; color: var(--muted); letter-spacing: .06em; }
.score-number { display: flex; align-items: baseline; gap: 6px; margin-top: 4px; }
.score-number span { font-family: var(--serif); font-size: 56px; line-height: 1.15; font-weight: 600; letter-spacing: -.01em; }
.score-number small { font-size: 13px; color: var(--faint); }
.score-word { font-size: 13px; color: var(--ink-2); font-weight: 500; margin-top: 2px; }
.score-meta { display: flex; flex-direction: column; align-items: flex-start; gap: 5px; margin-top: 10px; }
.inline-note { margin-top: 10px; font-size: 11.5px; color: #8C5B27; background: var(--amber-soft); padding: 7px 9px; border-radius: 6px; line-height: 1.65; }
.dim-block { display: flex; flex-direction: column; gap: 14px; justify-content: center; }
.dim-head { display: flex; justify-content: space-between; align-items: baseline; font-size: 12.5px; color: var(--ink-2); }
.dim-head strong { font-family: var(--mono); font-size: 15px; color: var(--ink); }
.dim-track { height: 8px; background: #EFE9DC; border-radius: 2px; overflow: hidden; margin: 6px 0 5px; }
.dim-fill { height: 100%; border-radius: 2px; transition: width .5s ease; }
.fill-must { background: var(--pine); }
.fill-nice { background: var(--amber); }
.dim-sub { font-size: 11.5px; color: var(--faint); }
.dim-mini { display: flex; gap: 26px; padding-top: 12px; border-top: 1px dashed var(--line-2); }
.dim-mini div { display: flex; align-items: baseline; gap: 6px; }
.dim-mini strong { font-family: var(--serif); font-size: 20px; font-weight: 600; color: var(--ink); }
.dim-mini span { font-size: 11.5px; color: var(--muted); }
.report-rule { padding: 12px 26px; background: #FAF6EE; border-bottom: 1px solid var(--line-2); font-size: 11.5px; color: var(--muted); line-height: 1.75; }

.report-list { padding: 4px 26px 14px; }
.req-group { padding-top: 18px; }
.req-group-head { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; padding-bottom: 8px; border-bottom: 1px solid var(--line); margin-bottom: 2px; flex-wrap: wrap; }
.mi { display: flex; gap: 12px; padding: 14px 0; border-bottom: 1px solid var(--line-2); }
.mi:last-child { border-bottom: none; }
.mi-mark {
  width: 24px; height: 24px; border-radius: 6px; flex-shrink: 0; display: grid; place-items: center; margin-top: 1px;
}
.mi.match .mi-mark { background: var(--pine-soft); color: var(--pine); }
.mi.partial .mi-mark { background: var(--amber-soft); color: #9A5B25; }
.mi.gap .mi-mark { background: var(--red-soft); color: var(--red); }
.mi-body { flex: 1; min-width: 0; }
.mi-top { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 4px; }
.mi-status { font-size: 12px; font-weight: 600; }
.mi.match .mi-status { color: var(--pine); }
.mi.partial .mi-status { color: #93601F; }
.mi.gap .mi-status { color: var(--red); }
.mi-skill { font-size: 11.5px; color: var(--ink-2); background: #F1ECE1; padding: 1px 7px; border-radius: 4px; font-family: var(--mono); }
.mi-weight { margin-left: auto; font-size: 11px; color: var(--faint); white-space: nowrap; }
.mi-content { font-size: 13.5px; color: var(--ink); line-height: 1.65; }
.mi-evidence { display: flex; align-items: baseline; gap: 8px; margin-top: 7px; padding: 7px 10px; background: #F9F5EC; border-left: 2px solid #CBBFA9; border-radius: 0 6px 6px 0; flex-wrap: wrap; }
.mi.match .mi-evidence { border-left-color: #7CA695; }
.mi.partial .mi-evidence { border-left-color: #D2A16A; }
.mi-evidence.empty-ev { background: #FAF7F1; border-left-color: #D9D0C0; }
.ev-label { font-size: 10.5px; color: var(--faint); letter-spacing: .06em; flex-shrink: 0; }
.ev-quote { font-family: var(--serif); font-size: 13px; color: var(--ink-2); line-height: 1.7; flex: 1; min-width: 160px; }
.ev-verify { display: inline-flex; align-items: center; gap: 3px; font-size: 10.5px; white-space: nowrap; }
.ev-verify.ok { color: var(--pine); }
.ev-verify.warn { color: #93601F; }
.mi-advice { margin-top: 6px; font-size: 12.5px; color: var(--ink-2); line-height: 1.7; }
.adv-label { font-size: 10.5px; color: var(--amber); letter-spacing: .06em; margin-right: 8px; border: 1px solid #E3C8A9; padding: 0 5px; border-radius: 3px; }

.req-editor { border: 1px solid var(--line-2); border-radius: 10px; overflow: hidden; }
.re-head, .re-row { display: grid; grid-template-columns: 90px 90px 130px minmax(0, 1fr) 76px 32px; gap: 8px; align-items: center; padding: 8px 12px; }
.re-head { background: #F4EFE5; font-size: 11.5px; color: var(--muted); border-bottom: 1px solid var(--line-2); }
.re-row { border-bottom: 1px solid var(--line-2); }
.re-row:last-child { border-bottom: none; }
.re-row :deep(.el-input-number) { width: 100%; }
.editor-hint { margin-top: 12px; }
.field-hint { display: block; font-size: 11.5px; color: var(--faint); line-height: 1.7; }

.jd-pre { margin: 0; white-space: pre-wrap; word-break: break-word; font-family: var(--sans); font-size: 13.5px; line-height: 2; color: var(--ink-2); background: #FAF6EE; border: 1px solid var(--line-2); border-radius: 10px; padding: 18px 20px; }

.app-summary { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; padding-bottom: 16px; border-bottom: 1px solid var(--line-2); }
.summary-value { font-size: 13px; color: var(--ink); margin-top: 6px; line-height: 1.6; }
.timeline { position: relative; padding-left: 6px; }
.tl-item { position: relative; padding: 0 0 18px 20px; border-left: 1px solid var(--line); margin-left: 4px; }
.tl-item:last-child { padding-bottom: 2px; }
.tl-dot { position: absolute; left: -4px; top: 5px; width: 7px; height: 7px; border-radius: 50%; background: var(--pine); border: 2px solid var(--paper-2); box-sizing: content-box; }
.tl-head { display: flex; align-items: baseline; gap: 12px; flex-wrap: wrap; }
.tl-date { font-size: 11.5px; color: var(--muted); }
.tl-change { font-size: 13px; font-weight: 500; color: var(--ink); }
.tl-note { font-size: 12.5px; color: var(--muted); margin-top: 2px; line-height: 1.65; }
.iv-list { display: flex; flex-direction: column; }
.iv-row { display: flex; align-items: center; gap: 12px; padding: 9px 0; border-top: 1px solid var(--line-2); font-size: 12.5px; flex-wrap: wrap; }
.iv-row:first-child { border-top: none; }
.iv-time { color: var(--ink-2); white-space: nowrap; }

.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 14px; }
.field { display: block; margin-bottom: 14px; }
.field.span-2 { grid-column: span 2; }
.field > span { display: block; font-size: 12.5px; color: var(--ink-2); margin-bottom: 6px; font-weight: 500; }
.salary-inputs { display: flex; align-items: center; gap: 8px; }
.dialog-actions { display: flex; justify-content: flex-end; gap: 10px; }

@media (max-width: 960px) {
  .report-summary { grid-template-columns: 1fr; gap: 20px; }
  .score-block { border-right: none; border-bottom: 1px solid var(--line-2); padding: 0 0 18px; }
  .app-summary { grid-template-columns: repeat(2, 1fr); }
  .re-head { display: none; }
  .re-row { grid-template-columns: 1fr 1fr; padding: 12px; gap: 8px; }
  .re-row :nth-child(4) { grid-column: span 2; }
  .re-row :nth-child(6) { justify-self: end; }
}
@media (max-width: 600px) {
  .report-summary { padding: 18px 16px; }
  .report-rule { padding: 12px 16px; }
  .report-list { padding: 4px 16px 10px; }
  .score-number span { font-size: 46px; }
  .app-summary { grid-template-columns: 1fr; }
  .form-grid { grid-template-columns: 1fr; }
  .field.span-2 { grid-column: span 1; }
}
</style>
