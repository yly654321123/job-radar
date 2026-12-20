<template>
  <div class="admin-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">管理端</h1>
        <p class="page-desc">维护规则引擎赖以工作的标准技能词典，并查看 AI 调用是否正常。这里的改动只影响之后的解析，不会改动已有简历和岗位。</p>
      </div>
      <div class="page-actions">
        <router-link to="/workbench" class="btn btn-ghost"><ArrowLeft :size="14" />返回工作台</router-link>
      </div>
    </div>

    <div class="admin-bar">
      <div class="seg">
        <button class="seg-btn" :class="{ active: tab === 'skills' }" @click="switchTab('skills')">
          <BookOpen :size="14" />技能词典 <span class="seg-count">{{ skills.length }}</span>
        </button>
        <button class="seg-btn" :class="{ active: tab === 'logs' }" @click="switchTab('logs')">
          <Activity :size="14" />AI 调用日志 <span class="seg-count">{{ logs.length }}</span>
        </button>
      </div>
      <div class="grow"></div>
      <button v-if="tab === 'skills'" class="btn btn-primary" @click="openAdd"><Plus :size="15" />新增技能</button>
      <button v-else class="btn btn-ghost" :disabled="logsLoading" @click="loadLogs"><RefreshCw :size="14" />刷新日志</button>
    </div>

    <!-- 技能词典 -->
    <template v-if="tab === 'skills'">
      <div class="filter-bar">
        <div class="filter-search">
          <Search :size="15" class="muted" />
          <input v-model.trim="skillQuery" type="text" placeholder="搜索技能名称或别名" @keyup.enter="loadSkills" />
          <button v-if="skillQuery" class="clear-btn" @click="clearQuery"><X :size="13" /></button>
        </div>
        <button class="btn btn-ghost btn-sm" @click="loadSkills">搜索</button>
        <span class="filter-count muted small">{{ skillsLoading ? '加载中…' : `共 ${skills.length} 项技能` }}</span>
      </div>

      <div v-if="skillError && !skillsLoading" class="empty">
        <div class="empty-title">技能词典加载失败</div>
        <div class="empty-desc">{{ skillError }}</div>
        <button class="btn btn-ghost" @click="loadSkills">重新加载</button>
      </div>

      <div v-else-if="skillsLoading" class="panel panel-pad">
        <div v-for="i in 5" :key="i" class="sk-row">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w60"></div>
        </div>
      </div>

      <div v-else-if="!skills.length" class="empty">
        <div class="empty-title">{{ skillQuery ? '没有匹配的技能' : '技能词典是空的' }}</div>
        <div class="empty-desc">{{ skillQuery ? '换一个关键词试试，或者清空搜索查看全部技能。' : '没有技能词典时，规则引擎只能按字面拆分要求。先添加几项常见技能吧。' }}</div>
        <button v-if="skillQuery" class="btn btn-ghost" @click="clearQuery">清空搜索</button>
        <button v-else class="btn btn-primary" @click="openAdd"><Plus :size="15" />新增技能</button>
      </div>

      <div v-else class="panel table-wrap">
        <table class="tbl">
          <thead>
            <tr>
              <th style="width: 22%">技能名称</th>
              <th>别名（逗号分隔）</th>
              <th style="width: 12%">分类</th>
              <th style="width: 13%">创建时间</th>
              <th style="width: 120px" class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="s in skills" :key="s.id">
              <td><strong class="skill-name">{{ s.name }}</strong></td>
              <td class="muted small alias-cell">{{ s.aliases || '—' }}</td>
              <td><span class="tag tag-ghost">{{ s.category || '通用' }}</span></td>
              <td class="mono muted small">{{ fmtDate(s.createdAt) }}</td>
              <td class="right nowrap">
                <div class="row-actions">
                  <button class="btn btn-ghost btn-sm" @click="openEdit(s)">编辑</button>
                  <button class="icon-btn danger" title="删除" @click="removeSkill(s)"><Trash2 :size="15" /></button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <!-- AI 日志 -->
    <template v-else>
      <div class="log-stats">
        <div class="log-stat">
          <span class="log-stat-label">总调用</span>
          <strong class="mono">{{ logSummary.total }}</strong>
        </div>
        <div class="log-stat">
          <span class="log-stat-label">成功</span>
          <strong class="mono">{{ logSummary.success }}</strong>
        </div>
        <div class="log-stat">
          <span class="log-stat-label">失败</span>
          <strong class="mono" :class="{ 'text-red': logSummary.failed > 0 }">{{ logSummary.failed }}</strong>
        </div>
        <div class="log-stat">
          <span class="log-stat-label">平均耗时</span>
          <strong class="mono">{{ logSummary.avgLatency }}<small> ms</small></strong>
        </div>
      </div>

      <div v-if="logError && !logsLoading" class="empty mt-16">
        <div class="empty-title">AI 日志加载失败</div>
        <div class="empty-desc">{{ logError }}</div>
        <button class="btn btn-ghost" @click="loadLogs">重新加载</button>
      </div>

      <div v-else-if="logsLoading" class="panel panel-pad mt-16">
        <div v-for="i in 4" :key="i" class="sk-row">
          <div class="skeleton sk-line w60"></div>
          <div class="skeleton sk-line w40"></div>
        </div>
      </div>

      <div v-else-if="!logs.length" class="empty mt-16">
        <div class="empty-title">还没有 AI 调用记录</div>
        <div class="empty-desc">
          系统默认使用本地规则引擎完成解析与匹配，不产生任何 AI 调用。若在后端开启 <span class="mono">AI_ENABLED</span> 并配置好接口，
          每次解析简历、解析 JD、匹配分析、生成面试题都会在这里留下调用记录。
        </div>
      </div>

      <div v-else class="panel table-wrap mt-16">
        <table class="tbl">
          <thead>
            <tr>
              <th style="width: 150px">调用时间</th>
              <th>场景</th>
              <th>模型</th>
              <th style="width: 84px">结果</th>
              <th style="width: 96px">耗时</th>
              <th style="width: 110px">Token（入/出）</th>
              <th>错误信息</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="log in logs" :key="log.id">
              <td class="mono muted small nowrap">{{ fmtDateTime(log.createdAt) }}</td>
              <td><span class="tag tag-ghost">{{ sceneLabel(log.scene) }}</span></td>
              <td class="mono small">{{ log.model || '—' }}</td>
              <td>
                <span class="tag" :class="log.success === 1 ? 'tone-green' : 'tone-red'">{{ log.success === 1 ? '成功' : '失败' }}</span>
              </td>
              <td class="mono small">{{ log.latencyMs != null ? log.latencyMs + ' ms' : '—' }}</td>
              <td class="mono small">{{ log.promptTokens ?? 0 }} / {{ log.completionTokens ?? 0 }}</td>
              <td class="small error-cell">{{ log.errorCode || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p class="log-note">仅展示最近 100 条记录。日志只记录场景、模型、耗时与错误信息，不保存简历或 JD 的正文内容。</p>
    </template>

    <el-dialog v-model="dialog" :title="editing ? '编辑技能' : '新增技能'" width="460px" destroy-on-close>
      <div class="form-grid">
        <label class="field span-2">
          <span>技能名称 <i>*</i></span>
          <el-input v-model.trim="form.name" maxlength="60" placeholder="例如：Spring Boot" :disabled="saving" />
        </label>
        <label class="field span-2">
          <span>别名</span>
          <el-input v-model.trim="form.aliases" maxlength="500" placeholder="用逗号分隔，例如：SpringBoot, spring-boot" :disabled="saving" />
          <small class="field-hint">规则引擎解析简历与 JD 时，遇到别名也会归到这项技能名下。</small>
        </label>
        <div class="field span-2">
          <span>分类</span>
          <el-select v-model="form.category" filterable allow-create default-first-option style="width: 100%" :disabled="saving">
            <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
          </el-select>
        </div>
      </div>
      <p v-if="formError" class="form-error">{{ formError }}</p>
      <div class="drawer-actions">
        <button class="btn btn-ghost" :disabled="saving" @click="dialog = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveSkill">{{ saving ? '保存中…' : '保存' }}</button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, X, Trash2, RefreshCw, BookOpen, Activity, ArrowLeft } from 'lucide-vue-next'
import { adminApi } from '../api'
import { fmtDate, fmtDateTime } from '../utils/format'

const CATEGORIES = ['后端', '前端', '数据库', '中间件', '工程化', '算法', '软技能', '通用']
const SCENE_LABELS = {
  RESUME_PARSE: '简历解析',
  JD_PARSE: '岗位解析',
  MATCH: '匹配分析',
  QUESTIONS: '面试题生成'
}

const tab = ref('skills')

const skills = ref([])
const skillsLoading = ref(false)
const skillError = ref('')
const skillQuery = ref('')

const logs = ref([])
const logsLoading = ref(false)
const logError = ref('')

const dialog = ref(false)
const editing = ref(null)
const saving = ref(false)
const formError = ref('')
const form = reactive({ name: '', aliases: '', category: '后端' })

const logSummary = computed(() => {
  const list = logs.value
  const total = list.length
  const success = list.filter((l) => l.success === 1).length
  const failed = total - success
  const avgLatency = total ? Math.round(list.reduce((sum, l) => sum + (Number(l.latencyMs) || 0), 0) / total) : 0
  return { total, success, failed, avgLatency }
})

function sceneLabel(s) {
  return SCENE_LABELS[s] || s || '—'
}

async function loadSkills() {
  skillsLoading.value = true
  skillError.value = ''
  try {
    skills.value = await adminApi.skills(skillQuery.value || undefined)
  } catch (e) {
    skillError.value = e.message || '加载失败'
  } finally {
    skillsLoading.value = false
  }
}

function clearQuery() {
  skillQuery.value = ''
  loadSkills()
}

async function loadLogs() {
  logsLoading.value = true
  logError.value = ''
  try {
    logs.value = await adminApi.aiLogs(100)
  } catch (e) {
    logError.value = e.message || '加载失败'
  } finally {
    logsLoading.value = false
  }
}

function switchTab(next) {
  tab.value = next
  if (next === 'skills') loadSkills()
  else loadLogs()
}

function openAdd() {
  editing.value = null
  form.name = ''
  form.aliases = ''
  form.category = '后端'
  formError.value = ''
  dialog.value = true
}

function openEdit(s) {
  editing.value = s
  form.name = s.name || ''
  form.aliases = s.aliases || ''
  form.category = s.category || '通用'
  formError.value = ''
  dialog.value = true
}

async function saveSkill() {
  if (!form.name) {
    formError.value = '请填写技能名称'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const payload = { name: form.name, aliases: form.aliases || '', category: form.category || '通用' }
    if (editing.value) {
      await adminApi.updateSkill(editing.value.id, payload)
      ElMessage.success('技能已更新')
    } else {
      await adminApi.addSkill(payload)
      ElMessage.success('技能已添加')
    }
    dialog.value = false
    await loadSkills()
  } catch (e) {
    formError.value = e.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function removeSkill(s) {
  try {
    await ElMessageBox.confirm(
      `确定从技能词典中删除「${s.name}」吗？删除后新的解析与匹配不再把它当作标准技能，已有简历和岗位要求里的记录不受影响。`,
      '删除技能',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await adminApi.deleteSkill(s.id)
    ElMessage.success('技能已删除')
    await loadSkills()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

onMounted(() => {
  loadSkills()
})
</script>

<style scoped>
.admin-bar { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }

.filter-bar { display: flex; align-items: center; gap: 10px; margin-bottom: 14px; flex-wrap: wrap; }
.filter-search { display: flex; align-items: center; gap: 8px; background: var(--card); border: 1px solid var(--line); border-radius: 9px; padding: 0 11px; height: 36px; width: 300px; max-width: 100%; }
.filter-search input { border: none; outline: none; background: transparent; font-family: inherit; font-size: 13px; color: var(--ink); width: 100%; height: 100%; }
.filter-search input::placeholder { color: var(--faint); }
.clear-btn { border: none; background: transparent; color: var(--muted); cursor: pointer; display: grid; place-items: center; padding: 2px; }
.clear-btn:hover { color: var(--ink); }
.filter-count { margin-left: auto; }

.table-wrap { overflow-x: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl th { text-align: left; font-weight: 500; font-size: 12px; color: var(--muted); letter-spacing: .03em; padding: 11px 16px; background: #F4EFE5; border-bottom: 1px solid var(--line-2); white-space: nowrap; }
.tbl th:first-child { border-top-left-radius: var(--radius); }
.tbl th:last-child { border-top-right-radius: var(--radius); }
.tbl td { padding: 11px 16px; border-top: 1px solid var(--line-2); vertical-align: middle; color: var(--ink-2); }
.tbl tbody tr:first-child td { border-top: none; }
.tbl tbody tr:hover td { background: #FAF6EE; }
.tbl .right { text-align: right; }
.tbl .nowrap { white-space: nowrap; }
.row-actions { display: flex; align-items: center; justify-content: flex-end; gap: 2px; }
.skill-name { font-weight: 600; color: var(--ink); font-size: 13.5px; }
.alias-cell { max-width: 340px; word-break: break-word; line-height: 1.6; }
.icon-btn.danger:hover { background: var(--red-soft); color: var(--red); }
.error-cell { color: var(--muted); max-width: 280px; word-break: break-word; line-height: 1.6; }

.sk-row { display: flex; align-items: center; gap: 14px; padding: 12px 0; border-top: 1px solid var(--line-2); }
.sk-row:first-child { border-top: none; }
.sk-row .sk-line { margin-bottom: 0; }

.log-stats { display: grid; grid-template-columns: repeat(4, 1fr); background: var(--card); border: 1px solid var(--line-2); border-radius: var(--radius); }
.log-stat { padding: 15px 22px 13px; border-left: 1px solid var(--line-2); display: flex; flex-direction: column; gap: 2px; }
.log-stat:first-child { border-left: none; }
.log-stat-label { font-size: 12px; color: var(--muted); letter-spacing: .04em; }
.log-stat strong { font-family: var(--serif); font-size: 28px; line-height: 1.25; color: var(--ink); font-weight: 600; }
.log-stat strong small { font-family: var(--sans); font-size: 12px; color: var(--muted); font-weight: 400; }
.text-red { color: var(--red) !important; }
.log-note { margin-top: 12px; font-size: 12px; color: var(--faint); line-height: 1.7; }

@media (max-width: 720px) {
  .log-stats { grid-template-columns: repeat(2, 1fr); }
  .log-stat { border-left: none; border-top: 1px solid var(--line-2); padding: 12px 16px; }
  .log-stat:nth-child(1), .log-stat:nth-child(2) { border-top: none; }
  .log-stat:nth-child(even) { border-left: 1px solid var(--line-2); }
  .log-stat strong { font-size: 24px; }
  .filter-search { width: 100%; }
  .filter-count { margin-left: 0; }
}
</style>
