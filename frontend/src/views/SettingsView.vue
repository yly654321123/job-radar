<template>
  <div class="settings-page">
    <div class="page-head">
      <div>
        <h1 class="page-title">设置</h1>
        <p class="page-desc">完善求职目标后，顶栏和工作台的提醒会更有针对性；这些信息只保存在你自己的账号下。</p>
      </div>
    </div>

    <div class="settings-grid">
      <section class="panel panel-pad">
        <div class="panel-head">
          <h2 class="panel-title">个人资料与求职目标</h2>
        </div>

        <div v-if="loading" class="loading-box">
          <div class="skeleton sk-line w40"></div>
          <div class="skeleton sk-line w80"></div>
          <div class="skeleton sk-line w60"></div>
        </div>

        <template v-else>
          <div class="form-grid">
            <label class="field">
              <span>昵称</span>
              <el-input v-model.trim="form.nickname" maxlength="30" placeholder="希望别人怎么称呼你" />
            </label>
            <label class="field">
              <span>邮箱</span>
              <el-input v-model.trim="form.email" maxlength="80" placeholder="用于接收面试提醒（选填）" />
            </label>
            <label class="field">
              <span>目标岗位</span>
              <el-input v-model.trim="form.targetRole" maxlength="60" placeholder="例如：Java 后端开发工程师" />
            </label>
            <label class="field">
              <span>目标城市</span>
              <el-input v-model.trim="form.targetCity" maxlength="40" placeholder="例如：杭州 / 上海" />
            </label>
            <div class="field span-2">
              <span>期望月薪（元）</span>
              <div class="salary-inputs">
                <el-input v-model="form.expectedSalaryMin" type="number" placeholder="最低，例如 12000" />
                <span class="muted">至</span>
                <el-input v-model="form.expectedSalaryMax" type="number" placeholder="最高，例如 18000" />
              </div>
              <small class="field-hint">填写后会显示在岗位详情中，方便和 JD 给出的范围对照（选填）。</small>
            </div>
          </div>

          <p v-if="formError" class="form-error">{{ formError }}</p>

          <div class="form-actions">
            <button class="btn btn-ghost" :disabled="saving" @click="resetForm">还原</button>
            <button class="btn btn-primary" :disabled="saving" @click="save"><Save :size="15" />{{ saving ? '保存中…' : '保存修改' }}</button>
          </div>
        </template>
      </section>

      <div class="side-col">
        <section class="panel panel-pad">
          <div class="panel-head">
            <h2 class="panel-title">账号信息</h2>
          </div>
          <dl class="info-list">
            <div class="info-row">
              <dt>用户名</dt>
              <dd class="mono">{{ user?.username || '—' }}</dd>
            </div>
            <div class="info-row">
              <dt>账号角色</dt>
              <dd><span class="tag" :class="user?.role === 'ADMIN' ? 'tone-violet' : 'tone-sand'">{{ user?.role === 'ADMIN' ? '管理员' : '普通用户' }}</span></dd>
            </div>
            <div class="info-row">
              <dt>注册时间</dt>
              <dd class="mono">{{ fmtDateTime(user?.createdAt) }}</dd>
            </div>
            <div class="info-row">
              <dt>当前简历</dt>
              <dd><router-link to="/resumes" class="panel-link">前往简历库管理<ChevronRight :size="13" /></router-link></dd>
            </div>
          </dl>
          <p class="panel-note">演示账号：<span class="mono">demo / demo123</span>；管理员账号：<span class="mono">admin / admin123</span>，可查看管理端的技能词典与 AI 调用日志。</p>
        </section>

        <section class="panel panel-pad mt-16">
          <div class="panel-head">
            <h2 class="panel-title">匹配分析引擎</h2>
          </div>
          <ul class="engine-list">
            <li>
              <strong>本地规则引擎（始终可用）</strong>
              <span>按标准技能词典与要求关键词对照简历原文，给出匹配、部分匹配或缺口，并截取证据句。演示与离线环境默认使用它。</span>
            </li>
            <li>
              <strong>AI 语义分析（默认关闭）</strong>
              <span>在后端配置大模型接口并开启 <span class="mono">AI_ENABLED</span> 后启用，只负责判断与给证据，最终分数仍由后端按权重计算。</span>
            </li>
            <li>
              <strong>结果一定会回验</strong>
              <span>AI 给出的证据句必须能在简历原文中定位，否则该条结果会自动降级并重新计分，避免“编造依据”。</span>
            </li>
          </ul>
        </section>

        <section v-if="auth.isAdmin" class="panel panel-pad mt-16">
          <div class="panel-head">
            <h2 class="panel-title">管理入口</h2>
          </div>
          <p class="panel-note" style="margin-top: 0">你是管理员，可以维护技能词典并查看 AI 调用日志。</p>
          <router-link to="/admin" class="btn btn-soft btn-sm mt-8"><Shield :size="14" />进入管理端</router-link>
        </section>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Save, ChevronRight, Shield } from 'lucide-vue-next'
import { authApi } from '../api'
import { useAuthStore } from '../stores/auth'
import { fmtDateTime } from '../utils/format'

const auth = useAuthStore()
const user = computed(() => auth.user)
const loading = ref(true)
const saving = ref(false)
const formError = ref('')

const form = reactive({
  nickname: '',
  email: '',
  targetRole: '',
  targetCity: '',
  expectedSalaryMin: '',
  expectedSalaryMax: ''
})

function fill(u) {
  if (!u) return
  form.nickname = u.nickname || ''
  form.email = u.email || ''
  form.targetRole = u.targetRole || ''
  form.targetCity = u.targetCity || ''
  form.expectedSalaryMin = u.expectedSalaryMin ?? ''
  form.expectedSalaryMax = u.expectedSalaryMax ?? ''
}

function resetForm() {
  fill(auth.user)
  formError.value = ''
}

function toNumberOrNull(v) {
  if (v === '' || v === null || v === undefined) return null
  const n = Number(v)
  return Number.isFinite(n) ? Math.round(n) : null
}

async function save() {
  formError.value = ''
  if (form.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) {
    formError.value = '邮箱格式看起来不太对，请检查一下'
    return
  }
  const min = toNumberOrNull(form.expectedSalaryMin)
  const max = toNumberOrNull(form.expectedSalaryMax)
  if ((min != null && min < 0) || (max != null && max < 0)) {
    formError.value = '期望薪资不能为负数'
    return
  }
  if (min != null && max != null && min > max) {
    formError.value = '期望薪资下限不能高于上限'
    return
  }
  saving.value = true
  try {
    const updated = await authApi.updateProfile({
      nickname: form.nickname,
      email: form.email,
      targetRole: form.targetRole,
      targetCity: form.targetCity,
      expectedSalaryMin: min == null ? '' : String(min),
      expectedSalaryMax: max == null ? '' : String(max)
    })
    auth.setUser(updated)
    fill(updated)
    ElMessage.success('资料已保存')
  } catch (e) {
    formError.value = e.message || '保存失败，请稍后再试'
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    const me = await auth.refreshMe()
    fill(me || auth.user)
  } catch (e) {
    fill(auth.user)
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.settings-grid { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr); gap: 18px; align-items: start; }
.side-col { min-width: 0; }
.loading-box { padding: 4px 0 10px; }
.form-actions { display: flex; justify-content: flex-end; gap: 10px; padding-top: 8px; margin-top: 4px; border-top: 1px solid var(--line-2); padding-top: 16px; }

.info-list { margin: 0; padding: 0; display: flex; flex-direction: column; }
.info-row { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding: 10px 0; border-top: 1px dashed var(--line-2); font-size: 13px; }
.info-row:first-child { border-top: none; padding-top: 2px; }
.info-row dt { color: var(--muted); flex-shrink: 0; }
.info-row dd { margin: 0; color: var(--ink); text-align: right; min-width: 0; }
.panel-note { font-size: 12px; color: var(--muted); line-height: 1.75; margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--line-2); }

.engine-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 14px; }
.engine-list li { display: flex; flex-direction: column; gap: 3px; padding-left: 12px; border-left: 2px solid var(--line); }
.engine-list strong { font-size: 13px; font-weight: 600; color: var(--ink); }
.engine-list span { font-size: 12px; color: var(--muted); line-height: 1.7; }

@media (max-width: 980px) {
  .settings-grid { grid-template-columns: 1fr; }
}
</style>
