<template>
  <div class="interviews-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">面试日程</h1>
        <p class="page-desc">所有面试安排集中在这里。面完及时记结果，系统会按表现提醒你回看对应的面试题。</p>
      </div>
      <div class="page-actions">
        <button class="btn btn-ghost" :disabled="loading" @click="load"><RefreshCw :size="14" />刷新</button>
        <router-link to="/applications" class="btn btn-primary"><Layers :size="15" />前往投递看板</router-link>
      </div>
    </div>

    <div class="ledger">
      <div class="ledger-item">
        <span class="ledger-label">待参加</span>
        <div class="ledger-value mono">{{ loading ? '—' : upcoming.length }}</div>
        <span class="ledger-sub">尚未开始的面试</span>
      </div>
      <div class="ledger-item">
        <span class="ledger-label">待补结果</span>
        <div class="ledger-value mono">{{ loading ? '—' : pendingPast.length }}</div>
        <span class="ledger-sub">时间已过但还没记录结果</span>
      </div>
      <div class="ledger-item">
        <span class="ledger-label">已通过</span>
        <div class="ledger-value mono">{{ loading ? '—' : passed.length }}</div>
        <span class="ledger-sub">通过或进入下一轮的面试</span>
      </div>
      <div class="ledger-item">
        <span class="ledger-label">未通过</span>
        <div class="ledger-value mono">{{ loading ? '—' : failed.length }}</div>
        <span class="ledger-sub">未通过的面试</span>
      </div>
    </div>

    <div v-if="error && !loading" class="empty mt-20">
      <div class="empty-title">面试日程加载失败</div>
      <div class="empty-desc">{{ error }}</div>
      <button class="btn btn-ghost" @click="load">重新加载</button>
    </div>

    <div v-else-if="loading" class="panel panel-pad mt-20">
      <div v-for="i in 3" :key="i" class="sk-row">
        <div class="skeleton" style="width: 58px; height: 46px"></div>
        <div class="grow">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w60"></div>
        </div>
      </div>
    </div>

    <div v-else-if="!list.length" class="empty mt-20">
      <div class="empty-title">还没有面试安排</div>
      <div class="empty-desc">收到面试邀请后，打开投递看板中对应的卡片，在「面试记录」里填上面试时间与形式，这里就会按时间顺序帮你排好日程。</div>
      <router-link to="/applications" class="btn btn-primary"><Layers :size="15" />前往投递看板</router-link>
    </div>

    <template v-else>
      <section v-if="upcoming.length" class="group mt-20">
        <div class="group-head">
          <h2 class="section-title">即将进行 <span class="section-sub">{{ upcoming.length }} 场 · 按时间先后</span></h2>
        </div>
        <div class="panel">
          <article v-for="it in upcoming" :key="it.id" class="it-row">
            <span class="date-block">
              <strong class="mono">{{ dayParts(it.interviewTime).day }}</strong>
              <small>{{ dayParts(it.interviewTime).month }} · {{ dayParts(it.interviewTime).weekday }}</small>
            </span>
            <div class="it-body">
              <div class="it-title">
                <strong>{{ it.company || '未填写公司' }} · {{ it.jobTitle || '未命名岗位' }}</strong>
                <span class="tag" :class="stageTone(it.stage)">{{ stageLabel(it.stage) }}</span>
              </div>
              <div class="it-meta">
                <span>第 {{ it.roundNo }} 轮 · {{ it.format }}</span>
                <span class="dot">·</span>
                <span :class="relativeDay(it.interviewTime) === '今天' || relativeDay(it.interviewTime) === '明天' ? 'soon' : ''">
                  {{ relativeDay(it.interviewTime) }} {{ fmtTime(it.interviewTime) }}
                </span>
                <router-link :to="`/applications?open=${it.applicationId}`" class="it-link">查看投递</router-link>
              </div>
              <p v-if="it.notes" class="it-notes">{{ it.notes }}</p>
            </div>
            <div class="it-actions">
              <button class="btn btn-soft btn-sm" :disabled="busyId === it.id" @click="quickResult(it, 'PASSED')">通过</button>
              <button class="btn btn-ghost btn-sm" :disabled="busyId === it.id" @click="quickResult(it, 'FAILED')">未通过</button>
              <button class="icon-btn" title="改期或编辑" @click="openEdit(it)"><Pencil :size="15" /></button>
            </div>
          </article>
        </div>
      </section>

      <section v-if="pendingPast.length" class="group mt-20">
        <div class="group-head">
          <h2 class="section-title">等待补录结果 <span class="section-sub">面试时间已过，但还没有记录结果</span></h2>
        </div>
        <div class="panel">
          <article v-for="it in pendingPast" :key="it.id" class="it-row">
            <span class="date-block past">
              <strong class="mono">{{ dayParts(it.interviewTime).day }}</strong>
              <small>{{ dayParts(it.interviewTime).month }} · {{ dayParts(it.interviewTime).weekday }}</small>
            </span>
            <div class="it-body">
              <div class="it-title">
                <strong>{{ it.company || '未填写公司' }} · {{ it.jobTitle || '未命名岗位' }}</strong>
                <span class="tag tone-sand">待补结果</span>
              </div>
              <div class="it-meta">
                <span>第 {{ it.roundNo }} 轮 · {{ it.format }}</span>
                <span class="dot">·</span>
                <span>{{ fmtDateTime(it.interviewTime) }}（{{ relativeDay(it.interviewTime) }}）</span>
                <router-link :to="`/applications?open=${it.applicationId}`" class="it-link">查看投递</router-link>
              </div>
              <p v-if="it.notes" class="it-notes">{{ it.notes }}</p>
            </div>
            <div class="it-actions">
              <button class="btn btn-soft btn-sm" :disabled="busyId === it.id" @click="quickResult(it, 'PASSED')">通过</button>
              <button class="btn btn-ghost btn-sm" :disabled="busyId === it.id" @click="quickResult(it, 'FAILED')">未通过</button>
              <button class="icon-btn" title="改期或编辑" @click="openEdit(it)"><Pencil :size="15" /></button>
            </div>
          </article>
        </div>
      </section>

      <section v-if="finished.length" class="group mt-20">
        <div class="group-head">
          <h2 class="section-title">已结束 <span class="section-sub">{{ finished.length }} 场 · 最近的在前面</span></h2>
        </div>
        <div class="panel">
          <article v-for="it in finished" :key="it.id" class="it-row finished">
            <span class="date-block past">
              <strong class="mono">{{ dayParts(it.interviewTime).day }}</strong>
              <small>{{ dayParts(it.interviewTime).month }} · {{ dayParts(it.interviewTime).weekday }}</small>
            </span>
            <div class="it-body">
              <div class="it-title">
                <strong>{{ it.company || '未填写公司' }} · {{ it.jobTitle || '未命名岗位' }}</strong>
                <span class="tag" :class="resultTone(it.result)">{{ resultLabel(it.result) }}</span>
              </div>
              <div class="it-meta">
                <span>第 {{ it.roundNo }} 轮 · {{ it.format }}</span>
                <span class="dot">·</span>
                <span>{{ fmtDateTime(it.interviewTime) }}（{{ relativeDay(it.interviewTime) }}）</span>
                <router-link :to="`/applications?open=${it.applicationId}`" class="it-link">查看投递</router-link>
              </div>
              <p v-if="it.notes" class="it-notes">{{ it.notes }}</p>
            </div>
            <div class="it-actions">
              <button class="icon-btn" title="编辑" @click="openEdit(it)"><Pencil :size="15" /></button>
              <button class="icon-btn danger" title="删除" @click="remove(it)"><Trash2 :size="15" /></button>
            </div>
          </article>
        </div>
      </section>
    </template>

    <el-dialog v-model="dialog" :title="editing ? '编辑面试安排' : '面试'" width="460px" destroy-on-close>
      <div class="form-grid" v-if="editing">
        <div class="field span-2">
          <span>面试时间 <i>*</i></span>
          <el-date-picker v-model="form.time" type="datetime" placeholder="选择面试时间" format="YYYY年MM月DD日 HH:mm" style="width: 100%" />
        </div>
        <label class="field">
          <span>面试形式</span>
          <el-select v-model="form.format" style="width: 100%">
            <el-option v-for="f in FORMATS" :key="f" :label="f" :value="f" />
          </el-select>
        </label>
        <label class="field">
          <span>面试结果</span>
          <el-select v-model="form.result" style="width: 100%">
            <el-option label="待进行" value="PENDING" />
            <el-option label="已通过" value="PASSED" />
            <el-option label="未通过" value="FAILED" />
          </el-select>
        </label>
        <label class="field span-2">
          <span>面试备注</span>
          <el-input v-model="form.notes" type="textarea" :rows="4" maxlength="300" show-word-limit placeholder="面试链接、面试官、被问到的问题、自己的复盘…" />
        </label>
      </div>
      <p v-if="formError" class="form-error">{{ formError }}</p>
      <div class="dialog-actions">
        <button class="btn btn-danger btn-sm" v-if="editing" :disabled="saving" @click="remove(editing)">删除这场面试</button>
        <span class="grow"></span>
        <button class="btn btn-ghost" :disabled="saving" @click="dialog = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveEdit">保存</button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { RefreshCw, Layers, Pencil, Trash2 } from 'lucide-vue-next'
import { interviewApi } from '../api'
import {
  stageLabel, stageTone, dayParts, relativeDay, fmtTime, fmtDateTime, parseTime, toApiDateTime
} from '../utils/format'

const FORMATS = ['视频面试', '电话面试', '现场面试']

const list = ref([])
const loading = ref(true)
const error = ref('')
const busyId = ref(null)

const dialog = ref(false)
const editing = ref(null)
const saving = ref(false)
const formError = ref('')
const form = reactive({ time: null, format: '视频面试', notes: '', result: 'PENDING' })

const now = () => Date.now()
const timeOf = (it) => parseTime(it.interviewTime)?.getTime() || 0

const upcoming = computed(() =>
  list.value.filter((it) => it.result === 'PENDING' && timeOf(it) >= now()).sort((a, b) => timeOf(a) - timeOf(b))
)
const pendingPast = computed(() =>
  list.value.filter((it) => it.result === 'PENDING' && timeOf(it) < now()).sort((a, b) => timeOf(b) - timeOf(a))
)
const passed = computed(() => list.value.filter((it) => it.result === 'PASSED'))
const failed = computed(() => list.value.filter((it) => it.result === 'FAILED'))
const finished = computed(() =>
  list.value.filter((it) => it.result === 'PASSED' || it.result === 'FAILED').sort((a, b) => timeOf(b) - timeOf(a))
)

function resultLabel(r) {
  return { PENDING: '待进行', PASSED: '已通过', FAILED: '未通过' }[r] || r || '—'
}
function resultTone(r) {
  return { PENDING: 'tone-sand', PASSED: 'tone-green', FAILED: 'tone-red' }[r] || 'tone-gray'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    list.value = await interviewApi.list()
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

function basePayload(it) {
  return {
    roundNo: it.roundNo,
    interviewTime: toApiDateTime(parseTime(it.interviewTime)),
    format: it.format,
    notes: it.notes || ''
  }
}

async function quickResult(it, result) {
  busyId.value = it.id
  try {
    await interviewApi.update(it.id, { ...basePayload(it), result })
    ElMessage.success(result === 'PASSED' ? '已记录为通过' : '已记录为未通过')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    busyId.value = null
  }
}

function openEdit(it) {
  editing.value = it
  form.time = parseTime(it.interviewTime)
  form.format = it.format || '视频面试'
  form.notes = it.notes || ''
  form.result = it.result || 'PENDING'
  formError.value = ''
  dialog.value = true
}

async function saveEdit() {
  if (!editing.value) return
  if (!form.time) {
    formError.value = '请选择面试时间'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    await interviewApi.update(editing.value.id, {
      roundNo: editing.value.roundNo,
      interviewTime: toApiDateTime(form.time),
      format: form.format,
      notes: (form.notes || '').trim(),
      result: form.result
    })
    dialog.value = false
    ElMessage.success('面试安排已更新')
    await load()
  } catch (e) {
    formError.value = e.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function remove(it) {
  try {
    await ElMessageBox.confirm(
      `确定删除「${it.company || '该岗位'} · 第 ${it.roundNo} 轮」的面试记录吗？删除后无法恢复。`,
      '删除面试记录',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await interviewApi.remove(it.id)
    dialog.value = false
    ElMessage.success('面试记录已删除')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

onMounted(load)
</script>

<style scoped>
.ledger { display: grid; grid-template-columns: repeat(4, 1fr); background: var(--card); border: 1px solid var(--line-2); border-radius: var(--radius); }
.ledger-item { padding: 18px 24px 16px; border-left: 1px solid var(--line-2); display: flex; flex-direction: column; gap: 2px; }
.ledger-item:first-child { border-left: none; }
.ledger-label { font-size: 12px; color: var(--muted); letter-spacing: .04em; }
.ledger-value { font-family: var(--serif); font-size: 36px; line-height: 1.25; color: var(--ink); font-weight: 600; }
.ledger-sub { font-size: 11.5px; color: var(--faint); }

.group-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.sk-row { display: flex; gap: 14px; align-items: center; padding: 12px 0; border-top: 1px solid var(--line-2); }
.sk-row:first-child { border-top: none; }

.it-row { display: flex; align-items: flex-start; gap: 14px; padding: 16px 18px; border-top: 1px solid var(--line-2); }
.it-row:first-child { border-top: none; }
.it-row.finished { background: #FBF8F1; }
.date-block { flex-shrink: 0; width: 68px; padding: 2px 0 4px; border-right: 1px solid var(--line-2); display: flex; flex-direction: column; gap: 1px; }
.date-block strong { font-family: var(--serif); font-size: 24px; line-height: 1.15; color: var(--ink); font-weight: 600; }
.date-block small { font-size: 10.5px; color: var(--muted); white-space: nowrap; }
.date-block.past strong { color: var(--ink-2); }

.it-body { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 4px; }
.it-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.it-title strong { font-size: 14px; font-weight: 600; color: var(--ink); }
.it-meta { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; font-size: 12.5px; color: var(--muted); }
.it-meta .dot { color: var(--faint); }
.it-meta .soon { color: var(--amber); font-weight: 500; }
.it-link { color: var(--pine); text-decoration: none; margin-left: 2px; }
.it-link:hover { text-decoration: underline; }
.it-notes { font-size: 12.5px; color: var(--ink-2); line-height: 1.65; background: #F8F4EB; border-left: 2px solid var(--line); padding: 6px 10px; border-radius: 0 6px 6px 0; margin-top: 4px; white-space: pre-wrap; word-break: break-word; }

.it-actions { display: flex; align-items: center; gap: 6px; flex-shrink: 0; padding-top: 2px; }
.icon-btn.danger:hover { background: var(--red-soft); color: var(--red); }

.dialog-actions { display: flex; align-items: center; gap: 8px; padding-top: 4px; }

@media (max-width: 900px) {
  .it-row { flex-wrap: wrap; }
  .it-actions { width: 100%; padding-left: 82px; }
}
@media (max-width: 720px) {
  .ledger { grid-template-columns: repeat(2, 1fr); }
  .ledger-item { border-left: none; border-top: 1px solid var(--line-2); padding: 14px 16px; }
  .ledger-item:nth-child(1), .ledger-item:nth-child(2) { border-top: none; }
  .ledger-item:nth-child(even) { border-left: 1px solid var(--line-2); }
  .ledger-value { font-size: 30px; }
  .it-actions { padding-left: 0; }
}
</style>
