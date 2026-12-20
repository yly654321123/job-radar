<template>
  <div class="resumes-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">简历库</h1>
        <p class="page-desc">每次修改都会另存为一个新版本，历史版本与分析记录不会被覆盖。匹配分析会从简历原文中截取证据句。</p>
      </div>
      <div class="page-actions">
        <button class="btn btn-primary" @click="openAdd"><Plus :size="15" />添加简历</button>
      </div>
    </div>

    <div v-if="listLoading && !resumes.length" class="panel panel-pad">
      <div class="skeleton sk-line w40"></div>
      <div class="skeleton sk-line w80"></div>
      <div class="skeleton sk-line w60"></div>
    </div>

    <div v-else-if="!resumes.length" class="empty">
      <div class="empty-title">简历库还是空的</div>
      <div class="empty-desc">上传一份 PDF 简历，或直接把简历文字粘贴进来。系统会提取技能与证据句，并生成可校对的结构化版本。</div>
      <button class="btn btn-primary" @click="openAdd"><Plus :size="15" />添加第一份简历</button>
    </div>

    <div v-else class="resume-layout">
      <aside class="resume-side panel">
        <div class="side-head">我的简历版本 <span class="mono">{{ resumes.length }}</span></div>
        <button
          v-for="r in resumes"
          :key="r.id"
          class="resume-item"
          :class="{ active: selectedId === r.id }"
          @click="selectResume(r.id)"
        >
          <span class="ri-icon"><FileText :size="16" :stroke-width="1.7" /></span>
          <span class="ri-main">
            <strong>{{ r.title }}</strong>
            <small>
              v{{ r.versionNo }}
              <i v-if="r.isDefault" class="default-mark">默认</i>
              · {{ r.skills?.length || 0 }} 项技能
            </small>
            <small class="ri-date">{{ fmtDate(r.updatedAt || r.createdAt) }} 更新</small>
          </span>
        </button>
      </aside>

      <section class="resume-main">
        <div v-if="detailLoading" class="panel panel-pad">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w80 mt-16"></div>
          <div class="skeleton sk-line w60"></div>
          <div class="skeleton sk-line w80"></div>
        </div>

        <template v-else-if="detail">
          <div class="panel panel-pad">
            <div class="rm-head">
              <div class="rm-title-wrap">
                <template v-if="!editMode">
                  <h2 class="rm-title">{{ detail.title }}</h2>
                  <div class="rm-meta">
                    <span class="tag tag-ghost">v{{ detail.versionNo }}</span>
                    <span v-if="detail.isDefault" class="tag tone-green">默认简历</span>
                    <span v-if="detail.originalFileName" class="muted small">来源：{{ detail.originalFileName }}</span>
                    <span class="muted small">更新于 {{ fmtDateTime(detail.updatedAt || detail.createdAt) }}</span>
                  </div>
                </template>
                <template v-else>
                  <div class="edit-head">
                    <label class="inline-field">
                      <span>简历标题</span>
                      <el-input v-model.trim="editForm.title" style="width: 280px" />
                    </label>
                    <span class="save-note">保存后将生成 v{{ (detail.versionNo || 1) + 1 }}，原 v{{ detail.versionNo }} 保持不变。</span>
                  </div>
                </template>
              </div>
              <div class="rm-actions">
                <template v-if="!editMode">
                  <button v-if="!detail.isDefault" class="btn btn-ghost btn-sm" @click="makeDefault">设为默认</button>
                  <button class="btn btn-ghost btn-sm" @click="enterEdit"><Pencil :size="13" />编辑并另存新版本</button>
                  <button class="btn btn-danger btn-sm" @click="removeResume"><Trash2 :size="13" />删除</button>
                </template>
                <template v-else>
                  <button class="btn btn-ghost btn-sm" :disabled="saving" @click="cancelEdit">取消</button>
                  <button class="btn btn-primary btn-sm" :disabled="saving" @click="saveVersion">{{ saving ? '保存中…' : '另存为新版本' }}</button>
                </template>
              </div>
            </div>

            <!-- 查看模式 -->
            <template v-if="!editMode">
              <div v-if="parsed.summary" class="summary-block">
                <span class="block-label">候选人概述</span>
                <p>{{ parsed.summary }}</p>
              </div>

              <div class="resume-sections">
                <div class="rs-block">
                  <h4 class="rs-label">教育背景</h4>
                  <p class="rs-text">{{ parsed.education || '尚未填写，可点击“编辑并另存新版本”补充。' }}</p>
                </div>
                <div class="rs-block">
                  <h4 class="rs-label">实习 / 工作经历</h4>
                  <p class="rs-text">{{ parsed.experiences || '尚未填写，可点击“编辑并另存新版本”补充。' }}</p>
                </div>
                <div class="rs-block">
                  <h4 class="rs-label">项目经历</h4>
                  <p class="rs-text">{{ parsed.projects || '尚未填写，可点击“编辑并另存新版本”补充。' }}</p>
                </div>
              </div>

              <div class="skills-block">
                <div class="skills-head">
                  <h4 class="rs-label" style="margin: 0">提取到的技能与原文证据</h4>
                  <span class="muted small">{{ detail.skills?.length || 0 }} 项 · 技能会用于要求归一化与缺口统计</span>
                </div>
                <div v-if="!detail.skills?.length" class="muted small">暂未提取到技能，可编辑简历后重新保存。</div>
                <div v-else class="skill-list">
                  <div v-for="s in detail.skills" :key="s.id" class="skill-row">
                    <span class="skill-name mono">{{ s.skillName || s.rawName }}</span>
                    <span class="skill-ev">{{ s.evidenceText || '（未附证据句）' }}</span>
                  </div>
                </div>
              </div>

              <details class="raw-details">
                <summary>查看简历原文（{{ detail.rawText?.length || 0 }} 字）</summary>
                <pre class="raw-pre">{{ detail.rawText }}</pre>
              </details>
            </template>

            <!-- 编辑模式 -->
            <template v-else>
              <div class="edit-note">结构化内容可自由修订；保存时会以新版本落库，不会改动原版本。技能按“技能名 | 证据句”每行一条填写。</div>
              <div class="edit-form">
                <label class="field">
                  <span>候选人概述</span>
                  <el-input v-model="editForm.summary" type="textarea" :rows="2" placeholder="不超过 80 字的能力概述" />
                </label>
                <label class="field">
                  <span>教育背景</span>
                  <el-input v-model="editForm.education" type="textarea" :rows="3" />
                </label>
                <label class="field">
                  <span>实习 / 工作经历</span>
                  <el-input v-model="editForm.experiences" type="textarea" :rows="6" />
                </label>
                <label class="field">
                  <span>项目经历</span>
                  <el-input v-model="editForm.projects" type="textarea" :rows="7" />
                </label>
                <label class="field">
                  <span>技能与证据</span>
                  <el-input v-model="editForm.skillsText" type="textarea" :rows="6" placeholder="Java | 熟悉 Java 基础与面向对象设计..." />
                  <small class="field-hint">每行一条：技能名 | 证据句。证据句建议直接摘自简历原文，匹配时更容易通过回验。</small>
                </label>
              </div>
            </template>
          </div>
        </template>
      </section>
    </div>

    <el-dialog v-model="addDialog" title="添加简历" width="600px" :close-on-click-modal="!submitting">
      <div class="add-tabs">
        <button type="button" class="add-tab" :class="{ active: addMode === 'paste' }" @click="addMode = 'paste'">粘贴文本</button>
        <button type="button" class="add-tab" :class="{ active: addMode === 'upload' }" @click="addMode = 'upload'">上传 PDF</button>
      </div>
      <div v-if="addMode === 'paste'">
        <label class="field">
          <span>简历标题</span>
          <el-input v-model.trim="addForm.title" placeholder="例如：Java 后端实习-主简历" :disabled="submitting" />
        </label>
        <label class="field">
          <span>简历文本</span>
          <el-input
            v-model="addForm.rawText"
            type="textarea"
            :rows="12"
            placeholder="粘贴简历全文：教育背景、实习经历、项目经历、专业技能等。文本越完整，提取的技能与证据越准确。"
            :disabled="submitting"
          />
          <small class="field-hint">至少 20 字。建议保留分节标题（教育背景 / 实习经历 / 项目经历 / 专业技能），便于结构化。</small>
        </label>
      </div>
      <div v-else>
        <label class="field">
          <span>简历标题（可选）</span>
          <el-input v-model.trim="uploadTitle" placeholder="不填则使用文件名" :disabled="submitting" />
        </label>
        <div
          class="drop-zone"
          :class="{ dragging: dragging, hasfile: !!file }"
          @click="fileInput?.click()"
          @dragover.prevent="dragging = true"
          @dragleave.prevent="dragging = false"
          @drop.prevent="onDrop"
        >
          <input ref="fileInput" type="file" accept=".pdf,application/pdf" class="hidden-input" @change="onFileChange" />
          <template v-if="!file">
            <Upload :size="22" class="muted" />
            <div class="dz-title">点击选择 PDF 文件，或拖拽到这里</div>
            <div class="dz-desc">仅支持文字版 PDF，大小不超过 10MB；扫描件请改用“粘贴文本”。</div>
          </template>
          <template v-else>
            <FileText :size="22" class="dz-file-icon" />
            <div class="dz-title">{{ file.name }}</div>
            <div class="dz-desc">{{ fileSizeText(file.size) }} · 点击可重新选择</div>
          </template>
        </div>
      </div>
      <p v-if="addError" class="form-error">{{ addError }}</p>
      <div class="dialog-actions">
        <button class="btn btn-ghost" :disabled="submitting" @click="addDialog = false">取消</button>
        <button class="btn btn-primary" :disabled="submitting" @click="submitAdd">
          {{ submitting ? (addMode === 'upload' ? '正在提取并解析简历…' : '正在解析简历…') : '解析并保存' }}
        </button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Upload, FileText, Pencil, Trash2 } from 'lucide-vue-next'
import { resumeApi, showError } from '../api'
import { fmtDate, fmtDateTime, fileSizeText } from '../utils/format'

const resumes = ref([])
const listLoading = ref(true)
const selectedId = ref(null)
const detail = ref(null)
const detailLoading = ref(false)
const editMode = ref(false)
const saving = ref(false)
const editForm = reactive({ title: '', summary: '', education: '', experiences: '', projects: '', skillsText: '' })

const addDialog = ref(false)
const addMode = ref('paste')
const addForm = reactive({ title: '', rawText: '' })
const uploadTitle = ref('')
const file = ref(null)
const fileInput = ref(null)
const dragging = ref(false)
const submitting = ref(false)
const addError = ref('')

const parsed = computed(() => detail.value?.parsed || {})

async function reloadList(preferId) {
  const list = await resumeApi.list()
  resumes.value = list
  const targetId = preferId
    || (selectedId.value && list.some((r) => r.id === selectedId.value) ? selectedId.value : null)
    || list.find((r) => r.isDefault)?.id
    || list[0]?.id
  if (targetId) {
    await selectResume(targetId)
  } else {
    selectedId.value = null
    detail.value = null
  }
}

async function selectResume(id) {
  selectedId.value = id
  editMode.value = false
  detailLoading.value = true
  try {
    detail.value = await resumeApi.detail(id)
  } catch (e) {
    showError(e)
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

function openAdd() {
  addMode.value = 'paste'
  addForm.title = ''
  addForm.rawText = ''
  uploadTitle.value = ''
  file.value = null
  addError.value = ''
  addDialog.value = true
}

function onFileChange(e) {
  const f = e.target.files?.[0]
  if (f) file.value = f
  e.target.value = ''
}

function onDrop(e) {
  dragging.value = false
  const f = e.dataTransfer?.files?.[0]
  if (!f) return
  if (!/\.pdf$/i.test(f.name)) {
    addError.value = '仅支持 PDF 文件'
    return
  }
  file.value = f
}

async function submitAdd() {
  addError.value = ''
  if (addMode.value === 'paste') {
    if (!addForm.title) {
      addError.value = '请填写简历标题'
      return
    }
    if (addForm.rawText.trim().length < 20) {
      addError.value = '简历文本至少 20 字，请粘贴更完整的内容'
      return
    }
    submitting.value = true
    try {
      const created = await resumeApi.createText({ title: addForm.title, rawText: addForm.rawText.trim() })
      addDialog.value = false
      ElMessage.success('简历已解析，可继续校对内容')
      await reloadList(created.id)
    } catch (e) {
      addError.value = e.message || '解析失败，请稍后重试'
    } finally {
      submitting.value = false
    }
  } else {
    if (!file.value) {
      addError.value = '请选择一个 PDF 文件'
      return
    }
    submitting.value = true
    try {
      const fd = new FormData()
      fd.append('file', file.value)
      if (uploadTitle.value) fd.append('title', uploadTitle.value)
      const created = await resumeApi.upload(fd)
      addDialog.value = false
      ElMessage.success('PDF 已上传并解析，可继续校对内容')
      await reloadList(created.id)
    } catch (e) {
      addError.value = e.message || '上传失败，请稍后重试'
    } finally {
      submitting.value = false
    }
  }
}

function enterEdit() {
  const p = parsed.value || {}
  Object.assign(editForm, {
    title: detail.value.title || '',
    summary: p.summary || '',
    education: p.education || '',
    experiences: p.experiences || '',
    projects: p.projects || '',
    skillsText: (detail.value.skills || [])
      .map((s) => `${s.skillName || s.rawName}${s.evidenceText ? ' | ' + s.evidenceText : ''}`)
      .join('\n')
  })
  editMode.value = true
}

function cancelEdit() {
  editMode.value = false
}

function parseSkillsText(text) {
  return (text || '')
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
    .map((line) => {
      const idx = line.indexOf('|')
      if (idx < 0) return { name: line, evidence: '' }
      return { name: line.slice(0, idx).trim(), evidence: line.slice(idx + 1).trim() }
    })
    .filter((s) => s.name)
}

async function saveVersion() {
  if (!editForm.title) {
    ElMessage.warning('请填写简历标题')
    return
  }
  const skills = parseSkillsText(editForm.skillsText)
  if (!skills.length) {
    ElMessage.warning('至少保留一项技能')
    return
  }
  saving.value = true
  try {
    const created = await resumeApi.newVersion(selectedId.value, {
      title: editForm.title,
      summary: editForm.summary,
      education: editForm.education,
      experiences: editForm.experiences,
      projects: editForm.projects,
      skills
    })
    editMode.value = false
    ElMessage.success(`已另存为 v${created.versionNo}，原版本保持不变`)
    await reloadList(created.id)
  } catch (e) {
    showError(e)
  } finally {
    saving.value = false
  }
}

async function makeDefault() {
  try {
    await resumeApi.setDefault(selectedId.value)
    ElMessage.success('已设为默认简历，后续匹配将优先使用')
    await reloadList(selectedId.value)
  } catch (e) {
    showError(e)
  }
}

async function removeResume() {
  try {
    await ElMessageBox.confirm(
      '删除后该简历版本无法恢复；与该版本关联的匹配分析记录也会一并删除，投递记录中的简历绑定会被清空。',
      `删除「${detail.value.title}」v${detail.value.versionNo}`,
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    await resumeApi.remove(selectedId.value)
    ElMessage.success('简历版本已删除')
    selectedId.value = null
    await reloadList()
  } catch (e) {
    showError(e)
  }
}

onMounted(async () => {
  try {
    await reloadList()
  } catch (e) {
    showError(e)
  } finally {
    listLoading.value = false
  }
})
</script>

<style scoped>
.resume-layout { display: grid; grid-template-columns: 270px minmax(0, 1fr); gap: 18px; align-items: start; }
.resume-side { overflow: hidden; }
.side-head { padding: 14px 16px; font-size: 12px; color: var(--muted); border-bottom: 1px solid var(--line-2); display: flex; justify-content: space-between; letter-spacing: .04em; }
.resume-item {
  display: flex; gap: 10px; width: 100%; padding: 13px 14px; background: transparent; border: none;
  border-bottom: 1px solid var(--line-2); border-left: 3px solid transparent; text-align: left;
  font-family: inherit; color: inherit; cursor: pointer; transition: background .14s;
}
.resume-item:last-child { border-bottom: none; }
.resume-item:hover { background: #FAF6EE; }
.resume-item.active { background: #F7F2E7; border-left-color: var(--pine); }
.ri-icon { color: var(--muted); margin-top: 2px; flex-shrink: 0; }
.resume-item.active .ri-icon { color: var(--pine); }
.ri-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 1px; }
.ri-main strong { font-size: 13px; font-weight: 500; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.ri-main small { font-size: 11.5px; color: var(--muted); }
.ri-date { color: var(--faint) !important; }
.default-mark { font-style: normal; color: var(--pine); background: var(--pine-soft); padding: 0 5px; border-radius: 3px; margin-left: 2px; }

.rm-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; flex-wrap: wrap; padding-bottom: 16px; border-bottom: 1px solid var(--line-2); margin-bottom: 18px; }
.rm-title-wrap { min-width: 0; flex: 1; }
.rm-title { font-family: var(--serif); font-size: 22px; font-weight: 600; color: var(--ink); line-height: 1.35; }
.rm-meta { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 7px; }
.rm-actions { display: flex; gap: 6px; flex-wrap: wrap; }
.edit-head { display: flex; flex-direction: column; gap: 8px; }
.inline-field { display: flex; align-items: center; gap: 10px; font-size: 13px; color: var(--ink-2); flex-wrap: wrap; }
.save-note { font-size: 12px; color: var(--amber); }

.summary-block { background: #F8F4EB; border-left: 2px solid var(--pine); border-radius: 0 8px 8px 0; padding: 12px 16px; margin-bottom: 20px; }
.block-label { display: block; font-size: 11px; color: var(--faint); letter-spacing: .08em; margin-bottom: 4px; }
.summary-block p { font-size: 13.5px; color: var(--ink-2); line-height: 1.75; }

.resume-sections { display: grid; grid-template-columns: 1fr; gap: 18px; }
.rs-block { display: grid; grid-template-columns: 116px minmax(0, 1fr); gap: 12px; align-items: start; }
.rs-label { font-family: var(--serif); font-size: 13px; font-weight: 600; color: var(--ink); letter-spacing: .04em; padding-top: 2px; }
.rs-text { font-size: 13px; line-height: 1.9; color: var(--ink-2); white-space: pre-line; margin: 0; }

.skills-block { margin-top: 22px; padding-top: 18px; border-top: 1px solid var(--line-2); }
.skills-head { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 10px; flex-wrap: wrap; }
.skill-list { display: flex; flex-direction: column; }
.skill-row { display: flex; gap: 12px; padding: 7px 0; border-top: 1px dashed var(--line-2); align-items: baseline; }
.skill-row:first-child { border-top: none; }
.skill-name { display: inline-block; flex-shrink: 0; min-width: 88px; font-size: 12px; color: var(--pine-dark); background: var(--pine-soft); padding: 1px 8px; border-radius: 4px; font-weight: 500; }
.skill-ev { font-size: 12px; color: var(--muted); line-height: 1.7; }

.raw-details { margin-top: 20px; border-top: 1px solid var(--line-2); padding-top: 12px; }
.raw-details summary { font-size: 12.5px; color: var(--muted); cursor: pointer; user-select: none; }
.raw-details summary:hover { color: var(--pine); }
.raw-pre { margin: 12px 0 0; white-space: pre-wrap; word-break: break-word; font-family: var(--sans); font-size: 12.5px; line-height: 1.9; color: var(--ink-2); background: #FAF6EE; border: 1px solid var(--line-2); border-radius: 8px; padding: 14px 16px; max-height: 360px; overflow: auto; }

.edit-note { font-size: 12px; color: var(--muted); background: #F8F4EB; padding: 9px 12px; border-radius: 7px; margin-bottom: 16px; line-height: 1.7; }
.edit-form .field { display: block; margin-bottom: 14px; }
.edit-form .field > span { display: block; font-size: 12.5px; color: var(--ink-2); margin-bottom: 5px; font-weight: 500; }
.field-hint { display: block; font-size: 11.5px; color: var(--faint); margin-top: 5px; line-height: 1.65; }

.add-tabs { display: flex; gap: 22px; border-bottom: 1px solid var(--line); margin-bottom: 18px; }
.add-tab { background: none; border: none; padding: 0 0 8px; font-family: var(--serif); font-size: 14px; color: var(--muted); cursor: pointer; border-bottom: 2px solid transparent; margin-bottom: -1px; }
.add-tab.active { color: var(--ink); border-bottom-color: var(--pine); font-weight: 600; }
.field { display: block; margin-bottom: 14px; }
.field > span { display: block; font-size: 12.5px; color: var(--ink-2); margin-bottom: 6px; font-weight: 500; }
.drop-zone {
  border: 1px dashed var(--line); border-radius: 10px; padding: 30px 20px; text-align: center; cursor: pointer;
  background: #FAF7F0; display: flex; flex-direction: column; align-items: center; gap: 5px; transition: border-color .15s, background .15s;
}
.drop-zone:hover, .drop-zone.dragging { border-color: var(--pine); background: var(--pine-soft); }
.drop-zone.hasfile { border-style: solid; }
.dz-file-icon { color: var(--pine); }
.dz-title { font-size: 13.5px; color: var(--ink); font-weight: 500; word-break: break-all; }
.dz-desc { font-size: 11.5px; color: var(--muted); line-height: 1.65; }
.hidden-input { display: none; }
.form-error { font-size: 12.5px; color: var(--red); background: var(--red-soft); padding: 9px 12px; border-radius: 7px; margin: 4px 0 0; }
.dialog-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 8px; }

@media (max-width: 960px) {
  .resume-layout { grid-template-columns: 1fr; }
  .resume-side { display: flex; overflow-x: auto; }
  .side-head { display: none; }
  .resume-item { min-width: 200px; border-bottom: none; border-right: 1px solid var(--line-2); border-left: none; border-top: 3px solid transparent; }
  .resume-item.active { border-left: none; border-top-color: var(--pine); }
}
@media (max-width: 640px) {
  .rs-block { grid-template-columns: 1fr; gap: 4px; }
  .skill-row { flex-direction: column; gap: 4px; }
}
</style>
