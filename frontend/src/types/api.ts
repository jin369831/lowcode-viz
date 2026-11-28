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

/** 数据过滤规则（多条之间 AND，enabled=false 不参与计算） */
export interface DatasetFilterRule {
  name: string
  expression: string
  enabled: boolean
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
  /** 过滤前总行数（后端 task-19 新增，旧接口可能缺省） */
  totalRows?: number
  /** 过滤后返回行数（后端 task-19 新增，旧接口可能缺省） */
  returnedRows?: number
}

/** 过滤规则校验结果（POST /api/datasets/validate-filters） */
export interface ValidateFiltersResult {
  valid: boolean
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
  /** 数据过滤规则（旧接口可能不返回） */
  filterRules?: DatasetFilterRule[] | null
}

/** 新建 / 修改数据集入参（fields/params/filterRules 整体覆盖） */
export interface DatasetPayload {
  name: string
  datasourceId: number
  sqlText: string
  description: string | null
  status: number
  fields: Array<Omit<DatasetField, 'id'>>
  params: Array<Omit<DatasetParam, 'id'>>
  filterRules?: DatasetFilterRule[]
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
  /** 即时预览时应用的过滤规则（后端会按 enabled 过滤） */
  filterRules?: DatasetFilterRule[]
  /** 组件级过滤条件（设计器 / 预览页，登录态） */
  componentFilters?: ComponentFilter[]
}

/** 已保存数据集预览入参（POST /api/datasets/{id}/preview） */
export interface DatasetSavedPreviewPayload {
  params: Record<string, string>
  /** 组件级过滤条件（无过滤时可省略） */
  componentFilters?: ComponentFilter[]
}

/** 数据集下拉选项（GET /api/datasets/options） */
export interface DatasetOption {
  id: number
  name: string
}

/* ---------------------- 页面与可视化设计器（P0 三期） ---------------------- */

/** 组件类型（viz_component.comp_type） */
export type ComponentType =
  | 'BAR'
  | 'LINE'
  | 'PIE'
  | 'TABLE'
  | 'TEXT'
  | 'IMAGE'
  | 'STAT'

/** 指标聚合方式（data_json.metrics[].agg） */
export type MetricAgg = 'NONE' | 'SUM' | 'AVG' | 'COUNT' | 'MAX' | 'MIN'

/** 图表配色方案 */
export type ColorScheme = 'default' | 'warm' | 'cool' | 'dark'

/** 画布配置（viz_page.canvas_json） */
export interface CanvasConfig {
  /** 设计稿宽度（px） */
  width: number
  /** 设计稿高度（px） */
  height: number
  /** 画布背景色 */
  background: string
}

/** 指标绑定：字段 + 展示名 + 聚合方式 */
export interface MetricConfig {
  field: string
  label: string
  agg: MetricAgg
}

/** 组件过滤操作符（P1 组件级过滤，契约 §1.1） */
export type ComponentFilterOp =
  | 'EQ'
  | 'NE'
  | 'GT'
  | 'GE'
  | 'LT'
  | 'LE'
  | 'CONTAINS'
  | 'STARTS_WITH'
  | 'ENDS_WITH'
  | 'IN'
  | 'IS_NULL'
  | 'NOT_NULL'

/** 组件过滤条件：字段 + 操作符 + 值（IS_NULL / NOT_NULL 不需要值） */
export interface ComponentFilter {
  /** SQL 结果列名（不区分大小写） */
  field: string
  op: ComponentFilterOp
  /** 比较值；IS_NULL / NOT_NULL 为空串 */
  value: string
}

/** 操作符下拉选项（12 个操作符的中文 label） */
export const COMPONENT_FILTER_OPS: ReadonlyArray<{ value: ComponentFilterOp; label: string }> = [
  { value: 'EQ', label: '等于' },
  { value: 'NE', label: '不等于' },
  { value: 'GT', label: '大于' },
  { value: 'GE', label: '大于等于' },
  { value: 'LT', label: '小于' },
  { value: 'LE', label: '小于等于' },
  { value: 'CONTAINS', label: '包含' },
  { value: 'STARTS_WITH', label: '前缀匹配' },
  { value: 'ENDS_WITH', label: '后缀匹配' },
  { value: 'IN', label: '属于集合' },
  { value: 'IS_NULL', label: '为空' },
  { value: 'NOT_NULL', label: '不为空' },
]

/** 组件数据绑定（viz_component.data_json）；文本/图片组件为 null */
export interface ComponentData {
  /** 绑定的数据集 id，未绑定时为 null */
  datasetId: number | null
  /** 维度字段（分类轴） */
  dimensionField: string
  /** 指标列表 */
  metrics: MetricConfig[]
  /** 取数行数上限（≤200） */
  limit: number
  /** 组件级过滤条件（P1，可选，最多 10 条，多条 AND） */
  filters?: ComponentFilter[]
}

/**
 * 组件样式与展示配置（props_json）。
 * 不同类型字段不同（见契约 §3），后端只透传 JSON，由前端按类型读取与校验，
 * 因此这里用宽松的键值对象承载，读取时统一走 utils/designer 的类型安全访问器。
 */
export type ComponentProps = Record<string, unknown>

/** 页面组件实例（viz_component） */
export interface PageComponent {
  /** 前端生成的唯一键，页面内唯一 */
  uid: string
  compType: ComponentType
  /** 组件显示名（图层列表用） */
  name: string
  x: number
  y: number
  w: number
  h: number
  zIndex: number
  props: ComponentProps
  /** 数据绑定；文本/图片为空 */
  data: ComponentData | null
}

/** 页面列表行（GET /api/pages） */
export interface PageVO {
  id: number
  name: string
  description: string | null
  status: number
  /** 组件数量：后端列表 VO 若未返回则前端显示 '-' */
  componentCount?: number
  createTime: string
  updateTime?: string | null
  /** 乐观锁版本号（P0 架构优化）；旧后端未返回时按 undefined 处理 */
  version?: number
}

/** 页面详情（GET /api/pages/{id}） */
export interface PageDetailVO {
  id: number
  name: string
  description: string | null
  status: number
  canvas: CanvasConfig
  createTime: string
  updateTime?: string | null
  components: PageComponent[]
  /** 乐观锁版本号（P0 架构优化） */
  version?: number
}

/** 新建 / 保存页面入参（components 不含 id，后端按 uid 整体重建） */
export interface PagePayload {
  name: string
  description: string | null
  canvas: CanvasConfig
  status: number
  components: PageComponent[]
  /** 保存时携带的乐观锁版本号；不传表示后端不校验 */
  version?: number
}

/** 页面分页查询（继承通用分页参数 PageQuery） */
export interface PageListQuery extends PageQuery {
  keyword?: string
  status?: number
}

/** 页面下拉选项（GET /api/pages/options） */
export interface PageOption {
  id: number
  name: string
}

/* ------------------ 发布 / 版本 / 分享 / 查看端（P0 四期） ------------------ */

/** 分享访问模式：公开 / 密码访问 */
export type ShareAccessMode = 'PUBLIC' | 'PASSWORD'

/** 页面版本列表行（GET /api/pages/{id}/versions） */
export interface PageVersionVO {
  id: number
  versionNo: number
  remark: string | null
  /** 发布人 id（契约列表项含，可能为 null） */
  publishedBy?: number | null
  /** 发布人昵称 */
  publishedByName?: string | null
  /** 发布时间 yyyy-MM-dd HH:mm:ss */
  publishedAt: string
}

/** 版本快照中的页面信息（snapshot_json.page，canvasJson 为字符串） */
export interface PageSnapshotMeta {
  id: number
  name: string
  description: string | null
  /** 画布配置的 JSON 字符串（需 parseCanvasJson 解析） */
  canvasJson: string
}

/** 版本快照（GET /api/pages/{id}/versions/{versionId} 的 data.snapshot） */
export interface PageSnapshot {
  page: PageSnapshotMeta
  components: PageComponent[]
}

/** 版本详情（GET /api/pages/{id}/versions/{versionId}） */
export interface PageVersionDetailVO {
  id: number
  versionNo: number
  remark: string | null
  publishedAt: string
  snapshot: PageSnapshot
}

/** 发布入参（POST /api/pages/{id}/publish） */
export interface PagePublishPayload {
  remark?: string | null
}

/** 分享链接行（GET /api/shares?pageId=） */
export interface ShareVO {
  id: number
  token: string
  accessMode: ShareAccessMode
  /** 过期时间 yyyy-MM-dd HH:mm:ss，null 表示永久 */
  expireAt: string | null
  /** 是否启用（后端 tinyint，可能是 0/1） */
  enabled: boolean | number
  viewCount: number
  /** 关联的版本号 */
  versionNo?: number | null
  createTime?: string | null
}

/** 新建分享入参（POST /api/shares） */
export interface ShareCreatePayload {
  pageId: number
  /** 为空表示使用最新发布版本 */
  versionId?: number | null
  accessMode: ShareAccessMode
  /** accessMode=PASSWORD 时必填，4-32 位 */
  password?: string | null
  /** 过期时间，空表示永久 */
  expireAt?: string | null
}

/** 修改分享入参（PUT /api/shares/{id}） */
export interface ShareUpdatePayload {
  accessMode?: ShareAccessMode
  password?: string | null
  expireAt?: string | null
  enabled?: boolean | number
}

/** 公开查看端内容（GET /api/view/{token}） */
export interface ViewPageVO {
  page: PageSnapshotMeta
  /** 密码未验证时契约保证不含 components，故这里可能缺省 */
  components?: PageComponent[]
  /** 快照版本号 */
  snapshotVersion: number
  publishedAt: string
  /** 是否为密码模式且尚未验证 */
  needPassword: boolean
  expireAt: string | null
}

/** 密码校验结果（POST /api/view/{token}/verify） */
export interface ViewVerifyResult {
  /** 访问票据，后续请求头 X-View-Ticket */
  ticket: string
}

/* ---------------------------- 系统管理（P0 五期） ---------------------------- */

/** 日志状态：0 成功 / 1 失败（与后端 sys_*_log.status 一致） */
export type LogStatus = 0 | 1

/** 登录日志项（GET /api/system/logs/login） */
export interface LoginLogVO {
  id: number
  username: string
  ip: string
  userAgent: string | null
  status: LogStatus
  message: string | null
  loginTime: string
}

/** 登录日志查询参数：时间格式 yyyy-MM-dd HH:mm:ss，可空 */
export interface LoginLogQuery extends PageQuery {
  username?: string
  status?: LogStatus
  beginTime?: string
  endTime?: string
}

/** 操作日志项（GET /api/system/logs/oper） */
export interface OperLogVO {
  id: number
  title: string
  businessType: string
  method: string
  requestMethod: string
  requestUri: string
  operName: string
  operIp: string
  operParam: string | null
  jsonResult: string | null
  status: LogStatus
  errorMsg: string | null
  costMs: number
  operTime: string
}

/** 操作日志查询参数 */
export interface OperLogQuery extends PageQuery {
  title?: string
  operName?: string
  status?: LogStatus
  beginTime?: string
  endTime?: string
}

/** 字典状态：0 停用 / 1 启用 */
export type DictStatus = 0 | 1

/** el-tag 支持的语义色；空串表示默认样式 */
export type DictTagType = '' | 'success' | 'info' | 'warning' | 'danger'

/** 字典类型（GET /api/system/dicts） */
export interface DictTypeVO {
  id: number
  dictName: string
  dictType: string
  status: DictStatus
  remark: string | null
  createTime?: string
  updateTime?: string
}

/** 字典类型查询参数 */
export interface DictTypeQuery extends PageQuery {
  dictName?: string
  dictType?: string
  status?: DictStatus
}

/** 字典类型新建 / 修改请求体 */
export interface DictTypePayload {
  dictName: string
  dictType: string
  status: DictStatus
  remark: string | null
}

/** 字典数据（GET /api/system/dicts/{dictType}/data） */
export interface DictDataVO {
  id: number
  dictType: string
  dictLabel: string
  dictValue: string
  dictSort: number
  tagType: DictTagType | null
  status: DictStatus
  remark: string | null
  createTime?: string
  updateTime?: string
}

/** 字典数据新建 / 修改请求体 */
export interface DictDataPayload {
  dictType: string
  dictLabel: string
  dictValue: string
  dictSort: number
  tagType: DictTagType | null
  status: DictStatus
  remark: string | null
}

/** 字典下拉项（GET /api/system/dicts/options/{dictType}，仅启用数据） */
export interface DictOption {
  label: string
  value: string
  tagType: DictTagType | null
}

/** 参数配置类型 */
export type ConfigType = 'SYSTEM' | 'BIZ'

/** 参数配置（GET /api/system/configs） */
export interface ConfigVO {
  id: number
  configName: string
  configKey: string
  configValue: string
  configType: ConfigType
  remark: string | null
  createTime?: string
  updateTime?: string
}

/** 参数配置查询参数 */
export interface ConfigQuery extends PageQuery {
  configName?: string
  configKey?: string
}

/** 参数配置新建 / 修改请求体 */
export interface ConfigPayload {
  configName: string
  configKey: string
  configValue: string
  configType: ConfigType
  remark: string | null
}

/** 菜单类型：目录 / 菜单 / 按钮 */
export type MenuType = 'DIR' | 'MENU' | 'BUTTON'

/** 菜单树节点（GET /api/system/menus，含按钮节点） */
export interface MenuNodeVO {
  id: number
  parentId: number | null
  name: string
  path: string | null
  permission: string | null
  type: MenuType | string
  sort: number
  visible: boolean | number
  status: boolean | number
  children?: MenuNodeVO[]
}

/** 角色菜单授权请求体（PUT /api/system/roles/{id}/menus） */
export interface RoleMenusPayload {
  menuIds: number[]
}

/* ============================ P1 模板市场 ============================ */

/** 模板类型：PAGE 整页模板 / COMPONENT 组件模板 */
export type TemplateType = 'PAGE' | 'COMPONENT'

/** 模板分类 */
export interface TemplateCategoryVO {
  id: number
  name: string
  sort: number
  status: number
  templateCount?: number
  createTime?: string
  updateTime?: string
}

/** 模板分类新建 / 修改请求体 */
export interface TemplateCategoryPayload {
  name: string
  sort?: number
  status?: number
}

/** 模板快照中的页面元信息 */
export interface TemplateSnapshotPage {
  name: string
  description?: string | null
  canvas: CanvasConfig
}

/** 模板快照（与页面快照结构一致，但组件不含 id，保留原 uid） */
export interface TemplateSnapshot {
  schemaVersion: number
  page: TemplateSnapshotPage
  components: PageComponent[]
}

/** 模板引用的数据集 */
export interface TemplateDatasetRef {
  datasetId: number
  datasetName: string
  datasourceType: string
  datasourceName: string
}

/** 模板列表 / 详情项 */
export interface TemplateVO {
  id: number
  name: string
  type: TemplateType | string
  categoryId: number | null
  categoryName: string | null
  description: string | null
  /** 英文逗号分隔，最多 5 个 */
  tags: string | null
  /** 列表接口不返回快照（体积大），仅详情接口返回 */
  snapshot?: TemplateSnapshot
  datasets: TemplateDatasetRef[]
  sourcePageId: number | null
  builtin: number | boolean
  status: number
  useCount: number
  favorite: boolean
  favoriteCount?: number
  createTime?: string
  updateTime?: string
}

/** 模板列表查询参数 */
export interface TemplateQuery extends PageQuery {
  keyword?: string
  categoryId?: number | null
  type?: string
  favorite?: boolean
  status?: number
}

/** 直接创建模板（POST /api/templates） */
export interface TemplateCreatePayload {
  name: string
  type: TemplateType
  categoryId: number | null
  description: string | null
  tags: string | null
  snapshot: TemplateSnapshot
}

/** 从页面 / 组件创建模板（POST /api/templates/from-page/{pageId}） */
export interface TemplateFromPagePayload {
  name: string
  type: TemplateType
  categoryId: number | null
  description: string | null
  tags: string | null
  /** 组件模板必填：来源页面中的组件 uid */
  componentUid?: string
}

/** 模板元信息修改（PUT /api/templates/{id}） */
export interface TemplateMetaPayload {
  name?: string
  categoryId?: number | null
  description?: string | null
  tags?: string | null
  status?: number
}

/** 使用模板创建页面请求体 */
export interface TemplateInstantiatePayload {
  name?: string
}

/** 实例化时未匹配到数据集的组件 */
export interface UnresolvedBinding {
  uid: string
  compType: string
  datasetName: string
  reason: string
}

/** 使用模板创建页面的结果 */
export interface TemplateInstantiateResult {
  pageId: number
  unresolvedBindings: UnresolvedBinding[]
}

/** 收藏 / 取消收藏结果 */
export interface TemplateFavoriteResult {
  favorite: boolean
  favorites: number
}

/* ------------------------------ 工作台（P1 基础完善） ------------------------------ */

/** 工作台统计（逻辑删除之外的全部记录） */
export interface WorkbenchCounts {
  datasources: number
  datasets: number
  pages: number
  templates: number
  shares: number
}

/** 近 7 天新建趋势：dates 与 pages / datasets 一一对应 */
export interface WorkbenchTrend {
  dates: string[]
  pages: number[]
  datasets: number[]
}

/** 工作台「最近编辑的页面」 */
export interface WorkbenchRecentPage {
  id: number
  name: string
  status: number
  componentCount: number
  updateTime: string | null
}

/** 工作台「最近的数据集」 */
export interface WorkbenchRecentDataset {
  id: number
  name: string
  /** 数据源已删除时为 null */
  datasourceName: string | null
  status: number
  updateTime: string | null
}

/** GET /api/workbench/summary 返回体 */
export interface WorkbenchSummary {
  counts: WorkbenchCounts
  trend: WorkbenchTrend
  recentPages: WorkbenchRecentPage[]
  recentDatasets: WorkbenchRecentDataset[]
}
