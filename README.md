# 低代码数据可视化平台

面向中小企业的低代码数据可视化平台：**数据源 → 数据集 → 拖拽大屏 → 发布分享 → 查看端**。

- 后端：Spring Boot 3.3.5 + Java 21 + MyBatis-Plus + Spring Security(JWT)
- 前端：Vue 3 + Vite + TypeScript + Element Plus + Pinia + ECharts
- 数据库：MySQL 8（测试使用 H2 内存库）

> 当前阶段：**工程脚手架**。已完成登录认证骨架、统一响应/异常、JWT、用户列表、动态数据源测试（PoC），以及前端登录页、主布局、ECharts 示例、路由守卫。业务模块在 `docs/需求与功能规划.md` 中按 P0/P1/P2 规划。

---

## 目录结构

```
.
├── AGENTS.md                  协作约定
├── README.md
├── docs/
│   └── 需求与功能规划.md      功能范围、数据模型、里程碑
├── backend/                   Spring Boot 后端
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/lowcode/viz/
│       │   ├── common/        统一返回、异常处理
│       │   ├── config/        MyBatis-Plus、CORS、Security
│       │   ├── security/      JWT、过滤器、401/403 处理
│       │   ├── module/
│       │   │   ├── auth/      登录、当前用户
│       │   │   ├── system/    用户实体与接口
│       │   │   └── health/    健康检查
│       │   └── datasource/    动态数据源连接测试（PoC）
│       ├── main/resources/    application.yml、db/schema-mysql.sql
│       └── test/              H2 测试配置与单元测试
├── frontend/                  Vue 3 前端
│   ├── src/
│   │   ├── api/               auth 接口
│   │   ├── layouts/           主布局
│   │   ├── router/            路由 + 守卫
│   │   ├── stores/            Pinia（用户）
│   │   ├── utils/             request / auth / format
│   │   └── views/             登录、工作台、占位页、404
│   └── vite.config.ts         /api 代理到 8080
└── .tools/                    本地工具链（已 gitignore）
```

---

## 环境要求

| 工具 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | 本机：`C:\Program Files\Zulu\zulu-21` |
| Maven | 3.9+ | 本机：`D:\Low cdvp\.tools\apache-maven-3.9.9`（未加入 PATH） |
| Node.js | 20+ | 本机：DSH 自带 v24.21.0 |
| pnpm | 10+ | 本机：DSH 自带 11.28.5 |
| MySQL | 8.0 | 运行后端需要；仅跑测试不需要 |

---

## 快速开始

### 1. 后端

```powershell
$env:JAVA_HOME = "C:\Program Files\Zulu\zulu-21"
$env:PATH = "$env:JAVA_HOME\bin;" + $env:PATH
$mvn = "D:\Low cdvp\.tools\apache-maven-3.9.9\bin\mvn.cmd"

cd backend
& $mvn test          # 使用 H2，不需要 MySQL
& $mvn spring-boot:run
```

默认端口 `8080`。运行前请先创建 MySQL 库并导入 `backend/src/main/resources/db/schema-mysql.sql`：

```sql
CREATE DATABASE lowcode_viz DEFAULT CHARACTER SET utf8mb4;
```

数据源连接信息在 `backend/src/main/resources/application.yml`（默认 root/root）。

### 2. 前端

```powershell
cd frontend
# 本机 PATH 中没有 node/pnpm，因此用绝对路径调用；已配置好 Node 环境的机器直接 pnpm install / pnpm dev 即可
$node = "C:\Users\17743\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\node\bin\node.exe"
$pnpm = "C:\Users\17743\.dsh\dsh-runtimes\dsh-primary-runtime\dependencies\pnpm\bin\pnpm.mjs"
& $node $pnpm install
& $node $pnpm dev
```

访问 http://localhost:5173 （或 http://127.0.0.1:5173 ），`/api` 已代理到 `http://localhost:8080`。
后端 CORS 放行 `http://localhost:*` 与 `http://127.0.0.1:*`，因此两种地址都能正常登录。

### 3. 默认账号

| 用户名 | 密码 | 角色 |
|---|---|---|
| admin | 123456 | ADMIN |

> 脚手架阶段使用内存 demo 用户（`app.demo-user`），后续将切换为数据库用户表 + 角色权限。

---

## 已验证命令

最近一次验证（2026-11-23）全部通过：

| 命令 | 说明 | 结果 |
|---|---|---|
| `mvn test` | 后端单元/集成测试（H2） | 16 个用例，0 失败 |
| `mvn -DskipTests package` | 打包 | BUILD SUCCESS |
| `pnpm build` | `vue-tsc --noEmit` 类型检查 + 生产构建 | exit 0 |
| `pnpm test` | 前端单元测试（Vitest） | 1 个文件 / 6 个用例通过 |

另做了浏览器端到端冒烟：登录 `admin/123456` → 工作台（统计卡片 + ECharts 柱状图）→ 菜单切换到数据源占位页 → 退出登录 → 未登录访问 `/workbench` 被守卫重定向到 `/login?redirect=/workbench`。

---

## 接口约定

- 统一前缀 `/api`，响应结构：

```json
{ "code": 0, "message": "ok", "data": {} }
```

- `code=0` 成功；认证失败 HTTP 401、参数错误 HTTP 400、服务端错误 HTTP 500。
- 已实现接口：

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT |
| GET | `/api/auth/me` | 登录 | 当前用户信息 |
| GET | `/api/health` | 公开 | 健康检查 |
| GET | `/api/system/users` | ADMIN | 用户列表 |
| POST | `/api/datasource/test` | 登录 | 动态数据源连接测试 |

---

## 后续计划

按 `docs/需求与功能规划.md` 的 P0 清单推进：数据源管理 → 数据集管理 → 可视化设计器 → 页面发布/分享 → 查看端 → 系统管理。

## 协作约定

见 `AGENTS.md`：每次改动必须提交 commit；每次改动必须补测试并确保全部通过后再交付。
