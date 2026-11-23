/**
 * P0 一期接口契约类型（与 docs/接口约定-P0一期.md 逐字对应）
 * 约定：统一返回体 Result<T>；分页 {records,total,pageNum,pageSize}；时间 yyyy-MM-dd HH:mm:ss
 */

/** 后端统一返回体 */
export interface Result<T = unknown> {
  code: number
  message: string
  data: T
}

/** 分页返回体 */
export interface PageResult<T> {
  records: T[]
  total: number
  pageNum: number
  pageSize: number
}

/** 分页查询公共参数 */
export interface PageQuery {
  pageNum: number
  pageSize: number
}

/* ------------------------------- 认证 ------------------------------- */

/** 登录入参 */
export interface LoginPayload {
  username: string
  password: string
}

/** 当前登录用户信息（GET /api/auth/me） */
export interface UserInfo {
  id: number
  username: string
  nickname: string
  avatar: string | null
  /** 角色编码集合，如 ["ADMIN"] */
  roles: string[]
  /** 权限码集合，如 ["system:user:list"] */
  permissions: string[]
}

/** 登录返回 */
export interface LoginResult {
  token: string
  userInfo: UserInfo
}

/** 修改密码入参（PUT /api/auth/password） */
export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

/* ------------------------------- 角色 ------------------------------- */

/** 角色简要信息（下拉框 / 用户角色列） */
export interface RoleBrief {
  id: number
  code: string
  name: string
}

/** 角色完整信息 */
export interface RoleVO {
  id: number
  code: string
  name: string
  description: string | null
  /** 内置角色（ADMIN/DESIGNER/VIEWER）不可删除、不可改 code；后端返回 0/1，兼容布尔 */
  builtin: boolean | number
  status: number
  createTime: string
}

/** 新建角色入参 */
export interface RoleCreatePayload {
  code: string
  name: string
  description: string | null
}

/** 修改角色入参（code 不可改） */
export interface RoleUpdatePayload {
  name: string
  description: string | null
  status: number
}

/* ------------------------------- 用户 ------------------------------- */

/** 用户列表行数据 */
export interface UserVO {
  id: number
  username: string
  nickname: string
  email: string | null
  phone: string | null
  /** 0 停用 / 1 启用 */
  status: number
  lastLoginTime: string | null
  createTime: string
  roles: RoleBrief[]
}

/** 用户分页查询 */
export interface UserQuery extends PageQuery {
  keyword?: string
  status?: number
}

/** 新建用户入参 */
export interface UserCreatePayload {
  username: string
  nickname: string
  password: string
  email: string | null
  phone: string | null
  status: number
  roleIds: number[]
}

/** 修改用户入参（不含 username / password） */
export interface UserUpdatePayload {
  nickname: string
  email: string | null
  phone: string | null
  status: number
  roleIds: number[]
}

/* ------------------------------ 数据源 ------------------------------ */

/** 当前仅支持 MYSQL */
export type DataSourceType = 'MYSQL'

/** 数据源列表行数据 */
export interface DataSourceVO {
  id: number
  name: string
  type: DataSourceType
  host: string
  port: number
  databaseName: string
  username: string
  /** 连接池上限 */
  poolMax: number
  /** 连接超时（毫秒） */
  poolTimeout: number
  /** 0 停用 / 1 启用 */
  status: number
  remark: string | null
  /** 后端只返回是否已配置密码，永不返回明文/密文 */
  hasPassword: boolean
  lastCheckTime: string | null
  lastCheckOk: boolean | null
  createTime: string
  updateTime: string
}

/** 新建 / 修改数据源入参（password 为空表示不修改） */
export interface DataSourcePayload {
  name: string
  type: DataSourceType
  host: string
  port: number
  databaseName: string
  username: string
  password: string
  poolMax: number
  poolTimeout: number
  remark: string | null
}

/** 数据源分页查询 */
export interface DataSourceQuery extends PageQuery {
  keyword?: string
  status?: number
}

/** 连接测试结果 */
export interface ConnectionTestResult {
  success: boolean
  message: string
  productName: string | null
  productVersion: string | null
  latencyMs: number
}

/** 临时连接测试入参（POST /api/datasources/test，只需连接参数，不落库） */
export type DataSourceTestPayload = Pick<
  DataSourcePayload,
  'type' | 'host' | 'port' | 'databaseName' | 'username' | 'password'
>
