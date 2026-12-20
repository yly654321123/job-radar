<template>
  <div class="login-page">
    <section class="login-brand">
      <div class="lb-top">
        <div class="brand-mark"><Radar :size="22" :stroke-width="1.8" /></div>
        <span class="lb-wordmark">岗位雷达</span>
      </div>
      <div class="lb-main">
        <p class="lb-kicker">求职作战工作台</p>
        <h1 class="lb-title">把每一份 JD 拆成要求，<br />把每一段经历对上证据。</h1>
        <p class="lb-desc">面向大学生的求职投递追踪与简历匹配工具：从岗位解析、证据化匹配，到投递推进与面试准备，一条线走完。</p>
        <ol class="lb-steps">
          <li><span class="serif">01</span><div><strong>录入与解析</strong><small>粘贴 JD 与简历，拆出硬性要求和加分项</small></div></li>
          <li><span class="serif">02</span><div><strong>证据化匹配</strong><small>每条要求对应简历原文证据，缺口给建议</small></div></li>
          <li><span class="serif">03</span><div><strong>投递与面试</strong><small>看板推进状态，按缺口生成针对性题单</small></div></li>
        </ol>
      </div>
      <svg class="lb-deco" viewBox="0 0 240 240" fill="none" aria-hidden="true">
        <circle cx="210" cy="200" r="42" stroke="currentColor" stroke-width="1" />
        <circle cx="210" cy="200" r="86" stroke="currentColor" stroke-width="1" />
        <circle cx="210" cy="200" r="132" stroke="currentColor" stroke-width="1" />
        <circle cx="210" cy="200" r="178" stroke="currentColor" stroke-width="1" />
        <circle cx="210" cy="200" r="5" fill="currentColor" />
        <circle cx="122" cy="142" r="4" fill="currentColor" />
      </svg>
      <div class="lb-foot">岗位雷达 · 课程设计作品</div>
    </section>

    <section class="login-panel">
      <div class="login-box">
        <div class="login-tabs">
          <button type="button" class="login-tab" :class="{ active: mode === 'login' }" @click="switchMode('login')">登录</button>
          <button type="button" class="login-tab" :class="{ active: mode === 'register' }" @click="switchMode('register')">注册</button>
        </div>

        <h2 class="login-title">{{ mode === 'login' ? '继续你的求职推进' : '建立你的求职档案' }}</h2>
        <p class="login-sub">{{ mode === 'login' ? '登录后查看待跟进投递、匹配报告与面试安排。' : '30 秒完成注册，随后即可录入简历与目标岗位。' }}</p>

        <form class="login-form" @submit.prevent="submit">
          <label class="field">
            <span>用户名</span>
            <el-input v-model.trim="form.username" size="large" placeholder="3-20 位字母或数字" autocomplete="username" />
          </label>
          <label v-if="mode === 'register'" class="field">
            <span>昵称 <small>（可选）</small></span>
            <el-input v-model.trim="form.nickname" size="large" placeholder="希望我们怎么称呼你" />
          </label>
          <label class="field">
            <span>密码</span>
            <el-input v-model="form.password" size="large" type="password" show-password placeholder="至少 6 位" autocomplete="current-password" @keyup.enter="submit" />
          </label>

          <p v-if="error" class="form-error">{{ error }}</p>

          <button class="btn btn-primary btn-lg login-submit" type="submit" :disabled="loading">
            {{ loading ? '请稍候…' : mode === 'login' ? '进入工作台' : '注册并进入' }}
            <ArrowRight v-if="!loading" :size="16" />
          </button>
        </form>

        <div class="demo-box">
          <div>
            <strong>先用演示账号看看</strong>
            <small>已内置 5 个岗位、1 份简历与投递记录</small>
          </div>
          <button type="button" class="btn btn-ghost btn-sm" @click="fillDemo">填入 demo / demo123</button>
        </div>

        <p class="login-foot">继续即表示知悉：简历与 JD 内容仅用于生成匹配分析；配置 AI 时会先对手机号、邮箱等隐私信息做掩码。</p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Radar, ArrowRight } from 'lucide-vue-next'
import { authApi } from '../api'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()
const mode = ref('login')
const loading = ref(false)
const error = ref('')
const form = reactive({ username: '', password: '', nickname: '' })

function switchMode(m) {
  mode.value = m
  error.value = ''
}

function fillDemo() {
  mode.value = 'login'
  form.username = 'demo'
  form.password = 'demo123'
  error.value = ''
}

async function submit() {
  error.value = ''
  if (!form.username || !form.password) {
    error.value = '请输入用户名和密码'
    return
  }
  if (mode.value === 'register' && form.password.length < 6) {
    error.value = '密码至少 6 位'
    return
  }
  loading.value = true
  try {
    const payload = mode.value === 'login'
      ? await authApi.login({ username: form.username, password: form.password })
      : await authApi.register({ username: form.username, password: form.password, nickname: form.nickname })
    auth.setAuth(payload)
    ElMessage.success(mode.value === 'login' ? `欢迎回来，${auth.displayName}` : '注册成功，已为你建立档案')
    router.push('/workbench')
  } catch (e) {
    error.value = e.message || '操作失败，请稍后再试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: grid; grid-template-columns: minmax(420px, 1.05fr) minmax(420px, 1fr); background: var(--paper); }
.login-brand {
  position: relative; overflow: hidden;
  background: var(--sidebar); color: #EEF3EF;
  padding: 38px 52px 30px; display: flex; flex-direction: column;
}
.lb-top { display: flex; align-items: center; gap: 11px; }
.lb-top .brand-mark { background: #F3EDE0; color: #1C2A25; }
.lb-wordmark { font-family: var(--serif); font-size: 20px; font-weight: 600; letter-spacing: .12em; color: #F6F2E8; }
.lb-main { margin: auto 0; max-width: 520px; padding: 44px 0; position: relative; z-index: 1; }
.lb-kicker { font-size: 12px; letter-spacing: .2em; color: #C99A6E; margin-bottom: 20px; }
.lb-title { font-family: var(--serif); font-size: clamp(28px, 3.3vw, 42px); line-height: 1.45; font-weight: 600; color: #F7F3EA; letter-spacing: .02em; }
.lb-desc { color: #A9B8B0; font-size: 14px; line-height: 1.9; margin-top: 20px; max-width: 440px; }
.lb-steps { list-style: none; padding: 0; margin: 38px 0 0; display: flex; flex-direction: column; gap: 18px; }
.lb-steps li { display: flex; gap: 16px; align-items: flex-start; }
.lb-steps li > span { font-size: 13px; color: #C99A6E; border-top: 1px solid rgba(201, 154, 110, .55); padding-top: 7px; min-width: 28px; letter-spacing: .06em; }
.lb-steps strong { display: block; font-size: 14px; font-weight: 500; color: #F1F4F0; }
.lb-steps small { display: block; font-size: 12.5px; color: #97A9A0; margin-top: 3px; line-height: 1.6; }
.lb-deco { position: absolute; right: -62px; bottom: -70px; width: 380px; height: 380px; color: rgba(243, 237, 224, .12); pointer-events: none; }
.lb-foot { font-size: 11.5px; color: #788D83; letter-spacing: .06em; }

.login-panel { display: flex; align-items: center; justify-content: center; padding: 40px 28px; }
.login-box { width: 100%; max-width: 392px; }
.login-tabs { display: flex; gap: 24px; border-bottom: 1px solid var(--line); margin-bottom: 26px; }
.login-tab {
  background: none; border: none; padding: 0 0 9px; font-family: var(--serif); font-size: 15px; color: var(--muted);
  cursor: pointer; border-bottom: 2px solid transparent; margin-bottom: -1px; letter-spacing: .06em;
}
.login-tab.active { color: var(--ink); border-bottom-color: var(--pine); font-weight: 600; }
.login-title { font-family: var(--serif); font-size: 23px; font-weight: 600; letter-spacing: .02em; line-height: 1.4; }
.login-sub { font-size: 13px; color: var(--muted); margin-top: 8px; line-height: 1.7; }
.login-form { margin-top: 24px; }
.field { display: block; margin-bottom: 16px; }
.field > span { display: block; font-size: 12.5px; color: var(--ink-2); margin-bottom: 6px; font-weight: 500; }
.field small { color: var(--faint); font-weight: 400; }
.form-error { font-size: 12.5px; color: var(--red); background: var(--red-soft); padding: 8px 11px; border-radius: 7px; margin: 0 0 14px; }
.login-submit { width: 100%; margin-top: 4px; }
.demo-box {
  margin-top: 22px; padding: 13px 14px; border: 1px dashed var(--line); border-radius: 10px;
  display: flex; align-items: center; justify-content: space-between; gap: 12px; background: #FAF7F0;
}
.demo-box strong { display: block; font-size: 12.5px; font-weight: 500; color: var(--ink-2); }
.demo-box small { display: block; font-size: 11.5px; color: var(--muted); margin-top: 2px; line-height: 1.5; }
.login-foot { margin-top: 22px; font-size: 11.5px; color: var(--faint); line-height: 1.8; }

@media (max-width: 900px) {
  .login-page { grid-template-columns: 1fr; }
  .login-brand { padding: 26px 24px 22px; }
  .lb-main { padding: 28px 0 8px; }
  .lb-desc { margin-top: 14px; }
  .lb-steps { display: none; }
  .lb-deco { width: 240px; height: 240px; bottom: -60px; }
  .lb-foot { display: none; }
  .login-panel { align-items: flex-start; padding: 30px 22px 44px; }
}
</style>
