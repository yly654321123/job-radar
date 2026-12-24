<template>
  <div class="board-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">投递看板</h1>
      </div>
      <div class="page-actions">
        <button class="btn btn-ghost" :disabled="loading" @click="load()"><RefreshCw :size="14" />刷新</button>
        <router-link to="/jobs?new=1" class="btn btn-primary"><Plus :size="15" />新增岗位</router-link>
      </div>
    </div>

    <div v-if="error && !loading" class="empty">
      <div class="empty-title">投递看板加载失败</div>
      <div class="empty-desc">{{ error }}</div>
      <button class="btn btn-ghost" @click="load()">重新加载</button>
    </div>

    <div v-else-if="loading" class="board-scroll">
      <div class="board">
        <div v-for="i in 6" :key="i" class="col">
          <div class="skeleton sk-line w60"></div>
          <div class="skeleton card-sk"></div>
          <div class="skeleton card-sk"></div>
        </div>
      </div>
    </div>

    <div v-else-if="totalCount === 0" class="empty">
      <div class="empty-title">还没有投递记录</div>
      <div class="empty-desc">每录入一个岗位，系统会自动为它建立一条待投递记录。录入第一个岗位后，这里就会出现卡片。</div>
      <router-link to="/jobs?new=1" class="btn btn-primary"><Plus :size="15" />录入第一个岗位</router-link>
    </div>

    <template v-else>
      <div class="board-scroll">
        <div class="board">
          <section v-for="col in columns" :key="col.stage" class="col">
            <div class="col-head">
              <span class="col-title">{{ col.label }}</span>
              <span class="col-count mono">{{ col.items.length }}</span>
            </div>
            <draggable
              v-model="col.items"
              group="board"
              item-key="id"
              class="col-body"
              :animation="160"
              ghost-class="drag-ghost"
              @change="(evt) => onDragChange(evt, col.stage)"
            >
              <template #item="{ element }">
                <article class="card" @click="openDetail(element.id)">
                  <div class="card-top">
                    <span class="card-company">{{ element.company || '未填写公司' }}</span>
                    <span class="card-score mono" :class="scoreTone(element.score)">{{ element.score != null ? Number(element.score).toFixed(1) : '—' }}</span>
                  </div>
                  <div class="card-title">{{ element.jobTitle || '未命名岗位' }}</div>
                  <div class="card-meta">
                    <span>{{ element.city || '城市未填' }}</span>
                    <span v-if="element.salaryMin || element.salaryMax"> · {{ salaryText(element.salaryMin, element.salaryMax) }}</span>
                  </div>
                  <div v-if="element.nextActionAt" class="card-next" :class="{ overdue: isOverdue(element.nextActionAt) }">
                    <CalendarClock :size="13" />
                    <span>{{ relativeDay(element.nextActionAt) }} {{ fmtTime(element.nextActionAt) }}{{ element.nextActionNote ? ' · ' + element.nextActionNote : '' }}</span>
                  </div>
                  <div v-if="element.interviewCount > 0" class="card-foot">
                    <MessagesSquare :size="13" />
                    <span>{{ element.interviewCount }} 场面试</span>
                  </div>
                </article>
              </template>
            </draggable>
            <div v-if="!col.items.length" class="col-empty">暂无记录</div>
          </section>

          <section class="col col-ended">
            <div class="col-head">
              <span class="col-title">已结束</span>
              <span class="col-count mono">{{ ended.length }}</span>
            </div>
            <draggable
              v-model="ended"
              :group="{ name: 'board', pull: true, put: false }"
              item-key="id"
              class="col-body"
              :animation="160"
              ghost-class="drag-ghost"
            >
              <template #item="{ element }">
                <article class="card card-ended" @click="openDetail(element.id)">
                  <div class="card-top">
                    <span class="tag" :class="stageTone(element.stage)">{{ stageLabel(element.stage) }}</span>
                    <span class="card-score mono score-none">{{ element.score != null ? Number(element.score).toFixed(1) : '—' }}</span>
                  </div>
                  <div class="card-title">{{ element.jobTitle || '未命名岗位' }}</div>
                  <div class="card-company sm">{{ element.company || '未填写公司' }}</div>
                  <div v-if="element.closedReason" class="card-reason">{{ element.closedReason }}</div>
                </article>
              </template>
            </draggable>
            <div v-if="!ended.length" class="col-empty">暂无记录</div>
          </section>
        </div>
      </div>

      <p class="board-hint">
        把卡片拖到后面的阶段即可推进；拖回更早的阶段会被系统拒绝并自动还原。已结束的卡片不能直接拖入，但可以从这里拖回「待投递」重新开始，或在卡片详情中操作。
      </p>
    </template>

    <el-drawer v-model="drawer" :title="drawerTitle" size="580px" @closed="onDrawerClosed">
      <div v-if="detailLoading && !detail" class="drawer-loading">
        <div class="skeleton sk-line w40"></div>
        <div class="skeleton sk-line w80"></div>
        <div class="skeleton sk-line w60"></div>
        <div class="skeleton sk-line w80"></div>
      </div>

      <template v-else-if="detail">
        <div class="d-head">
          <span class="tag" :class="stageTone(app.stage)">{{ stageLabel(app.stage) }}</span>
          <span class="muted small">{{ app.city || '城市未填' }} · {{ salaryText(app.salaryMin, app.salaryMax) }}</span>
          <router-link :to="`/jobs/${app.jobId}?tab=analysis`" class="panel-link" @click="drawer = false">
            岗位与匹配报告<ChevronRight :size="13" />
          </router-link>
        </div>

        <div class="d-score-row">
          <div class="d-score">
            <span class="d-label">匹配分</span>
            <template v-if="app.score != null">
              <strong class="mono" :class="scoreTone(app.score)">{{ Number(app.score).toFixed(1) }}</strong>
              <small>{{ scoreLabel(app.score) }} · {{ engineLabel(app.engine) }}</small>
            </template>
            <template v-else>
              <strong class="mono score-none">—</strong>
              <small>还没有完成的匹配分析</small>
            </template>
          </div>
          <div class="d-meta">
            <span>投递时间：{{ app.appliedAt ? fmtDateTime(app.appliedAt) : '尚未投递' }}</span>
            <span v-if="app.closedReason">结束原因：{{ app.closedReason }}</span>
            <span v-if="app.resumeTitle">当前简历：{{ app.resumeTitle }}</span>
          </div>
        </div>

        <section class="d-sec">
          <h3 class="d-sec-title">下一步计划</h3>
          <div class="d-form-row">
            <el-date-picker
              v-model="nextForm.at"
              type="datetime"
              placeholder="选择跟进时间"
              format="MM月DD日 HH:mm"
              style="width: 100%"
            />
          </div>
          <el-input
            v-model="nextForm.note"
            class="mt-8"
            maxlength="250"
            placeholder="下一步做什么，例如：跟进 HR 反馈 / 准备项目复盘"
          />
          <div class="d-form-row mt-8">
            <el-select v-model="nextForm.resumeId" placeholder="投递使用的简历" clearable style="width: 100%">
              <el-option
                v-for="r in resumes"
                :key="r.id"
                :label="r.title + (r.isDefault ? '（默认）' : '') + ' · v' + r.versionNo"
                :value="r.id"
              />
            </el-select>
          </div>
          <div class="d-actions">
            <button class="btn btn-ghost btn-sm" :disabled="savingPlan" @click="clearPlan">清除计划</button>
            <button class="btn btn-primary btn-sm" :disabled="savingPlan" @click="savePlan">保存计划</button>
          </div>
          <p class="d-hint">保存时间后，工作台会在临近时把这条投递列进「待跟进」。</p>
        </section>

        <section class="d-sec">
          <h3 class="d-sec-title">推进阶段</h3>
          <template v-if="isActive">
            <div class="d-actions wrap start">
              <button
                v-for="s in nextStages"
                :key="s"
                class="btn btn-soft btn-sm"
                :disabled="busy"
                @click="moveFromDrawer(s)"
              >标记为「{{ stageLabel(s) }}」</button>
            </div>
            <div class="d-actions wrap start mt-8">
              <button class="btn btn-ghost btn-sm d-danger" :disabled="busy" @click="closeApp('REJECTED')">标记未通过</button>
              <button class="btn btn-ghost btn-sm" :disabled="busy" @click="closeApp('WITHDRAWN')">放弃投递</button>
            </div>
          </template>
          <template v-else>
            <p class="d-hint first">这条投递已结束{{ app.closedReason ? '：' + app.closedReason : '' }}。如果还有转机，可以重新回到「待投递」。</p>
            <div class="d-actions start">
              <button class="btn btn-ghost btn-sm" :disabled="busy" @click="moveFromDrawer('TO_APPLY')">重新开始（回到待投递）</button>
            </div>
          </template>
        </section>

        <section class="d-sec">
          <h3 class="d-sec-title">面试记录 <span class="d-sec-sub">共 {{ interviews.length }} 场</span></h3>
          <div v-if="interviews.length" class="d-list">
            <div v-for="it in interviews" :key="it.id" class="d-interview">
              <div class="d-interview-main">
                <strong>第 {{ it.roundNo }} 轮 · {{ it.format }}</strong>
                <small>{{ fmtDateTime(it.interviewTime) }}（{{ relativeDay(it.interviewTime) }}）</small>
                <small v-if="it.notes" class="d-note">{{ it.notes }}</small>
              </div>
              <span class="tag" :class="resultTone(it.result)">{{ resultLabel(it.result) }}</span>
            </div>
          </div>
          <p v-else class="d-hint first">还没有面试安排。收到面试邀请后在这里添加，看板会自动把这条投递推进到「面试」阶段。</p>

          <div class="d-add">
            <div class="d-form-row two">
              <el-date-picker
                v-model="interviewForm.time"
                type="datetime"
                placeholder="面试时间"
                format="MM月DD日 HH:mm"
                style="width: 100%"
              />
              <el-select v-model="interviewForm.format" style="width: 100%">
                <el-option v-for="f in FORMATS" :key="f" :label="f" :value="f" />
              </el-select>
            </div>
            <el-input
              v-model="interviewForm.notes"
              class="mt-8"
              maxlength="300"
              placeholder="备注：面试链接、面试官、准备重点（可选）"
            />
            <div class="d-actions">
              <button class="btn btn-ghost btn-sm" :disabled="addingInterview" @click="addInterview">添加面试日程</button>
            </div>
          </div>
        </section>

        <section class="d-sec">
          <h3 class="d-sec-title">推进历程</h3>
          <div v-if="timeline.length" class="d-timeline">
            <div v-for="ev in timeline" :key="ev.key" class="d-tl-item">
              <span class="d-tl-dot" :class="'dot-' + ev.kind"></span>
              <div class="d-tl-body">
                <div class="d-tl-line">
                  <strong>{{ ev.title }}</strong>
                  <span class="tag tag-ghost">{{ ev.fromLabel ? '来自 ' + ev.fromLabel : '新建投递' }}</span>
                </div>
                <p v-if="ev.note && ev.note !== ev.title">{{ ev.note }}</p>
                <small class="mono">{{ fmtDateTime(ev.time) }}</small>
              </div>
            </div>
          </div>
          <p v-else class="d-hint first">还没有阶段变更记录。每次拖动卡片或修改阶段，都会在这里留下一条不可修改的记录。</p>
        </section>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import draggable from 'vuedraggable'
import { ElMessage, ElMessageBox } from 'element-plus'
import { RefreshCw, Plus, CalendarClock, MessagesSquare, ChevronRight } from 'lucide-vue-next'
import { applicationApi, resumeApi } from '../api'
import {
  PIPELINE, STAGE_LABELS, stageLabel, stageTone, scoreTone, scoreLabel, engineLabel,
  relativeDay, fmtTime, fmtDateTime, parseTime, toApiDateTime, salaryText
} from '../utils/format'

const route = useRoute()
const FORMATS = ['视频面试', '电话面试', '现场面试']

const columns = ref(PIPELINE.map((s) => ({ stage: s, label: STAGE_LABELS[s], items: [] })))
const ended = ref([])
const loading = ref(true)
const error = ref('')

const drawer = ref(false)
const detail = ref(null)
const detailLoading = ref(false)
const resumes = ref([])
const savingPlan = ref(false)
const addingInterview = ref(false)
const busy = ref(false)

const nextForm = reactive({ at: null, note: '', resumeId: null })
const interviewForm = reactive({ time: null, format: '视频面试', notes: '' })

const totalCount = computed(() =>
  columns.value.reduce((sum, c) => sum + c.items.length, 0) + ended.value.length
)

const app = computed(() => detail.value?.application || {})
const events = computed(() => detail.value?.events || [])
const interviews = computed(() => detail.value?.interviews || [])
const isActive = computed(() => PIPELINE.includes(app.value.stage))
const nextStages = computed(() => {
  const idx = PIPELINE.indexOf(app.value.stage)
  if (idx < 0) return []
  return PIPELINE.slice(idx + 1)
})
const drawerTitle = computed(() => {
  if (!detail.value) return '投递详情'
  const a = detail.value.application
  return `${a.company || '未填写公司'} · ${a.jobTitle || '未命名岗位'}`
})
const timeline = computed(() => {
  const toneMap = { OFFER: 'green', INTERVIEW: 'amber', REJECTED: 'red', WITHDRAWN: 'gray' }
  const list = []
  for (const ev of events.value) {
    const fromLabel = ev.fromStage ? stageLabel(ev.fromStage) : ''
    const toLabel = stageLabel(ev.toStage)
    list.push({
      key: 'ev-' + ev.id,
      kind: toneMap[ev.toStage] || (ev.fromStage ? 'pine' : 'sand'),
      title: ev.fromStage ? `${fromLabel} → ${toLabel}` : `进入「${toLabel}」`,
      fromLabel,
      note: ev.note || '',
      time: ev.happenedAt
    })
  }
  return list.reverse()
})

function isOverdue(s) {
  const d = parseTime(s)
  return d ? d.getTime() < Date.now() : false
}

function resultLabel(r) {
  return { PENDING: '待进行', PASSED: '已通过', FAILED: '未通过' }[r] || r || '—'
}
function resultTone(r) {
  return { PENDING: 'tone-sand', PASSED: 'tone-green', FAILED: 'tone-red' }[r] || 'tone-gray'
}

function byScoreDesc(a, b) {
  const sa = a.score == null ? null : Number(a.score)
  const sb = b.score == null ? null : Number(b.score)
  const byId = (b.id || 0) - (a.id || 0)
  if (sa == null && sb == null) return byId
  if (sa == null) return 1
  if (sb == null) return -1
  return sb - sa || byId
}

function distribute(list) {
  const buckets = {}
  columns.value.forEach((c) => { buckets[c.stage] = [] })
  const end = []
  for (const a of list) {
    if (buckets[a.stage]) buckets[a.stage].push(a)
    else end.push(a)
  }
  columns.value.forEach((c) => { c.items = buckets[c.stage].sort(byScoreDesc) })
  ended.value = end.sort(byScoreDesc)
}

async function load(silent = false) {
  if (!silent) loading.value = true
  error.value = ''
  try {
    const list = await applicationApi.kanban()
    distribute(list)
  } catch (e) {
    if (silent) ElMessage.error(e.message || '刷新失败')
    else error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

async function loadResumes() {
  try {
    resumes.value = await resumeApi.list()
  } catch (e) {
    resumes.value = []
  }
}

async function moveCard(item, stage, extra = {}) {
  if (!item || item.stage === stage) return
  busy.value = true
  try {
    const res = await applicationApi.changeStage(item.id, { stage, ...extra })
    if (drawer.value && detail.value?.application?.id === item.id) {
      detail.value = res
      syncNextForm(res.application)
    }
    ElMessage.success(`${item.company || item.jobTitle || '投递'} 已更新为「${stageLabel(stage)}」`)
  } catch (e) {
    ElMessage.error(e.message || '阶段变更失败')
  } finally {
    busy.value = false
    await load(true)
  }
}

function onDragChange(evt, stage) {
  if (evt.added) {
    moveCard(evt.added.element, stage)
  }
}

function syncNextForm(a) {
  nextForm.at = a?.nextActionAt ? parseTime(a.nextActionAt) : null
  nextForm.note = a?.nextActionNote || ''
  nextForm.resumeId = a?.resumeId || null
  interviewForm.time = null
  interviewForm.format = '视频面试'
  interviewForm.notes = ''
}

async function fetchDetail(id) {
  detailLoading.value = true
  try {
    const res = await applicationApi.detail(id)
    detail.value = res
    syncNextForm(res.application)
    if (!resumes.value.length) loadResumes()
  } catch (e) {
    ElMessage.error(e.message || '详情加载失败')
    drawer.value = false
  } finally {
    detailLoading.value = false
  }
}

function openDetail(id) {
  if (detail.value?.application?.id !== id) detail.value = null
  drawer.value = true
  fetchDetail(id)
}

function onDrawerClosed() {
  detail.value = null
}

async function savePlan() {
  if (!nextForm.at) {
    ElMessage.warning('请先选择下一步时间')
    return
  }
  savingPlan.value = true
  try {
    detail.value = await applicationApi.update(app.value.id, {
      nextActionAt: toApiDateTime(nextForm.at),
      nextActionNote: nextForm.note.trim(),
      resumeId: nextForm.resumeId || null
    })
    syncNextForm(detail.value.application)
    ElMessage.success('下一步计划已保存')
    await load(true)
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    savingPlan.value = false
  }
}

async function clearPlan() {
  savingPlan.value = true
  try {
    detail.value = await applicationApi.update(app.value.id, {
      clearNextAction: true,
      nextActionNote: '',
      resumeId: nextForm.resumeId || null
    })
    syncNextForm(detail.value.application)
    ElMessage.success('已清除下一步计划')
    await load(true)
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
  } finally {
    savingPlan.value = false
  }
}

async function moveFromDrawer(stage) {
  await moveCard(app.value, stage)
}

async function closeApp(stage) {
  const verb = stage === 'REJECTED' ? '未通过' : '已放弃'
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      `标记为「${verb}」后，这条投递会移入已结束列。可以顺手记下原因（可留空）。`,
      `标记${verb}`,
      {
        confirmButtonText: '确认标记',
        cancelButtonText: '再想想',
        inputPlaceholder: stage === 'REJECTED' ? '例如：岗位已招满 / 技术面未通过' : '例如：已接受其他 Offer',
        inputValidator: (v) => !v || v.trim().length <= 280 || '原因最多 280 字'
      }
    )
    reason = (value || '').trim()
  } catch (e) {
    return
  }
  await moveCard(app.value, stage, { closedReason: reason })
}

async function addInterview() {
  if (!interviewForm.time) {
    ElMessage.warning('请选择面试时间')
    return
  }
  addingInterview.value = true
  try {
    detail.value = await applicationApi.addInterview(app.value.id, {
      interviewTime: toApiDateTime(interviewForm.time),
      format: interviewForm.format,
      notes: interviewForm.notes.trim()
    })
    syncNextForm(detail.value.application)
    ElMessage.success('面试已添加，投递阶段已同步')
    await load(true)
  } catch (e) {
    ElMessage.error(e.message || '添加失败')
  } finally {
    addingInterview.value = false
  }
}

onMounted(async () => {
  await Promise.all([load(), loadResumes()])
  const openId = Number(route.query.open)
  if (openId) openDetail(openId)
})
</script>

<style scoped>
.board-scroll { overflow-x: auto; margin: 0 -4px; padding: 4px 4px 10px; }
.board { display: grid; grid-template-columns: repeat(5, minmax(196px, 1fr)) minmax(184px, .86fr); gap: 12px; min-width: 1180px; align-items: start; }
.col { background: #EEE8DB; border: 1px solid var(--line-2); border-radius: 12px; padding: 11px 10px 12px; min-height: 140px; display: flex; flex-direction: column; }
.col-ended { background: #E9E5DC; }
.col-head { display: flex; align-items: center; justify-content: space-between; padding: 1px 3px 10px; }
.col-title { font-family: var(--serif); font-size: 14.5px; font-weight: 600; color: var(--ink); letter-spacing: .02em; }
.col-count { font-size: 12px; color: var(--muted); background: rgba(255, 253, 248, .7); border: 1px solid var(--line-2); border-radius: 99px; padding: 0 7px; line-height: 1.6; }
.col-body { display: flex; flex-direction: column; gap: 8px; min-height: 64px; flex: 1; }
.col-empty { text-align: center; font-size: 12px; color: var(--faint); padding: 18px 0 8px; border: 1px dashed var(--line); border-radius: 8px; }

.card { background: var(--card); border: 1px solid var(--line-2); border-radius: 10px; padding: 11px 12px 10px; cursor: pointer; box-shadow: 0 1px 0 rgba(30, 37, 34, .03); transition: border-color .15s, background .15s; }
.card:hover { border-color: #C7BBA4; background: #FFFEFA; }
.card-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 3px; }
.card-company { font-size: 11.5px; color: var(--muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.card-company.sm { margin-top: 2px; }
.card-score { font-family: var(--serif); font-size: 18px; font-weight: 600; line-height: 1.2; flex-shrink: 0; }
.card-title { font-size: 13.5px; font-weight: 600; color: var(--ink); line-height: 1.45; }
.card-meta { font-size: 11.5px; color: var(--muted); margin-top: 3px; line-height: 1.5; }
.card-next { display: flex; align-items: flex-start; gap: 5px; margin-top: 8px; padding-top: 7px; border-top: 1px dashed var(--line-2); font-size: 11.5px; color: var(--ink-2); line-height: 1.5; }
.card-next svg { flex-shrink: 0; margin-top: 2px; color: var(--pine); }
.card-next.overdue, .card-next.overdue svg { color: var(--red); }
.card-next span { overflow: hidden; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.card-foot { display: flex; align-items: center; gap: 5px; margin-top: 6px; font-size: 11.5px; color: var(--amber); }
.card-ended { background: #F6F2EA; }
.card-ended .card-title { color: var(--ink-2); }
.card-reason { margin-top: 6px; font-size: 11.5px; color: var(--muted); line-height: 1.5; overflow: hidden; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }

.drag-ghost { opacity: .38; border-style: dashed; }
.card-sk { height: 76px; border-radius: 10px; margin-top: 8px; }

.board-hint { margin-top: 6px; font-size: 12px; color: var(--faint); line-height: 1.75; }

/* Drawer */
.drawer-loading { padding-top: 6px; }
.d-head { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 14px; }
.d-head .panel-link { margin-left: auto; }
.d-score-row { display: flex; gap: 18px; align-items: stretch; background: #F7F2E8; border: 1px solid var(--line-2); border-radius: 10px; padding: 14px 16px; }
.d-score { display: flex; flex-direction: column; gap: 1px; padding-right: 18px; border-right: 1px solid var(--line-2); flex-shrink: 0; }
.d-label { font-size: 11.5px; color: var(--muted); letter-spacing: .04em; }
.d-score strong { font-family: var(--serif); font-size: 32px; line-height: 1.2; font-weight: 600; }
.d-score small { font-size: 11.5px; color: var(--muted); white-space: nowrap; }
.d-meta { display: flex; flex-direction: column; gap: 4px; font-size: 12.5px; color: var(--ink-2); justify-content: center; line-height: 1.55; min-width: 0; }

.d-sec { margin-top: 20px; padding-top: 18px; border-top: 1px solid var(--line-2); }
.d-sec-title { font-family: var(--serif); font-size: 15px; font-weight: 600; color: var(--ink); margin-bottom: 12px; display: flex; align-items: baseline; gap: 8px; }
.d-sec-sub { font-family: var(--sans); font-weight: 400; font-size: 12px; color: var(--muted); }
.d-form-row { display: flex; gap: 8px; }
.d-form-row.two > * { flex: 1; min-width: 0; }
.d-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 10px; }
.d-actions.start { justify-content: flex-start; }
.d-actions.wrap { flex-wrap: wrap; }
.d-hint { font-size: 11.5px; color: var(--faint); line-height: 1.7; margin-top: 9px; }
.d-hint.first { margin-top: 0; }
.d-danger { color: var(--red); }
.d-danger:hover:not(:disabled) { background: var(--red-soft); border-color: transparent; color: var(--red); }

.d-list { display: flex; flex-direction: column; gap: 8px; }
.d-interview { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; padding: 10px 12px; background: #F9F5EC; border: 1px solid var(--line-2); border-radius: 9px; }
.d-interview-main { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.d-interview-main strong { font-size: 13px; font-weight: 600; color: var(--ink); }
.d-interview-main small { font-size: 12px; color: var(--muted); line-height: 1.55; }
.d-note { color: var(--ink-2) !important; }
.d-add { margin-top: 12px; padding: 12px; border: 1px dashed var(--line); border-radius: 10px; background: #FAF6EE; }

.d-timeline { display: flex; flex-direction: column; }
.d-tl-item { display: flex; gap: 12px; padding-bottom: 16px; position: relative; }
.d-tl-item:last-child { padding-bottom: 2px; }
.d-tl-item::before { content: ''; position: absolute; left: 4px; top: 14px; bottom: 0; width: 1px; background: var(--line-2); }
.d-tl-item:last-child::before { display: none; }
.d-tl-dot { width: 9px; height: 9px; border-radius: 50%; margin-top: 6px; flex-shrink: 0; background: var(--faint); position: relative; z-index: 1; }
.dot-pine { background: var(--pine); } .dot-green { background: #3C8A68; } .dot-amber { background: var(--amber); } .dot-red { background: var(--red); } .dot-gray { background: #9A9D93; } .dot-sand { background: #B79B6E; }
.d-tl-body { min-width: 0; flex: 1; }
.d-tl-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.d-tl-line strong { font-size: 13px; font-weight: 600; color: var(--ink); }
.d-tl-body p { font-size: 12.5px; color: var(--ink-2); line-height: 1.6; margin-top: 3px; }
.d-tl-body small { font-size: 11.5px; color: var(--faint); display: block; margin-top: 2px; }

@media (max-width: 560px) {
  .d-score-row { flex-direction: column; gap: 10px; }
  .d-score { border-right: none; border-bottom: 1px solid var(--line-2); padding-right: 0; padding-bottom: 10px; }
}
</style>
