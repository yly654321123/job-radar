<template>
  <div class="app-shell">
    <aside class="sidebar" :class="{ open: mobileOpen }">
      <div class="brand">
        <div class="brand-mark"><Radar :size="22" :stroke-width="1.8" /></div>
        <div>
          <div class="brand-name">岗位雷达</div>
          <div class="brand-sub">求职作战工作台</div>
        </div>
      </div>

      <nav class="nav">
        <div class="nav-group">日常推进</div>
        <router-link v-for="item in navDaily" :key="item.to" :to="item.to" class="nav-item" @click="mobileOpen = false">
          <component :is="item.icon" :size="17" :stroke-width="1.8" />
          <span>{{ item.label }}</span>
          <span v-if="item.to === '/applications' && todoCount > 0" class="nav-badge">{{ todoCount }}</span>
        </router-link>
        <div class="nav-group">求职资料</div>
        <router-link v-for="item in navDocs" :key="item.to" :to="item.to" class="nav-item" @click="mobileOpen = false">
          <component :is="item.icon" :size="17" :stroke-width="1.8" />
          <span>{{ item.label }}</span>
        </router-link>
        <template v-if="auth.isAdmin">
          <div class="nav-group">系统</div>
          <router-link to="/admin" class="nav-item" @click="mobileOpen = false">
            <Shield :size="17" :stroke-width="1.8" />
            <span>管理端</span>
          </router-link>
        </template>
      </nav>

      <div class="sidebar-foot">
        <router-link to="/settings" class="side-user" @click="mobileOpen = false">
          <span class="avatar">{{ initial }}</span>
          <span class="side-user-text">
            <strong>{{ auth.displayName }}</strong>
            <small>{{ auth.user?.targetRole || '未设置目标岗位' }}</small>
          </span>
          <Settings :size="16" class="side-gear" />
        </router-link>
      </div>
    </aside>
    <div v-if="mobileOpen" class="sidebar-mask" @click="mobileOpen = false"></div>

    <div class="main">
      <header class="topbar">
        <button class="icon-btn only-mobile" aria-label="打开菜单" @click="mobileOpen = true">
          <Menu :size="19" />
        </button>
        <div class="topbar-left">
          <span class="topbar-date">{{ todayText }}</span>
          <span class="topbar-dot">·</span>
          <span class="topbar-target">{{ auth.user?.targetRole || '尚未设置目标岗位' }}{{ auth.user?.targetCity ? ' / ' + auth.user.targetCity : '' }}</span>
        </div>
        <div class="topbar-right">
          <router-link to="/settings" class="topbar-user">
            <span class="avatar avatar-sm">{{ initial }}</span>
            <span>{{ auth.displayName }}</span>
          </router-link>
          <button class="icon-btn" title="退出登录" @click="onLogout"><LogOut :size="17" /></button>
        </div>
      </header>
      <main class="page-wrap">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Home, Layers, Calendar, Briefcase, FileText, TrendingUp, Settings, Shield, LogOut, Menu, Radar
} from 'lucide-vue-next'
import { useAuthStore } from '../stores/auth'
import { dashboardApi } from '../api'

const auth = useAuthStore()
const router = useRouter()
const mobileOpen = ref(false)
const todoCount = ref(0)

const navDaily = [
  { to: '/workbench', label: '工作台', icon: Home },
  { to: '/applications', label: '投递看板', icon: Layers },
  { to: '/interviews', label: '面试日程', icon: Calendar },
  { to: '/insights', label: '数据复盘', icon: TrendingUp }
]
const navDocs = [
  { to: '/jobs', label: '岗位库', icon: Briefcase },
  { to: '/resumes', label: '简历库', icon: FileText }
]

const initial = computed(() => (auth.displayName || '我').trim().slice(0, 1).toUpperCase())
const todayText = computed(() => {
  const d = new Date()
  const wd = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
  return `${d.getMonth() + 1}月${d.getDate()}日 ${wd}`
})

function onLogout() {
  auth.logout()
  router.push('/login')
}

onMounted(async () => {
  if (!auth.user) auth.refreshMe()
  try {
    const data = await dashboardApi.workbench()
    todoCount.value = (data.followUps || []).length
  } catch (e) {
    // 侧栏角标失败不影响页面
  }
})
</script>
