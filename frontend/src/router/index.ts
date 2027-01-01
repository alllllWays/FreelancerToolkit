import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'

import { tokenStorage } from '@/utils/tokenStorage'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/auth/LoginView.vue'),
    meta: { public: true, title: '登录' },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('@/views/auth/RegisterView.vue'),
    meta: { public: true, title: '注册' },
  },
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    children: [
      {
        path: '',
        name: 'dashboard',
        component: () => import('@/views/dashboard/DashboardView.vue'),
        meta: { title: '仪表盘' },
      },
      {
        path: 'clients',
        name: 'clients',
        component: () => import('@/views/clients/ClientListView.vue'),
        meta: { title: '客户管理' },
      },
      {
        path: 'projects',
        name: 'projects',
        component: () => import('@/views/projects/ProjectListView.vue'),
        meta: { title: '项目管理' },
      },
      {
        path: 'time-entries',
        name: 'time-entries',
        component: () => import('@/views/timeentries/TimeEntryListView.vue'),
        meta: { title: '时间记录' },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    redirect: '/',
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

/**
 * 登录守卫：非公开路由要求本地存在 Access Token，否则重定向 /login 并记录来路。
 * Token 是否真有效由后端判定，失效时拦截器会刷新或触发跳转。
 */
router.beforeEach((to) => {
  const isPublic = to.meta.public === true
  const hasToken = Boolean(tokenStorage.getAccessToken())

  if (!isPublic && !hasToken) {
    return { name: 'login', query: to.fullPath === '/' ? {} : { redirect: to.fullPath } }
  }
  if (isPublic && hasToken) {
    return { name: 'dashboard' }
  }
  return true
})

router.afterEach((to) => {
  const title = to.meta.title as string | undefined
  document.title = title ? `${title} - Freelancer Toolkit` : 'Freelancer Toolkit'
})

export default router
