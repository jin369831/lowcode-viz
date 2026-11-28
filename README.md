# 低代码数据可视化平台

面向中小企业的低代码数据可视化平台：**数据源 → 数据集 → 拖拽大屏 → 发布分享 → 查看端**。

> 仓库地址：https://github.com/jin99888888/lowcode-viz

- 后端：Spring Boot 3.3.5 + Java 21 + MyBatis-Plus + Spring Security(JWT) + Knife4j
- 前端：Vue 3 + Vite + TypeScript + Element Plus + Pinia + ECharts
- 数据库：MySQL 8（本地演示与测试可使用 H2 内存库）

> 当前进度：**P0 八模块 + 架构加固 + P1 模板市场 + 基础完善**——①认证与权限 ②数据源 ③数据集 ④可视化设计器 ⑤页面发布与分享 ⑥查看端 ⑦系统管理 ⑧基础设施（统一返回/异常、Knife4j、逻辑删除与审计、Docker Compose + Nginx 部署配置）。
> 架构加固：数据源方言 SPI、组件类型校验、页面保存乐观锁、认证快照缓存、设计器拆分与渲染器注册表，详见 `docs/架构说明.md`。
> P1 模板市场：模板分类、整页/单组件模板、收藏、实例化与数据集自动重绑/未绑定提示，详见 `docs/接口约定-P1模板市场.md`。
> 基础完善：工作台改为真实统计/趋势/最近编辑（`GET /api/workbench/summary`）、页面列表增加预览入口、图片组件支持本地上传（≤512KB，Data URL 内嵌），详见 `docs/接口约定-P1基础完善.md`。
> 缩放与过滤：设计器/预览/公开查看/大屏均支持鼠标滚轮缩放（10%–300%、1.1 倍步进、以光标为锚点，百分比可点击复位）；数据集支持手写表达式过滤规则（多规则 AND，字段大小写不敏感，最多 10 条），预览回显「过滤前 N 行 → 返回 M 行」，详见 `docs/接口约定-P1缩放与数据过滤.md`。
> 组件过滤：组件可在 `data.filters` 追加 ≤10 条条件（12 种操作符），与数据集规则叠加后取数；公开查看由服务端按组件 uid 从快照强制应用，客户端伪造无效，详见 `docs/接口约定-P1组件过滤.md`。
> 后续按 `docs/需求与功能规划.md` 推进 P1 剩余亮点：导出 PNG/Excel 与访问统计 → 并发与安全测试。

---

## 目录结构

```
.
├── AGENTS.md                      协作约定
├── README.md
├── docs/
│   ├── 需求与功能规划.md          功能范围、数据模型、里程碑
│   ├── 接口约定-P0一期.md         P0 一期前端/后端接口契约
│   ├── 接口约定-P0二期.md         P0 二期（数据集）接口契约
│   ├── 接口约定-P0三期.md         P0 三期（可视化设计器）接口契约
│   ├── 接口约定-P0四期.md         P0 四期（发布/分享/查看端）接口契约
│   ├── 接口约定-P0五期.md         P0 五期（日志/字典/参数/授权）接口契约
│   ├── 接口约定-P0架构优化.md     架构加固约定（方言 SPI、组件校验、乐观锁、认证缓存）
│   ├── 接口约定-P1模板市场.md     模板市场与组件复用（数据模型、接口、实例化与重绑定规则）
│   ├── 接口约定-P1基础完善.md     工作台真实统计、页面预览入口、图片上传
│   ├── 接口约定-P1缩放与数据过滤.md 滚轮缩放范围/锚点、过滤表达式语言与规则接口
│   ├── 接口约定-P1组件过滤.md     组件级条件、12 种操作符、查看端按组件 uid 强制应用
│   ├── 架构说明.md                分层结构、扩展点与「新增数据源/图表类型」步骤
│   └── 部署说明.md                Docker Compose + Nginx 部署、校验与排障
├── deploy/
│   ├── nginx.conf                 生产 Nginx 配置（SPA 回落、/api 代理）
│   ├── .env.example               部署环境变量示例
│   └── verify-deploy.mjs          部署配置静态校验脚本
├── docker-compose.yml             MySQL + 后端 + 前端 编排
├── backend/                       Spring Boot 后端
│   ├── Dockerfile                 运行镜像（使用已构建 jar）
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/lowcode/viz/
│       │   ├── common/            统一返回、分页、异常、AES 加解密、审计基类、@OperLog 注解与枚举
│       │   ├── config/            MyBatis-Plus、CORS、Security、Jackson、OpenAPI、审计填充
│       │   ├── security/          JWT 过滤器、数据库用户加载、401/403 处理
│       │   ├── module/
│       │   │   ├── auth/          登录、当前用户、修改密码
│       │   │   ├── dataset/       数据集（SQL 校验、预览、字段/参数）
│       │   │   ├── page/          可视化页面与组件（整页保存、发布快照、版本回滚）
│       │   │   ├── share/         分享链接与公开查看端（token、密码票据、取数授权）
│       │   │   ├── template/      模板市场（分类、模板、收藏、实例化与数据集重绑）
│       │   │   ├── system/        用户、角色、菜单（RBAC）+ 登录/操作日志、字典、参数配置、角色授权
│       │   │   └── health/        健康检查
│       │   └── datasource/        数据源管理与连接测试（dialect/ 为数据源方言 SPI）
│       ├── main/resources/        application.yml、application-h2.yml、db/*.sql
│       └── test/                  H2 测试配置与单元/集成测试
├── frontend/                      Vue 3 前端
│   ├── Dockerfile                 Nginx 运行镜像（使用已构建 dist）
│   ├── src/
│   │   ├── api/                   auth / user / role / datasource / dataset / page / share / view / template / workbench / log / dict / config / menu 接口
│   │   ├── components/            designer/（画布、组件库、属性面板、渲染器注册表 renderers/）、PageRenderer、share/、system/、template/
│   │   ├── composables/           useDesignerHistory / useCanvasPointer / useDesignerDataset / useComponentEditor / useDatasetPreview / useWheelZoom
│   │   ├── config/                菜单配置
│   │   ├── layouts/               主布局（侧边菜单按权限过滤）
│   │   ├── router/                路由 + 登录/权限守卫
│   │   ├── stores/                Pinia（用户、权限码）
│   │   ├── types/                 接口类型定义
│   │   ├── utils/                 request / http / auth / permissions / dataset / designer / template / view / system / workbench / format
│   │   └── views/                 登录、工作台、数据源、数据集、页面列表、可视化设计器、页面预览、模板市场、用户、角色、日志管理、字典管理、参数配置、公开查看页、大屏、占位页、404
│   └── vite.config.ts             /api 代理到 8080
└── .tools/                        本地工具链（已 gitignore）
```

---

## 环境要求

| 工具 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | 本机：`C:\Program Files\Zulu\zulu-21` |
| Maven | 3.9+ | 本机：`D:\Low cdvp\.tools\apache-maven-3.9.9`（未加入 PATH） |
| Node.js | 20+ | 本机：DSH 自带 v24.21.0 |
| pnpm | 10+ | 本机：DSH 自带 11.28.5 |
| MySQL | 8.0 | 使用 MySQL 运行后端时需要；H2 演示与跑测试不需要 |

---

## 快速开始

### 1. 后端（H2 演示模式，无需安装 MySQL）

```powershell
$env:JAVA_HOME = "C:\Program Files\Zulu\zulu-21"
$env:PATH = "$env:JAVA_HOME\bin;" + $env:PATH
$mvn = "D:\Low cdvp\.tools\apache-maven-3.9.9\bin\mvn.cmd"

cd backend
& $mvn test                                    # H2 内存库，232 个用例
& $mvn spring-boot:run -Dspring-boot.run.profiles=h2 -Dspring-boot.run.useTestClasspath=true
```

> H2 只在 test scope，演示模式必须带 `-Dspring-boot.run.useTestClasspath=true`，否则报 `Cannot load driver class: org.h2.Driver`。
> 启动时会执行 `backend/src/main/resources/db/schema-h2.sql` 与 `data-h2.sql`，自动建表并写入三个内置账号。

### 2. 后端（MySQL 模式）

先创建数据库并导入表结构与种子数据：

```sql
CREATE DATABASE lowcode_viz DEFAULT CHARACTER SET utf8mb4;
```

```powershell
cd backend
Get-Content .\src\main\resources\db\schema-mysql.sql -Encoding UTF8 | mysql -u root -p lowcode_viz
& $mvn spring-boot:run
```

连接信息在 `backend/src/main/resources/application.yml`（默认 `root/root`），端口 `8080`。
接口文档：http://localhost:8080/doc.html （Knife4j）。

### 3. 前端

```powershell
cd frontend
# 本机 PATH 中没有 node/pnpm，因此用绝对路径调用；已配置好 Node 环境的机器直接 pnpm install / pnpm dev 即可
$node = "C:\Users\17743\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\node\bin\node.exe"
$pnpm = "C:\Users\17743\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\pnpm\bin\pnpm.mjs"
& $node $pnpm install
& $node $pnpm dev
```

访问 http://localhost:5173 （或 http://127.0.0.1:5173 ），`/api` 已代理到 `http://localhost:8080`。
后端 CORS 放行 `http://localhost:*` 与 `http://127.0.0.1:*`，两种地址都能正常登录。

### 4. 默认账号

| 用户名 | 密码 | 角色 | 可见菜单 |
|---|---|---|---|
| admin | 123456 | ADMIN（管理员） | 全部，含日志管理、字典管理、参数配置、用户管理、角色管理 |
| designer | 123456 | DESIGNER（报表设计者） | 工作台、数据源（只读+测试）、数据集、页面设计、模板市场 |
| viewer | 123456 | VIEWER（查看者） | 工作台、页面设计 |

> 账号、角色、菜单与权限码来自 `db/data-h2.sql` / `db/schema-mysql.sql` 种子；密码使用 BCrypt 存储，数据源密码使用 AES 加密存储。
> 数据集演示：先用「演示H2库」（类型选 H2、数据库名 demo、密码 sa）体验完整链路；本机没有 MySQL 时，H2 数据源可零依赖演示。

---

## 已验证命令

最近一次验证（2026-11-28）全部通过：

| 命令 | 说明 | 结果 |
|---|---|---|
| `mvn test` | 后端单元/集成测试（H2） | 232 个用例，0 失败 |
| `mvn -DskipTests package` | 打包 | BUILD SUCCESS |
| `pnpm build` | `vue-tsc --noEmit` 类型检查 + 生产构建 | exit 0 |
| `pnpm test` | 前端单元测试（Vitest） | 14 个文件 / 292 个用例通过 |
| `node deploy/verify-deploy.mjs` | 部署配置静态校验 | 8/8 项通过（本机无 Docker，`docker compose config` 自动跳过） |

浏览器端到端验证（H2 演示模式）：

1. admin 登录 → 工作台；侧边菜单含「系统管理」。
2. 数据源：新建（MySQL，不可达主机）→ 测试连接提示「无法连接到数据库，请检查主机与端口」→ 保存 → 列表测试连接后状态变「异常」并回显延迟 → 编辑 → 停用/启用 → 删除。
3. 用户管理：列表 3 个种子账号；新建用户（分配「查看者」角色）→ 重置密码 → 用新密码登录成功。
4. 角色管理：内置角色不可删除（删除按钮禁用）。
5. 权限校验：viewer 只看到「工作台 / 页面设计」，直接访问 `/system/user` 被守卫重定向回工作台；`GET /api/system/users` 返回 403。designer 无「系统管理」菜单，新建数据源接口返回 403。
6. 数据集：新建 H2 数据源「演示H2库」→ 测试连接成功（H2 2.2.224）→ 新建 SQL 数据集（`select '华东' as region, 120 as amount union all …`）→ 预览 3 行并自动生成字段（REGION 维度 / AMOUNT 指标）→ 保存 → 编辑（已保存预览、改名、更新时间刷新）→ 停用/启用；非法 SQL `delete from sys_user` 预览返回「SQL 校验失败：仅允许单条 SELECT 或 WITH 查询」。
7. 可视化设计器：`/page` 新建「区域销售大屏」→ 组件库添加柱状图 / 饼图 / 指标卡 → 属性面板选数据集「区域月度销售额」、维度 `REGION`、指标 `AMOUNT`(求和)、行数上限 100 → 刷新预览数据回显「聚合结果：810」→ 拖拽移动（10px 吸附）、`Ctrl+Z` / `Ctrl+Y` 撤销重做 → 保存（列表显示组件数 3）→ 刷新页面后布局与绑定完整还原 → 预览页渲染柱状图 + 饼图 + 指标卡。
8. 发布与分享：页面「发布」填写备注 → 生成 v1 快照；「分享」新建公开链接与密码链接 → 复制链接；退出登录（清空 localStorage）后访问 `/view/{公开token}` 正常渲染图表与指标卡，访问密码链接先显示密码卡片，错误密码提示「访问密码错误」，正确密码后渲染，F5 仍可见（sessionStorage 票据）；`/screen/{pageId}` 未登录被重定向登录页，登录后全屏、Esc 退出。
9. 系统管理：错误密码登录后 `/system/log` 的登录日志同时出现「失败 / 用户名或密码错误」与「成功」两条；新建字典类型 `biz_order_status` 并添加两条字典数据（标签按 tagType 着色）；新建参数 `demo.feature.enabled`；角色页「分配权限」打开菜单树（DESIGNER 回显 18 项、父节点半选）保存提示「权限分配成功」，对 ADMIN 保存返回「内置管理员角色拥有全部权限」；操作日志记录上述新增/授权（含失败状态与耗时），详情弹窗展示请求参数与返回；新增用户的请求参数中密码显示为 `******`。
10. 生产包冒烟：`pnpm build` 后用静态服务器托管 `frontend/dist` 并把 `/api` 反代到 8080（等价 Nginx 行为）→ 登录成功、深层路由 `/system/dict` 直接刷新不 404（SPA 回落）、字典数据正常加载。
11. 模板市场：设计器「存为模板」「存为组件模板」→ `/template` 出现 5 张卡片（整页/组件模板角标、使用次数）→ 详情抽屉显示大预览与引用数据集 → 「使用此模板」一键创建页面并跳转设计器 → 收藏星标后「仅看收藏」只剩 1 条 → 分类管理弹窗显示各分类模板数与删除禁用 → 删除被引用数据集后再次实例化，提示「有 1 个组件未匹配到数据集（Sales Data），请重新绑定」、组件红虚线，选择新数据集后提示消失、图表渲染（聚合结果 360），保存并刷新后绑定保留。
12. 基础完善：工作台显示真实统计（数据源/数据集/页面/分享）与近 7 天新建柱状图，「最近编辑的页面」可直接设计/预览、「最近的数据集」整行跳编辑页；页面列表新增「预览」按钮直达只读预览页；设计器图片组件「选择本地图片」上传 240KB PNG → 画布与预览页渲染、图片地址保存为 `data:image/png;base64,...`，保存后刷新仍保留。
13. 缩放：设计器工具栏显示「缩放 xx% / 适应窗口 / 100%」，在画布上滚轮 3 格 31%→41%、点击 100% 精确为 100%（`stage` 宽 1920px）、点百分比回到适应窗口；连续滚动到达 300% / 10% 上下限后不再变化；100% 下拖动 40/20 像素 → 组件 x/y 各 +40/+20，214% 下同样拖动 → x/y 各 +20/+10（无漂移）；预览页 56%→68% 且以光标为锚点、点击百分比复位 56%；大屏 72%→79%、公开查看页 72%→87% 均生效。
14. 数据过滤：数据集编辑页「数据过滤」卡片回显规则（名称/表达式/启用/上移下移/删除）；规则 `AMOUNT > 100` 预览显示「过滤前 3 行 → 返回 2 行」（华东 120 / 华北 150）；追加 `REGION != '华东'` 后「返回 1 行」（华北 150）；非法表达式 `AMOUNT >` 校验返回「过滤规则「金额大于100」表达式错误：第 9 个字符处表达式不完整，缺少操作数」；保存后详情回显两条规则、列表显示「2 条过滤」，绑定该数据集的设计器图表同步只剩过滤后的数据。
15. 组件过滤：同一页面两个组件引用同一数据集，柱状图不追加条件（数据集规则后 2 行：华东 120 / 华北 150），饼图追加 `REGION EQ 华东`（1 行：120），两者互不影响；设计器属性面板「组件过滤」可增删条件、修改值后仅该组件重新取数并标「未保存」；保存后预览页、大屏、公开查看页均按各自条件渲染；查看端接口按 `componentUid` 从快照强制应用条件，请求体伪造 `componentFilters` 仍返回 1 行，未知 uid 返回 400「组件不存在或不属于该分享页面」。

---

## 部署（Docker Compose + Nginx）

```bash
cd backend  && mvn -B -DskipTests package     # 生成 jar
cd frontend && pnpm build                     # 生成 dist
cp deploy/.env.example deploy/.env            # 修改密码与密钥
docker compose --env-file deploy/.env up -d --build
```

访问 `http://<服务器IP>/`（admin / 123456）。Nginx 托管 `dist` 并把 `/api` 反代到后端容器，`/assets` 长缓存、其余路径回落 `index.html`；MySQL 首次启动自动导入 `schema-mysql.sql`。

本机没有 Docker 时先跑静态校验：`node deploy/verify-deploy.mjs`。完整步骤、健康检查、备份与排障见 [docs/部署说明.md](docs/部署说明.md)。

---

## 接口约定

- 统一前缀 `/api`，响应结构：

```json
{ "code": 0, "message": "ok", "data": {} }
```

- `code=0` 成功；未认证 HTTP 401、无权限 HTTP 403、参数/业务错误 HTTP 400、服务端错误 HTTP 500。
- 分页响应：`{ "list": [], "total": 0, "pageNum": 1, "pageSize": 10 }`。
- 已实现接口：

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT |
| GET | `/api/auth/me` | 登录 | 当前用户 + 角色 + 权限码 |
| PUT | `/api/auth/password` | 登录 | 修改自己的密码 |
| GET | `/api/health` | 公开 | 健康检查 |
| GET/POST | `/api/system/users` | `system:user:*` | 用户分页 / 新建 |
| PUT | `/api/system/users/{id}` | `system:user:edit` | 修改资料与角色 |
| DELETE | `/api/system/users/{id}` | `system:user:remove` | 逻辑删除（禁止删自己） |
| PUT | `/api/system/users/{id}/password` | `system:user:resetPwd` | 重置密码 |
| PUT | `/api/system/users/{id}/status` | `system:user:edit` | 启用/停用（禁止禁用自己） |
| GET | `/api/system/roles` | `system:role:list` | 角色列表 |
| GET | `/api/system/roles/options` | 登录 | 角色下拉选项 |
| POST/PUT/DELETE | `/api/system/roles...` | `system:role:*` | 角色增改删（内置角色受保护） |
| GET/PUT | `/api/system/roles/{id}/menus` | `system:role:edit` | 读取 / 覆盖式分配角色菜单（ADMIN 拒绝，自动补父节点） |
| GET | `/api/system/menus` | `system:role:list` | 菜单树（含按钮权限） |
| GET/DELETE | `/api/system/logs/login` | `system:log:list/remove` | 登录日志分页 / 清空 |
| GET/DELETE | `/api/system/logs/oper` | `system:log:list/remove` | 操作日志分页 / 清空 |
| GET/POST | `/api/system/dicts` | `system:dict:list/add` | 字典类型分页 / 新建 |
| PUT/DELETE | `/api/system/dicts/{id}` | `system:dict:edit/remove` | 修改 / 逻辑删除（级联删字典数据） |
| GET/POST | `/api/system/dicts/{dictType}/data`、`/api/system/dicts/data` | `system:dict:list/add` | 字典数据列表 / 新建 |
| PUT/DELETE | `/api/system/dicts/data/{id}` | `system:dict:edit/remove` | 修改 / 逻辑删除字典数据 |
| GET | `/api/system/dicts/options/{dictType}` | 登录 | 字典下拉选项（仅启用项） |
| GET/POST | `/api/system/configs` | `system:config:list/add` | 参数分页 / 新建 |
| PUT/DELETE | `/api/system/configs/{id}` | `system:config:edit/remove` | 修改 / 逻辑删除 |
| GET/POST | `/api/datasources` | `datasource:*` | 数据源分页 / 新建 |
| PUT/DELETE | `/api/datasources/{id}` | `datasource:edit/remove` | 修改 / 逻辑删除 |
| POST | `/api/datasources/test` | `datasource:test` | 临时连接测试（不落库） |
| POST | `/api/datasources/{id}/test` | `datasource:test` | 测试已保存数据源并回写结果 |
| PUT | `/api/datasources/{id}/status` | `datasource:edit` | 启用/停用 |
| GET/POST | `/api/datasets` | `dataset:list/add` | 数据集分页 / 新建 |
| GET/PUT/DELETE | `/api/datasets/{id}` | `dataset:list/edit/remove` | 详情 / 修改（字段与参数整体覆盖）/ 逻辑删除 |
| PUT | `/api/datasets/{id}/status` | `dataset:edit` | 启用/停用 |
| POST | `/api/datasets/preview` | `dataset:add` | 预览未保存的 SQL（参数占位 `:name`） |
| POST | `/api/datasets/{id}/preview` | `dataset:list` | 预览已保存数据集（可传 `filterRules` 覆盖已保存规则；可传 `componentFilters` 叠加组件条件） |
| POST | `/api/datasets/validate-filters` | `dataset:add` | 校验过滤规则表达式，返回 `{valid:true}` 或 400 + 规则名/字符位置 |
| GET | `/api/datasets/options` | 登录 | 数据集下拉选项 |
| GET/POST | `/api/pages` | `page:list/add` | 页面分页 / 新建（含组件） |
| GET/PUT/DELETE | `/api/pages/{id}` | `page:list/edit/remove` | 详情 / 整体保存（组件为空时保留原组件）/ 逻辑删除 |
| PUT | `/api/pages/{id}/components` | `page:edit` | 整体替换组件（先删后插，事务） |
| PUT | `/api/pages/{id}/status` | `page:edit` | 启用/停用 |
| GET | `/api/pages/options` | 登录 | 页面下拉选项 |
| POST | `/api/pages/{id}/publish` | `page:publish` | 发布当前页面为快照版本 |
| GET | `/api/pages/{id}/versions` | `page:list` | 版本列表 |
| GET | `/api/pages/{id}/versions/{versionId}` | `page:list` | 版本快照详情 |
| POST | `/api/pages/{id}/versions/{versionId}/restore` | `page:edit` | 用历史版本还原当前页面 |
| GET/POST | `/api/shares` | `share:list/add` | 分享列表（按 pageId）/ 新建（公开或密码） |
| PUT/DELETE | `/api/shares/{id}` | `share:edit/remove` | 修改（启停、密码、有效期）/ 逻辑删除 |
| GET | `/api/view/{token}` | 公开 | 查看分享页快照（密码模式需 `X-View-Ticket`） |
| POST | `/api/view/{token}/verify` | 公开 | 校验访问密码，返回 30 分钟票据 |
| POST | `/api/view/{token}/datasets/{id}/preview` | 公开 | 查看端按组件取数：传 `componentUid`，服务端从快照读取该组件 `data.filters` 并强制应用（忽略客户端 `componentFilters`） |
| GET/POST | `/api/templates/categories` | 登录 / `template:category:manage` | 模板分类列表（含 `templateCount`）/ 新建 |
| PUT/DELETE | `/api/templates/categories/{id}` | `template:category:manage` | 修改 / 删除（分类下有模板时 400） |
| GET | `/api/templates` | `template:list` | 模板分页（关键词、分类、类型、仅看收藏、仅看我的） |
| GET | `/api/templates/{id}` | `template:list` | 模板详情（快照 + 引用数据集 + 是否收藏） |
| POST | `/api/templates` | `template:add` | 直接创建模板（提交快照） |
| POST | `/api/templates/from-page/{pageId}` | `template:add` | 从页面保存整页模板，带 `componentUid` 时保存单组件模板 |
| PUT/DELETE | `/api/templates/{id}` | `template:edit/remove` | 修改元信息 / 逻辑删除（内置模板仅 ADMIN） |
| POST/DELETE | `/api/templates/{id}/favorite` | 登录 | 收藏 / 取消收藏（幂等） |
| POST | `/api/templates/{id}/instantiate` | `page:add` | 实例化模板为草稿页面，返回未匹配的数据集绑定 |
| GET | `/api/workbench/summary` | 登录 | 工作台统计、近 7 天新建趋势、最近编辑页面/数据集 |

完整字段与权限码见 `docs/接口约定-P0一期.md` ~ `docs/接口约定-P0五期.md`。

### 数据集 SQL 安全规则

- 仅允许单条 `SELECT` / `WITH` 查询；拦截 `INSERT/UPDATE/DELETE/DROP/ALTER/TRUNCATE/GRANT/REVOKE/MERGE/CALL/EXEC/LOAD_FILE/SLEEP/BENCHMARK` 等关键字与 `/*!` 可执行注释；
- 校验前先屏蔽字符串与注释，避免把字符串字面量误判为关键字；
- 参数使用 `:name` 占位，按 `STRING/NUMBER/DATE` 类型绑定，必填参数缺失返回 400；
- 查询超时 15 秒、最多返回 200 行（连接池超时单位：秒，默认 30，取值 1–600）。

---

## 后续计划

P0 八模块、P1 模板市场与基础完善（工作台真实数据、页面预览入口、图片上传）已交付。后续按 `docs/需求与功能规划.md` 推进：

1. 导出（PNG / Excel）、访问统计
2. 部署与测试（Docker Compose、JMeter 并发、安全用例、论文素材整理）

## 协作约定

见 `AGENTS.md`：每次改动必须提交 commit；每次改动必须补测试并确保全部通过后再交付。
