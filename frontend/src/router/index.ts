import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import BasicLayout from '@/layouts/BasicLayout.vue'
import { getToken } from '@/utils/auth'
import { useUserStore } from '@/stores/user'

// 扩展路由 meta 类型，保证模板 / 守卫中的类型安全
declare module 'vue-router' {
  interface RouteMeta {
    /** 页面标题 */
    title?: string
    /** 是否需要登录，默认 true */
    requiresAuth?: boolean
    /** 访问该路由所需的权限码，缺省表示登录即可访问 */
    permission?: string
  }
}

/** 无需登录即可访问的白名单 */
const WHITE_LIST = ['/login', '/404']

const routes: RouteRecordRaw[] = [
  {
    // 公开查看端：无需登录（分享链接访问），使用独立的 axios 实例，不参与登录守卫
    path: '/view/:token',
    name: 'viewPage',
    component: () => import('@/views/ViewPageView.vue'),
    meta: { title: '页面查看', requiresAuth: false },
  },
  {
    // 大屏预览：登录态，但放在 BasicLayout 之外以隐藏左侧菜单
    path: '/screen/:pageId',
    name: 'screen',
    component: () => import('@/views/ScreenView.vue'),
    meta: { title: '大屏预览', permission: 'page:list' },
  },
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
        // 工作台对所有已登录用户开放，不加权限码，避免无权限用户被反复重定向
        meta: { title: '工作台' },
      },
      {
        path: 'datasource',
        name: 'datasource',
        component: () => import('@/views/DatasourceView.vue'),
        meta: { title: '数据源管理', permission: 'datasource:list' },
      },
      {
        path: 'dataset',
        name: 'dataset',
        component: () => import('@/views/DatasetView.vue'),
        meta: { title: '数据集', permission: 'dataset:list' },
      },
      {
        // id 为 new 表示新建
        path: 'dataset/:id/edit',
        name: 'datasetEdit',
        component: () => import('@/views/DatasetEditView.vue'),
        meta: { title: '数据集编辑', permission: 'dataset:list' },
      },
      {
        path: 'page',
        name: 'pageList',
        component: () => import('@/views/PageView.vue'),
        meta: { title: '页面列表', permission: 'page:list' },
      },
      {
        // id 为 new 表示新建设计
        path: 'designer/:id',
        name: 'designer',
        component: () => import('@/views/DesignerView.vue'),
        meta: { title: '可视化设计器', permission: 'page:list' },
      },
      {
        // 只读预览
        path: 'designer/:id/preview',
        name: 'designerPreview',
        component: () => import('@/views/DesignerPreviewView.vue'),
        meta: { title: '页面预览', permission: 'page:list' },
      },
      {
        // 历史菜单「页面设计」指向 /project，统一重定向到页面列表
        path: 'project',
        name: 'project',
        redirect: '/page',
      },
      {
        path: 'template',
        name: 'template',
        component: () => import('@/views/TemplateMarketView.vue'),
        meta: { title: '模板市场', permission: 'template:list' },
      },
      {
        path: 'system/log',
        name: 'systemLog',
        component: () => import('@/views/SystemLogView.vue'),
        meta: { title: '日志管理', permission: 'system:log:list' },
      },
      {
        path: 'system/dict',
        name: 'systemDict',
        component: () => import('@/views/SystemDictView.vue'),
        meta: { title: '字典管理', permission: 'system:dict:list' },
      },
      {
        path: 'system/config',
        name: 'systemConfig',
        component: () => import('@/views/SystemConfigView.vue'),
        meta: { title: '参数配置', permission: 'system:config:list' },
      },
      {
        path: 'system/user',
        name: 'systemUser',
        component: () => import('@/views/SystemUserView.vue'),
        meta: { title: '用户管理', permission: 'system:user:list' },
      },
      {
        path: 'system/role',
        name: 'systemRole',
        component: () => import('@/views/SystemRoleView.vue'),
        meta: { title: '角色管理', permission: 'system:role:list' },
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

/**
 * 全局前置守卫：
 * 1. 无 token 且非白名单 → /login?redirect=...
 * 2. 有 token 但内存中没有用户信息（例如刷新页面）→ 拉 /api/auth/me 恢复；失败清 token 跳登录
 * 3. 已登录访问 /login → /workbench
 * 4. 路由声明了 permission 但用户无权限 → 提示并回工作台
 */
router.beforeEach(async (to) => {
  const title = to.meta.title
  document.title = title ? `${title} - 低代码平台` : '低代码平台'

  // 白名单页面与显式声明 requiresAuth: false 的页面无需登录
  const isPublic = WHITE_LIST.includes(to.path) || to.meta.requiresAuth === false
  const token = getToken()

  // 公开路由（分享查看端 / 404）直接放行：即使本地残留过期 token 也不触发 /auth/me，
  // 否则 fetchMe 失败会把匿名访问者踢到登录页，破坏分享链接的语义
  if (isPublic && to.path !== '/login') {
    return true
  }

  if (!token) {
    return isPublic ? true : { path: '/login', query: { redirect: to.fullPath } }
  }

  // 已登录访问登录页：直接进入工作台
  if (to.path === '/login') {
    return { path: '/workbench' }
  }

  const userStore = useUserStore()

  // 登录后首次进入 / 刷新页面：拉取用户信息（含 permissions）
  if (!userStore.userInfo) {
    try {
      await userStore.fetchMe()
    } catch {
      userStore.logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  const permission = to.meta.permission
  if (permission && !userStore.can(permission)) {
    ElMessage.warning('无权限访问该页面，已返回工作台')
    return { path: '/workbench' }
  }

  return true
})

export default router
