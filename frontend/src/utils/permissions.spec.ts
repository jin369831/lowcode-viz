import { describe, expect, it } from 'vitest'
import {
  filterMenus,
  hasAnyPerm,
  hasPerm,
  isMenuVisible,
  type MenuNode,
} from './permissions'
import { menuConfig } from '@/config/menu'

/** ADMIN 的全部权限码（契约第 5 节） */
const ADMIN_PERMISSIONS = [
  'workbench:view',
  'datasource:list',
  'datasource:add',
  'datasource:edit',
  'datasource:remove',
  'datasource:test',
  'dataset:list',
  'dataset:add',
  'dataset:edit',
  'dataset:remove',
  'page:list',
  'page:add',
  'page:edit',
  'page:remove',
  'page:publish',
  'designer:view',
  'template:list',
  'template:add',
  'template:edit',
  'template:remove',
  'system:user:list',
  'system:user:add',
  'system:user:edit',
  'system:user:remove',
  'system:user:resetPwd',
  'system:role:list',
  'system:role:add',
  'system:role:edit',
  'system:role:remove',
  'system:log:list',
  'system:log:remove',
  'system:dict:list',
  'system:dict:add',
  'system:dict:edit',
  'system:dict:remove',
  'system:config:list',
  'system:config:add',
  'system:config:edit',
  'system:config:remove',
  'system:menu:list',
]

/** DESIGNER 默认权限（契约第 5 节） */
const DESIGNER_PERMISSIONS = [
  'workbench:view',
  'datasource:list',
  'datasource:test',
  'dataset:list',
  'dataset:add',
  'dataset:edit',
  'dataset:remove',
  'page:list',
  'page:add',
  'page:edit',
  'page:remove',
  'page:publish',
  'designer:view',
  'template:list',
]

/** VIEWER 默认权限（契约第 5 节） */
const VIEWER_PERMISSIONS = ['workbench:view', 'page:list']

/** 取一级菜单路径，便于断言可见性 */
function topPaths(menus: MenuNode[]): string[] {
  return menus.map((menu) => menu.path)
}

describe('hasPerm', () => {
  it('命中权限码时返回 true', () => {
    expect(hasPerm(ADMIN_PERMISSIONS, 'system:user:list')).toBe(true)
  })

  it('未命中权限码时返回 false', () => {
    expect(hasPerm(VIEWER_PERMISSIONS, 'system:user:list')).toBe(false)
  })

  it('权限集合为空或未登录时返回 false', () => {
    expect(hasPerm([], 'datasource:list')).toBe(false)
    expect(hasPerm(undefined, 'datasource:list')).toBe(false)
    expect(hasPerm(null, 'datasource:list')).toBe(false)
  })

  it('权限码为空字符串时视为不需要权限', () => {
    expect(hasPerm([], '')).toBe(true)
  })
})

describe('hasAnyPerm', () => {
  it('拥有任意一个权限码即返回 true', () => {
    expect(hasAnyPerm(VIEWER_PERMISSIONS, ['page:list', 'system:user:list'])).toBe(
      true,
    )
  })

  it('一个都没有时返回 false', () => {
    expect(hasAnyPerm(VIEWER_PERMISSIONS, ['system:user:list', 'system:role:list'])).toBe(
      false,
    )
  })
})

describe('filterMenus', () => {
  const fixture: MenuNode[] = [
    { path: '/workbench', title: '工作台' },
    { path: '/datasource', title: '数据源', permission: 'datasource:list' },
    {
      path: '/system',
      title: '系统管理',
      children: [
        { path: '/system/user', title: '用户管理', permission: 'system:user:list' },
        { path: '/system/role', title: '角色管理', permission: 'system:role:list' },
      ],
    },
  ]

  it('过滤掉无权限的叶子菜单', () => {
    const result = filterMenus(fixture, ['datasource:list'])
    expect(topPaths(result)).toEqual(['/workbench', '/datasource'])
  })

  it('子菜单全部无权限时父级分组菜单一并隐藏', () => {
    const result = filterMenus(fixture, [])
    expect(topPaths(result)).toEqual(['/workbench'])
  })

  it('有子菜单权限时保留分组与可见子项', () => {
    const result = filterMenus(fixture, ['system:role:list'])
    const system = result.find((menu) => menu.path === '/system')
    expect(system?.children?.map((child) => child.path)).toEqual(['/system/role'])
  })

  it('不修改入参（纯函数）', () => {
    const snapshot = JSON.stringify(fixture)
    filterMenus(fixture, ['system:user:list'])
    expect(JSON.stringify(fixture)).toBe(snapshot)
  })
})

describe('菜单可见性（真实 menuConfig）', () => {
  it('ADMIN 可见全部一级菜单与五个系统管理子菜单', () => {
    const menus = filterMenus(menuConfig, ADMIN_PERMISSIONS)
    expect(topPaths(menus)).toEqual([
      '/workbench',
      '/datasource',
      '/dataset',
      '/page',
      '/template',
      '/system',
    ])
    const system = menus.find((menu) => menu.path === '/system')
    expect(system?.children?.map((child) => child.path)).toEqual([
      '/system/log',
      '/system/dict',
      '/system/config',
      '/system/user',
      '/system/role',
    ])
  })

  it('VIEWER 只可见工作台与页面设计', () => {
    const menus = filterMenus(menuConfig, VIEWER_PERMISSIONS)
    expect(topPaths(menus)).toEqual(['/workbench', '/page'])
    expect(menus.some((menu) => menu.path === '/system')).toBe(false)
  })

  it('DESIGNER 可见工作台、数据源、数据集、页面设计、模板市场，看不到系统管理', () => {
    const menus = filterMenus(menuConfig, DESIGNER_PERMISSIONS)
    expect(topPaths(menus)).toEqual([
      '/workbench',
      '/datasource',
      '/dataset',
      '/page',
      '/template',
    ])
  })

  it('未登录（无权限）时只保留无权限要求的菜单', () => {
    expect(topPaths(filterMenus(menuConfig, undefined))).toEqual(['/workbench'])
  })

  it('isMenuVisible 支持父级与子级路径', () => {
    expect(isMenuVisible(menuConfig, ADMIN_PERMISSIONS, '/system/user')).toBe(true)
    expect(isMenuVisible(menuConfig, VIEWER_PERMISSIONS, '/system/user')).toBe(false)
    expect(isMenuVisible(menuConfig, VIEWER_PERMISSIONS, '/page')).toBe(true)
  })
})
