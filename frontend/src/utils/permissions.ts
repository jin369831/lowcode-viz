/**
 * 权限与菜单过滤的纯函数（不依赖 Vue / Element Plus，便于单元测试）
 * 权限码来源：登录后 GET /api/auth/me 返回的 userInfo.permissions
 */

/** 判断是否拥有某个权限码 */
export function hasPerm(
  permissions: readonly string[] | null | undefined,
  perm: string,
): boolean {
  if (!perm) return true
  if (!permissions || permissions.length === 0) return false
  return permissions.includes(perm)
}

/** 判断是否拥有任意一个权限码 */
export function hasAnyPerm(
  permissions: readonly string[] | null | undefined,
  perms: readonly string[],
): boolean {
  if (perms.length === 0) return true
  return perms.some((perm) => hasPerm(permissions, perm))
}

/** 菜单节点：纯数据，图标用字符串名表示，由布局层映射为组件 */
export interface MenuNode {
  /** 路由地址（父级菜单可为分组路径） */
  path: string
  title: string
  /** 图标名，如 DataBoard */
  icon?: string
  /** 需要的权限码；缺省表示登录即可见 */
  permission?: string
  children?: MenuNode[]
}

/**
 * 按权限过滤菜单（递归，纯函数，不修改入参）
 * - 无 permission 的菜单对已登录用户可见；
 * - 子菜单被全部过滤掉时，父级分组菜单一并隐藏。
 */
export function filterMenus(
  menus: readonly MenuNode[],
  permissions: readonly string[] | null | undefined,
): MenuNode[] {
  const result: MenuNode[] = []
  for (const menu of menus) {
    if (menu.permission && !hasPerm(permissions, menu.permission)) {
      continue
    }
    if (menu.children && menu.children.length > 0) {
      const children = filterMenus(menu.children, permissions)
      // 分组下没有可见子项时不展示该分组
      if (children.length === 0) continue
      result.push({ ...menu, children })
      continue
    }
    result.push({ ...menu })
  }
  return result
}

/** 是否可见某个菜单（按路径查找，供测试与按钮级复用小工具） */
export function isMenuVisible(
  menus: readonly MenuNode[],
  permissions: readonly string[] | null | undefined,
  path: string,
): boolean {
  return filterMenus(menus, permissions).some(
    (menu) => menu.path === path || (menu.children ?? []).some((child) => child.path === path),
  )
}
