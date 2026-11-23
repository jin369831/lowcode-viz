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

/**
 * 数据源类型：MYSQL 为常规数据库；H2 为本机内存库，
 * 仅用于演示与自动化测试（docs/接口约定-P0二期.md §4）
 */
export type DataSourceType = 'MYSQL' | 'H2'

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
  /** 连接池超时时间（秒） */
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

/* ------------------------- 数据集（P0 二期） ------------------------- */

/** 字段数据类型 */
export type DatasetDataType = 'string' | 'number' | 'date' | 'boolean'

/** 字段角色：维度 / 指标 */
export type DatasetFieldRole = 'DIMENSION' | 'MEASURE'

/** 字段格式化方式 */
export type DatasetFieldFormat = 'number' | 'percent' | 'date' | 'datetime'

/** 参数类型 */
export type DatasetParamType = 'STRING' | 'NUMBER' | 'DATE'

/** 字段元数据（请求 body 中不传 id，后端整体重建；故 id 可选） */
export interface DatasetField {
  id?: number
  /** SQL 结果列名 */
  columnName: string
  /** 展示名，默认同 columnName */
  columnLabel: string
  dataType: DatasetDataType
  fieldRole: DatasetFieldRole
  /** 可选格式化：number / percent / date / datetime */
  format: DatasetFieldFormat | null
  sortNo: number
}

/** SQL 参数（`:name` 占位；请求 body 中不传 id） */
export interface DatasetParam {
  id?: number
  /** 英文字母/数字/下划线，^[A-Za-z_][A-Za-z0-9_]*$ */
  paramName: string
  paramLabel: string
  paramType: DatasetParamType
  defaultValue: string | null
  /** true 必填 / false 可空 */
  required: boolean
  sortNo: number
}

/** 预览结果列（顺序即结果表格列顺序） */
export interface DatasetPreviewColumn {
  name: string
  label: string
  dataType: DatasetDataType
}

/** 预览结果（最多 200 行） */
export interface DatasetPreview {
  columns: DatasetPreviewColumn[]
  /** 「列名 → 值」对象数组 */
  rows: Record<string, unknown>[]
  rowCount: number
  /** 命中行数超过 200 时为 true */
  truncated: boolean
  elapsedMs: number
}

/** 数据集详情 / 列表行 */
export interface DatasetVO {
  id: number
  name: string
  datasourceId: number
  datasourceName: string
  sqlText: string
  description: string | null
  status: number
  createTime: string
  /** 契约 VO 样例未列出该字段，列表页需要「更新时间」，缺失时前端显示 '-' */
  updateTime?: string | null
  fields: DatasetField[]
  params: DatasetParam[]
}

/** 新建 / 修改数据集入参（fields/params 整体覆盖） */
export interface DatasetPayload {
  name: string
  datasourceId: number
  sqlText: string
  description: string | null
  status: number
  fields: Array<Omit<DatasetField, 'id'>>
  params: Array<Omit<DatasetParam, 'id'>>
}

/** 数据集分页查询 */
export interface DatasetQuery extends PageQuery {
  keyword?: string
  datasourceId?: number
  status?: number
}

/** 即时预览入参（POST /api/datasets/preview，不落库） */
export interface DatasetPreviewPayload {
  datasourceId: number
  sqlText: string
  params: Record<string, string>
}

/** 已保存数据集预览入参（POST /api/datasets/{id}/preview） */
export interface DatasetSavedPreviewPayload {
  params: Record<string, string>
}

/** 数据集下拉选项（GET /api/datasets/options） */
export interface DatasetOption {
  id: number
  name: string
}
