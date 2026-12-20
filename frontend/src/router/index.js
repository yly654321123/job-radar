import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    redirect: '/workbench',
    children: [
      { path: 'workbench', name: 'workbench', component: () => import('../views/WorkbenchView.vue'), meta: { title: '工作台' } },
      { path: 'jobs', name: 'jobs', component: () => import('../views/JobsView.vue'), meta: { title: '岗位库' } },
      { path: 'jobs/:id', name: 'job-detail', component: () => import('../views/JobDetailView.vue'), meta: { title: '岗位详情' } },
      { path: 'resumes', name: 'resumes', component: () => import('../views/ResumesView.vue'), meta: { title: '简历库' } },
      { path: 'applications', name: 'applications', component: () => import('../views/BoardView.vue'), meta: { title: '投递看板' } },
      { path: 'interviews', name: 'interviews', component: () => import('../views/InterviewsView.vue'), meta: { title: '面试日程' } },
      { path: 'insights', name: 'insights', component: () => import('../views/InsightsView.vue'), meta: { title: '数据复盘' } },
      { path: 'settings', name: 'settings', component: () => import('../views/SettingsView.vue'), meta: { title: '设置' } },
      { path: 'admin', name: 'admin', component: () => import('../views/AdminView.vue'), meta: { title: '管理端', admin: true } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/workbench' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (auth.isLoggedIn && to.path === '/login') return '/workbench'
    return true
  }
  if (!auth.isLoggedIn) return '/login'
  if (to.meta.admin && !auth.isAdmin) return '/workbench'
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 岗位雷达` : '岗位雷达 · 求职作战工作台'
})

export default router
