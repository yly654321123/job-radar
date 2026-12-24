<template>
  <div class="jobs-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">岗位库</h1>
      </div>
      <div class="page-actions">
        <button class="btn btn-primary" @click="openCreate"><Plus :size="15" />新增岗位</button>
      </div>
    </div>

    <div class="filter-bar">
      <div class="filter-search">
        <Search :size="15" class="muted" />
        <input v-model.trim="filters.q" type="text" placeholder="搜索公司、岗位或城市" @keyup.enter="load" />
        <button v-if="filters.q" class="clear-btn" @click="clearSearch"><X :size="13" /></button>
      </div>
      <el-select v-model="filters.stage" placeholder="全部阶段" clearable style="width: 150px" @change="load">
        <el-option label="全部阶段" value="" />
        <el-option v-for="s in stageOptions" :key="s.value" :label="s.label" :value="s.value" />
      </el-select>
      <el-select v-model="filters.sort" style="width: 155px" @change="applySort">
        <el-option v-for="s in sortOptions" :key="s.value" :label="s.label" :value="s.value" />
      </el-select>
      <button class="btn btn-ghost btn-sm" @click="load">筛选</button>
      <span class="filter-count muted small">{{ loading ? '加载中…' : `共 ${jobs.length} 个岗位` }}</span>
    </div>

    <div v-if="error && !loading" class="empty">
      <div class="empty-title">岗位列表加载失败</div>
      <div class="empty-desc">{{ error }}</div>
      <button class="btn btn-ghost" @click="load">重新加载</button>
    </div>

    <div v-else-if="loading" class="job-list panel">
      <div v-for="i in 4" :key="i" class="job-row skeleton-row">
        <div class="skeleton mono-box"></div>
        <div class="grow">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w60"></div>
        </div>
      </div>
    </div>

    <div v-else-if="!jobs.length" class="empty">
      <div class="empty-title">{{ filters.q || filters.stage ? '没有符合条件的岗位' : '还没有岗位记录' }}</div>
      <div class="empty-desc">{{ filters.q || filters.stage ? '换个关键词或清空筛选条件再看看。' : '把招聘网站上的 JD 复制粘贴进来，系统会帮你梳理硬性要求、加分项与投递优先级。' }}</div>
      <button v-if="!filters.q && !filters.stage" class="btn btn-primary" @click="openCreate"><Plus :size="15" />录入第一个岗位</button>
      <button v-else class="btn btn-ghost" @click="resetFilters">清空筛选</button>
    </div>

    <div v-else class="job-list panel">
      <div v-for="job in jobs" :key="job.id" class="job-row" role="button" tabindex="0" @click="goDetail(job)" @keyup.enter="goDetail(job)">
        <span class="mono-box" :class="monoTone(job.company)">{{ monogram(job.company) }}</span>
        <span class="job-main">
          <span class="job-company">{{ job.company || '未填写公司' }}</span>
          <span class="job-title">{{ job.jobTitle || '未命名岗位' }}</span>
          <span class="job-meta">{{ job.city || '城市未填' }} · {{ salaryText(job.salaryMin, job.salaryMax) }} · {{ job.parseStatus === 'PARSED' ? '要求已解析' : '待解析' }}<template v-if="job.sourceUrl"> · <a class="job-source-link" :href="job.sourceUrl" target="_blank" rel="noopener noreferrer" @click.stop>去申请（{{ job.sourceUrl.includes('job.ncss.cn') ? '24365 平台' : '原招聘页' }}）<ExternalLink :size="11" /></a></template></span>
        </span>
        <span class="job-score">
          <template v-if="job.latestScore != null">
            <strong class="mono" :class="scoreTone(job.latestScore)">{{ Number(job.latestScore).toFixed(1) }}</strong>
            <small>{{ scoreLabel(job.latestScore) }}</small>
          </template>
          <template v-else>
            <strong class="mono score-none">—</strong>
            <small>{{ job.analysisCount > 0 ? '分析被覆盖' : '尚未分析' }}</small>
          </template>
        </span>
        <span class="job-stage">
          <span class="tag" :class="stageTone(job.stage)">{{ stageLabel(job.stage) }}</span>
          <small v-if="job.nextActionAt" :class="isOverdue(job.nextActionAt) ? 'overdue-text' : 'muted'">{{ relativeDay(job.nextActionAt) }} · {{ job.nextActionNote || '待跟进' }}</small>
          <small v-else class="muted">未设下一步</small>
        </span>
        <span class="job-arrow"><ChevronRight :size="17" /></span>
      </div>
    </div>

    <el-drawer v-model="drawer" title="新增岗位" size="560px" :close-on-click-modal="!creating">
      <div class="drawer-intro">粘贴完整 JD，系统会自动拆出硬性要求与加分项；提交后可在详情页继续校对要求清单。</div>
      <div class="form-grid">
        <label class="field">
          <span>公司名称 <i>*</i></span>
          <el-input v-model.trim="form.company" placeholder="例如：某某科技有限公司" :disabled="creating" />
        </label>
        <label class="field">
          <span>岗位名称 <i>*</i></span>
          <el-input v-model.trim="form.jobTitle" placeholder="例如：Java 后端开发实习生" :disabled="creating" />
        </label>
        <label class="field">
          <span>城市</span>
          <el-input v-model.trim="form.city" placeholder="例如：杭州" :disabled="creating" />
        </label>
        <div class="field">
          <span>月薪范围（元）</span>
          <div class="salary-inputs">
            <el-input v-model="form.salaryMin" type="number" placeholder="最低" :disabled="creating" />
            <span class="muted">至</span>
            <el-input v-model="form.salaryMax" type="number" placeholder="最高" :disabled="creating" />
          </div>
        </div>
        <label class="field span-2">
          <span>来源链接（可选）</span>
          <el-input v-model.trim="form.sourceUrl" placeholder="招聘页面链接，方便回看原文" :disabled="creating" />
        </label>
        <label class="field span-2">
          <span>岗位 JD <i>*</i></span>
          <el-input
            v-model="form.jdRaw"
            type="textarea"
            :rows="11"
            resize="vertical"
            placeholder="把岗位职责、任职要求、加分项等原文完整粘贴到这里（至少 20 字）"
            :disabled="creating"
          />
          <small class="field-hint">提交后自动调用解析：配置 AI 时做语义抽取，未配置时使用本地规则引擎，结果都可手动修改。</small>
        </label>
      </div>
      <p v-if="formError" class="form-error">{{ formError }}</p>
      <div class="drawer-actions">
        <button class="btn btn-ghost" :disabled="creating" @click="drawer = false">取消</button>
        <button class="btn btn-primary" :disabled="creating" @click="createJob">
          {{ creating ? '正在解析 JD 要求…' : '创建并解析' }}
        </button>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus, Search, X, ChevronRight, ExternalLink } from 'lucide-vue-next'
import { jobApi } from '../api'
import {
  PIPELINE, TERMINAL, STAGE_LABELS, stageLabel, stageTone, salaryText, scoreTone,
  scoreLabel, relativeDay, parseTime
} from '../utils/format'

const route = useRoute()
const router = useRouter()
const jobs = ref([])
const loading = ref(true)
const error = ref('')
const filters = reactive({ q: '', stage: '', sort: 'score_desc' })
const drawer = ref(false)
const creating = ref(false)
const formError = ref('')
const form = reactive({ company: '', jobTitle: '', city: '', salaryMin: '', salaryMax: '', sourceUrl: '', jdRaw: '' })

const stageOptions = [...PIPELINE, ...TERMINAL].map((s) => ({ value: s, label: STAGE_LABELS[s] }))
const sortOptions = [
  { value: 'score_desc', label: '匹配分从高到低' },
  { value: 'score_asc', label: '匹配分从低到高' },
  { value: 'latest', label: '最新录入' }
]
const toneList = ['mono-a', 'mono-b', 'mono-c', 'mono-d', 'mono-e']

function monogram(name) {
  return (name || '岗').trim().slice(0, 1).toUpperCase()
}
function monoTone(name) {
  const str = name || '岗'
  let n = 0
  for (let i = 0; i < str.length; i++) n += str.charCodeAt(i)
  return toneList[n % toneList.length]
}
function isOverdue(t) {
  const d = parseTime(t)
  return d && d.getTime() < Date.now()
}

function sortJobs(list) {
  const arr = [...list]
  const byLatest = (a, b) => (b.id || 0) - (a.id || 0)
  if (filters.sort === 'latest') return arr.sort(byLatest)
  const dir = filters.sort === 'score_asc' ? 1 : -1
  return arr.sort((a, b) => {
    const sa = a.latestScore == null ? null : Number(a.latestScore)
    const sb = b.latestScore == null ? null : Number(b.latestScore)
    if (sa == null && sb == null) return byLatest(a, b)
    if (sa == null) return 1
    if (sb == null) return -1
    return (sa - sb) * dir || byLatest(a, b)
  })
}
function applySort() {
  jobs.value = sortJobs(jobs.value)
}

function resetFilters() {
  filters.q = ''
  filters.stage = ''
  load()
}
function clearSearch() {
  filters.q = ''
  load()
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const params = {}
    if (filters.q) params.q = filters.q
    if (filters.stage) params.stage = filters.stage
    jobs.value = sortJobs(await jobApi.list(params))
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

function goDetail(job) {
  router.push(`/jobs/${job.id}`)
}

function openCreate() {
  formError.value = ''
  Object.assign(form, { company: '', jobTitle: '', city: '', salaryMin: '', salaryMax: '', sourceUrl: '', jdRaw: '' })
  drawer.value = true
}

async function createJob() {
  formError.value = ''
  if (!form.company || !form.jobTitle) {
    formError.value = '请填写公司名称和岗位名称'
    return
  }
  if (form.jdRaw.trim().length < 20) {
    formError.value = 'JD 内容太短，请粘贴完整的岗位职责与任职要求（至少 20 字）'
    return
  }
  const min = form.salaryMin === '' ? null : Number(form.salaryMin)
  const max = form.salaryMax === '' ? null : Number(form.salaryMax)
  if (min != null && max != null && min > max) {
    formError.value = '薪资下限不能高于上限'
    return
  }
  creating.value = true
  try {
    const detail = await jobApi.create({
      company: form.company,
      jobTitle: form.jobTitle,
      city: form.city,
      salaryMin: min,
      salaryMax: max,
      sourceUrl: form.sourceUrl,
      jdRaw: form.jdRaw.trim()
    })
    ElMessage.success(`已解析出 ${detail.requirements?.length || 0} 条岗位要求`)
    drawer.value = false
    router.push(`/jobs/${detail.job.id}`)
  } catch (e) {
    formError.value = e.message || '创建失败，请稍后再试'
  } finally {
    creating.value = false
  }
}

onMounted(() => {
  load()
  if (route.query.new) openCreate()
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; margin-bottom: 16px; flex-wrap: wrap; }
.filter-search {
  display: flex; align-items: center; gap: 8px; padding: 0 12px; height: 36px; width: 300px;
  background: var(--card); border: 1px solid var(--line); border-radius: 8px;
}
.filter-search input { flex: 1; min-width: 0; border: none; outline: none; background: transparent; font-family: inherit; font-size: 13px; color: var(--ink); }
.filter-search input::placeholder { color: var(--faint); }
.clear-btn { background: none; border: none; color: var(--muted); cursor: pointer; padding: 2px; display: grid; place-items: center; }
.filter-count { margin-left: auto; }

.job-list { overflow: hidden; }
.job-row {
  display: flex; align-items: center; gap: 16px; width: 100%; padding: 16px 20px;
  border: none; border-top: 1px solid var(--line-2); background: transparent;
  text-align: left; font-family: inherit; color: inherit; cursor: pointer; transition: background .14s;
}
.job-row:first-child { border-top: none; }
.job-row:hover { background: #FBF7EF; }
.mono-box {
  width: 44px; height: 44px; border-radius: 10px; flex-shrink: 0;
  display: grid; place-items: center; font-family: var(--serif); font-size: 19px; font-weight: 600;
}
.mono-a { background: #DDE9E2; color: #245C4B; }
.mono-b { background: #F0E5D3; color: #8A5D2C; }
.mono-c { background: #DFE8F1; color: #3E6185; }
.mono-d { background: #ECE2DE; color: #8B4E3B; }
.mono-e { background: #E8E3EF; color: #5B4B73; }
.job-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 1px; }
.job-company { font-size: 11.5px; color: var(--muted); letter-spacing: .02em; }
.job-title { font-family: var(--serif); font-size: 16px; font-weight: 600; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; line-height: 1.5; }
.job-meta { font-size: 12px; color: var(--faint); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.job-source-link { display: inline-flex; align-items: center; gap: 3px; color: var(--pine); text-decoration: none; font-weight: 500; }
.job-source-link:hover { text-decoration: underline; }
.job-score { width: 96px; flex-shrink: 0; display: flex; flex-direction: column; align-items: flex-start; border-left: 1px solid var(--line-2); padding-left: 16px; }
.job-score strong { font-family: var(--serif); font-size: 21px; line-height: 1.2; font-weight: 600; }
.job-score small { font-size: 10.5px; color: var(--faint); margin-top: 2px; }
.job-stage { width: 168px; flex-shrink: 0; display: flex; flex-direction: column; align-items: flex-start; gap: 4px; }
.job-stage small { font-size: 11px; max-width: 160px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.overdue-text { color: var(--red); }
.job-arrow { color: var(--faint); flex-shrink: 0; display: grid; place-items: center; }
.skeleton-row { cursor: default; }
.skeleton-row:hover { background: transparent; }

.drawer-intro { font-size: 12.5px; color: var(--muted); line-height: 1.75; margin-bottom: 18px; padding-bottom: 14px; border-bottom: 1px dashed var(--line-2); }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 14px; }
.field { display: block; margin-bottom: 15px; }
.field.span-2 { grid-column: span 2; }
.field > span { display: block; font-size: 12.5px; color: var(--ink-2); margin-bottom: 6px; font-weight: 500; }
.field i { color: var(--amber); font-style: normal; }
.field-hint { display: block; margin-top: 6px; font-size: 11.5px; color: var(--faint); line-height: 1.65; }
.salary-inputs { display: flex; align-items: center; gap: 8px; }
.salary-inputs .muted { flex-shrink: 0; font-size: 12px; }
.form-error { font-size: 12.5px; color: var(--red); background: var(--red-soft); padding: 9px 12px; border-radius: 7px; margin: 0 0 12px; }
.drawer-actions { display: flex; justify-content: flex-end; gap: 10px; padding-top: 6px; }

@media (max-width: 1000px) {
  .job-stage { width: 120px; }
  .job-stage small { max-width: 112px; }
}
@media (max-width: 760px) {
  .job-row { flex-wrap: wrap; padding: 14px 16px; gap: 10px 12px; }
  .job-main { flex-basis: calc(100% - 60px); }
  .job-score { border-left: none; padding-left: 0; width: auto; flex-direction: row; align-items: baseline; gap: 6px; }
  .job-stage { width: auto; flex-direction: row; align-items: center; }
  .job-arrow { margin-left: auto; }
  .filter-search { width: 100%; }
  .form-grid { grid-template-columns: 1fr; }
  .field.span-2 { grid-column: span 1; }
}
</style>
