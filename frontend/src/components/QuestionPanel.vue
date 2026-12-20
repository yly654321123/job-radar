<template>
  <section class="panel panel-pad q-panel">
    <div class="panel-head">
      <h2 class="panel-title">针对性面试题 <span class="panel-sub">{{ questions.length ? `共 ${questions.length} 题` : '围绕缺口与硬性要求生成' }}</span></h2>
      <button v-if="questions.length" class="btn btn-ghost btn-sm" :disabled="generating || !hasAnalysis" @click="generate">
        <RefreshCw :size="13" />{{ generating ? '生成中…' : '重新生成' }}
      </button>
    </div>

    <p class="q-note">生成逻辑：优先针对匹配缺口，其次深挖硬性要求与项目经历。回答提纲只提供结构参考，请替换成你自己的真实经历。</p>

    <div v-if="!hasAnalysis && !questions.length" class="empty">
      <div class="empty-title">先完成一次匹配分析</div>
      <div class="empty-desc">面试题会围绕你的匹配缺口与岗位硬性要求生成，因此需要先有匹配报告。</div>
    </div>

    <div v-else-if="loading" class="q-loading">
      <div class="skeleton sk-line w60"></div>
      <div class="skeleton sk-line w80"></div>
      <div class="skeleton sk-line w40"></div>
    </div>

    <div v-else-if="!questions.length" class="empty">
      <div class="empty-title">还没有针对性面试题</div>
      <div class="empty-desc">基于当前匹配报告生成 6-8 道题：包括缺口追问、项目深挖、专业技能与行为面试。生成后可标记掌握程度。</div>
      <button class="btn btn-primary" :disabled="generating || !hasAnalysis" @click="generate">
        <RefreshCw :size="14" />{{ generating ? '正在生成，请稍候…' : '生成针对此岗位的面试题' }}
      </button>
    </div>

    <div v-else class="q-list">
      <article v-for="(q, idx) in questions" :key="q.id" class="q-item">
        <div class="q-head">
          <span class="q-index mono">{{ String(idx + 1).padStart(2, '0') }}</span>
          <div class="q-main">
            <div class="q-tags">
              <span class="tag" :class="typeTone(q.type)">{{ typeLabel(q.type) }}</span>
              <span class="tag tag-ghost">{{ q.source === 'AI' ? 'AI 生成' : '规则生成' }}</span>
            </div>
            <p class="q-text">{{ q.question }}</p>
          </div>
        </div>
        <div class="q-actions">
          <div class="mastery-group">
            <button
              v-for="m in masteryOptions"
              :key="m.value"
              class="mastery-btn"
              :class="[{ active: q.masteryStatus === m.value }, 'm-' + m.value.toLowerCase()]"
              @click="setMastery(q, m.value)"
            >{{ m.label }}</button>
          </div>
          <div class="q-actions-right">
            <button class="btn btn-ghost btn-sm" @click="toggle(q.id)">
              <ChevronDown v-if="!expanded[q.id]" :size="13" /><ChevronUp v-else :size="13" />
              {{ expanded[q.id] ? '收起提纲' : '回答提纲' }}
            </button>
            <button class="icon-btn" title="删除该题" @click="remove(q)"><Trash2 :size="14" /></button>
          </div>
        </div>
        <div v-if="expanded[q.id]" class="q-outline">
          <div class="q-outline-label">回答要点</div>
          <p class="q-outline-text">{{ q.answerOutline || '暂无提纲，建议按 STAR 结构自行整理。' }}</p>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { RefreshCw, ChevronDown, ChevronUp, Trash2 } from 'lucide-vue-next'
import { jobApi, questionApi, showError } from '../api'
import { QUESTION_TYPE_LABELS, MASTERY_LABELS } from '../utils/format'

const props = defineProps({
  jobId: { type: [String, Number], required: true },
  hasAnalysis: { type: Boolean, default: false }
})

const questions = ref([])
const loading = ref(true)
const generating = ref(false)
const expanded = reactive({})

const masteryOptions = Object.entries(MASTERY_LABELS).map(([value, label]) => ({ value, label }))

function typeLabel(t) {
  return QUESTION_TYPE_LABELS[t] || t
}
function typeTone(t) {
  return { GAP: 'tone-amber', TECH: 'tone-blue', PROJECT: 'tone-green', BEHAVIOR: 'tone-violet' }[t] || 'tone-gray'
}
function toggle(id) {
  expanded[id] = !expanded[id]
}

async function load() {
  loading.value = true
  try {
    questions.value = await jobApi.questions(props.jobId)
  } catch (e) {
    questions.value = []
  } finally {
    loading.value = false
  }
}

async function generate() {
  if (questions.value.length) {
    try {
      await ElMessageBox.confirm(
        '重新生成会覆盖当前题单以及已标记的掌握状态，确定继续吗？',
        '重新生成面试题',
        { type: 'warning', confirmButtonText: '重新生成', cancelButtonText: '取消' }
      )
    } catch (e) {
      return
    }
  }
  generating.value = true
  try {
    questions.value = await jobApi.generateQuestions(props.jobId)
    Object.keys(expanded).forEach((k) => delete expanded[k])
    ElMessage.success(`已生成 ${questions.value.length} 道面试题`)
  } catch (e) {
    showError(e)
  } finally {
    generating.value = false
  }
}

async function setMastery(q, status) {
  if (q.masteryStatus === status) return
  try {
    await questionApi.updateMastery(q.id, status)
    q.masteryStatus = status
  } catch (e) {
    showError(e)
  }
}

async function remove(q) {
  try {
    await ElMessageBox.confirm('删除后无法恢复，确定删除这道题吗？', '删除面试题', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    await questionApi.remove(q.id)
    questions.value = questions.value.filter((x) => x.id !== q.id)
  } catch (e) {
    showError(e)
  }
}

watch(() => props.jobId, () => {
  Object.keys(expanded).forEach((k) => delete expanded[k])
  load()
})
onMounted(load)
</script>

<style scoped>
.q-note { font-size: 12px; color: var(--muted); line-height: 1.7; padding-bottom: 14px; border-bottom: 1px dashed var(--line-2); margin-bottom: 4px; }
.q-loading { padding: 18px 4px 6px; }
.q-list { display: flex; flex-direction: column; }
.q-item { padding: 16px 2px; border-bottom: 1px solid var(--line-2); }
.q-item:last-child { border-bottom: none; padding-bottom: 4px; }
.q-head { display: flex; gap: 12px; align-items: flex-start; }
.q-index { font-family: var(--serif); font-size: 17px; color: var(--faint); line-height: 1.5; flex-shrink: 0; width: 24px; font-weight: 600; }
.q-main { flex: 1; min-width: 0; }
.q-tags { display: flex; gap: 6px; margin-bottom: 6px; flex-wrap: wrap; }
.q-text { font-size: 14.5px; line-height: 1.75; color: var(--ink); font-weight: 500; }
.q-actions { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: 11px 0 0 36px; flex-wrap: wrap; }
.q-actions-right { display: flex; align-items: center; gap: 6px; }
.mastery-group { display: inline-flex; border: 1px solid var(--line); border-radius: 7px; overflow: hidden; background: var(--card); }
.mastery-btn { border: none; background: transparent; padding: 4px 10px; font-family: inherit; font-size: 11.5px; color: var(--muted); cursor: pointer; border-left: 1px solid var(--line-2); }
.mastery-btn:first-child { border-left: none; }
.mastery-btn.active.m-new { background: #ECE8DE; color: var(--ink-2); }
.mastery-btn.active.m-ready { background: var(--pine-soft); color: var(--pine-dark); font-weight: 500; }
.mastery-btn.active.m-weak { background: var(--amber-soft); color: #96581F; font-weight: 500; }
.q-outline { margin: 12px 0 2px 36px; background: #F8F4EB; border-left: 2px solid var(--line); border-radius: 0 8px 8px 0; padding: 12px 16px; }
.q-outline-label { font-size: 11px; color: var(--faint); letter-spacing: .08em; margin-bottom: 5px; }
.q-outline-text { font-size: 13px; color: var(--ink-2); line-height: 1.85; white-space: pre-line; }
@media (max-width: 600px) {
  .q-actions, .q-outline { margin-left: 0; }
}
</style>
