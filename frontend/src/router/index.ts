import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import BasicLayout from '@/layouts/BasicLayout.vue'
import { getToken } from '@/utils/auth'

// 扩展路由 meta 类型，保证模板 / 守卫中的类型安全
declare module 'vue-router' {
  interface RouteMeta {
    /** 页面标题 */
    title?: string
    /** 是否需要登录，默认 true */
    requiresAuth?: boolean
  }
}

/** 无需登录即可访问的白名单 */
const WHITE_LIST = ['/login', '/404']

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录', requiresAuth: false },
  },
  {
    path: '/',
    component: BasicLayout,
    redirect: '/workbench',
    meta: { requiresAuth: true },
    children: [
      {
        path: 'workbench',
        name: 'workbench',
        component: () => import('@/views/WorkbenchView.vue'),
        meta: { title: '工作台' },
      },
      {
        path: 'datasource',
        name: 'datasource',
        component: () => import('@/views/PlaceholderView.vue'),
        meta: { title: '数据源' },
      },
      {
        path: 'dataset',
        name: 'dataset',
        component: () => import('@/views/PlaceholderView.vue'),
        meta: { title: '数据集' },
      },
      {
        path: 'designer',
        name: 'designer',
        component: () => import('@/views/PlaceholderView.vue'),
        meta: { title: '页面设计' },
      },
      {
        path: 'template',
        name: 'template',
        component: () => import('@/views/PlaceholderView.vue'),
        meta: { title: '模板市场' },
      },
      {
        path: 'system/user',
        name: 'systemUser',
        component: () => import('@/views/PlaceholderView.vue'),
        meta: { title: '系统用户' },
      },
    ],
  },
  {
    path: '/404',
    name: 'notFound',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { title: '页面不存在', requiresAuth: false },
  },
  // 兜底路由：未匹配的地址统一跳转 404
  {
    path: '/:pathMatch(.*)*',
    redirect: '/404',
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// 全局前置守卫：登录态校验 + 登录页反向跳转
router.beforeEach((to) => {
  const title = to.meta.title
  document.title = title ? `${title} - 低代码平台` : '低代码平台'

  // 白名单页面与显式声明 requiresAuth: false 的页面无需登录
  const isPublic = WHITE_LIST.includes(to.path) || to.meta.requiresAuth === false
  const token = getToken()

  if (!token && !isPublic) {
    // 未登录：记录来源地址，登录成功后回跳
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // 已登录访问登录页：直接进入工作台
  if (token && to.path === '/login') {
    return { path: '/workbench' }
  }

  return true
})

export default router
