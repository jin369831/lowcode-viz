import type { MenuNode } from '@/utils/permissions'

/**
 * 侧边菜单配置（与 docs/接口约定-P0一期.md 第 6 节「前端路由与菜单」一致）
 * 纯数据，不含组件引用，便于在单元测试中验证按权限过滤的结果。
 */
export const menuConfig: MenuNode[] = [
  { path: '/workbench', title: '工作台', icon: 'DataBoard' },
  { path: '/datasource', title: '数据源', icon: 'Collection', permission: 'datasource:list' },
  { path: '/dataset', title: '数据集', icon: 'Files', permission: 'dataset:list' },
  { path: '/page', title: '页面设计', icon: 'EditPen', permission: 'page:list' },
  { path: '/template', title: '模板市场', icon: 'Shop', permission: 'template:list' },
  {
    path: '/system',
    title: '系统管理',
    icon: 'Setting',
    children: [
      { path: '/system/log', title: '日志管理', permission: 'system:log:list' },
      { path: '/system/dict', title: '字典管理', permission: 'system:dict:list' },
      { path: '/system/config', title: '参数配置', permission: 'system:config:list' },
      { path: '/system/user', title: '用户管理', permission: 'system:user:list' },
      { path: '/system/role', title: '角色管理', permission: 'system:role:list' },
    ],
  },
]
