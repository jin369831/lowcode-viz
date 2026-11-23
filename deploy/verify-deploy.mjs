#!/usr/bin/env node
/**
 * 部署配置静态校验（无第三方依赖）。
 *
 * 本机没有 Docker 时，至少保证编排文件、Dockerfile、Nginx 配置与构建产物的
 * 关键约定一致；有 Docker 时额外执行 `docker compose config` 做官方解析。
 *
 * 用法：node deploy/verify-deploy.mjs
 */
import { existsSync, readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const checks = [];

function check(name, fn) {
  try {
    const detail = fn();
    checks.push({ name, ok: true, detail: detail ?? '' });
  } catch (err) {
    checks.push({ name, ok: false, detail: err instanceof Error ? err.message : String(err) });
  }
}

function read(rel) {
  const file = join(root, rel);
  if (!existsSync(file)) throw new Error(`缺少文件：${rel}`);
  return readFileSync(file, 'utf8');
}

function assert(cond, message) {
  if (!cond) throw new Error(message);
}

check('docker-compose.yml 可解析且包含三个服务', () => {
  const text = read('docker-compose.yml');
  for (const svc of ['mysql:', 'backend:', 'frontend:']) {
    assert(new RegExp(`^  ${svc}`, 'm').test(text), `缺少服务 ${svc}`);
  }
  assert(/healthcheck:/.test(text), 'mysql 缺少 healthcheck');
  assert(/condition: service_healthy/.test(text), 'backend 未等待 mysql 健康');
  assert(text.includes('${MYSQL_ROOT_PASSWORD'), '数据库密码未参数化');
  return 'mysql / backend / frontend + healthcheck';
});

check('compose 挂载的初始化脚本存在', () => {
  const text = read('docker-compose.yml');
  const mount = text.match(/\.\/backend\/src\/main\/resources\/db\/(schema-mysql\.sql)/);
  assert(mount, '未挂载 schema-mysql.sql');
  assert(existsSync(join(root, 'backend/src/main/resources/db', mount[1])), 'schema-mysql.sql 不存在');
  return mount[1];
});

check('后端 Dockerfile 复制已构建 jar', () => {
  const text = read('backend/Dockerfile');
  const m = text.match(/COPY\s+(\S+\.jar)\s+\/app\/app\.jar/);
  assert(m, '未找到 COPY jar 指令');
  assert(existsSync(join(root, m[1])), `jar 不存在：${m[1]}（先执行 mvn package）`);
  assert(text.includes('EXPOSE 8080'), '未暴露 8080');
  assert(text.includes('HEALTHCHECK'), '缺少 HEALTHCHECK');
  return m[1];
});

check('前端 Dockerfile 复制 dist 与 nginx 配置', () => {
  const text = read('frontend/Dockerfile');
  assert(/COPY\s+frontend\/dist\s/.test(text), '未复制 frontend/dist');
  assert(/COPY\s+deploy\/nginx\.conf\s/.test(text), '未复制 deploy/nginx.conf');
  assert(existsSync(join(root, 'frontend/dist/index.html')), 'dist/index.html 不存在（先执行 pnpm build）');
  return 'dist + nginx.conf';
});

check('Nginx 配置包含 SPA 回落、API 代理与健康检查', () => {
  const text = read('deploy/nginx.conf');
  assert(/try_files\s+\$uri\s+\$uri\/\s+\/index\.html/.test(text), '缺少 SPA try_files 回落');
  assert(/proxy_pass\s+http:\/\/backend:8080\/api\//.test(text), '缺少 /api 反向代理');
  assert(text.includes('location = /healthz'), '缺少 /healthz');
  assert(/location \/assets\//.test(text), '缺少静态资源缓存策略');
  const opens = (text.match(/\{/g) ?? []).length;
  const closes = (text.match(/\}/g) ?? []).length;
  assert(opens === closes, `花括号不匹配（{ ${opens} / } ${closes}）`);
  return 'try_files + proxy_pass + healthz，花括号平衡';
});

check('.dockerignore 排除依赖与源码目录', () => {
  const text = read('.dockerignore');
  assert(text.includes('**/node_modules'), '未排除 node_modules');
  assert(text.includes('backend/src'), '未排除 backend/src');
  return '排除 node_modules 与源码';
});

check('.env.example 覆盖全部环境变量', () => {
  const compose = read('docker-compose.yml');
  const env = read('deploy/.env.example');
  const used = new Set([...compose.matchAll(/\$\{([A-Z0-9_]+)/g)].map((m) => m[1]));
  const declared = new Set(
    env
      .split(/\r?\n/)
      .filter((line) => line && !line.startsWith('#'))
      .map((line) => line.split('=')[0].trim()),
  );
  const missing = [...used].filter((key) => !declared.has(key));
  assert(missing.length === 0, `示例环境变量缺少：${missing.join(', ')}`);
  return `${used.size} 个变量齐全`;
});

check('docker compose config（有 Docker 时）', () => {
  try {
    execFileSync('docker', ['compose', 'version'], { stdio: 'pipe' });
  } catch {
    return '跳过：本机未安装 Docker';
  }
  const out = execFileSync('docker', ['compose', 'config', '--quiet'], {
    cwd: root,
    stdio: 'pipe',
    encoding: 'utf8',
  });
  return out.trim() || 'docker compose config 通过';
});

let failed = 0;
for (const c of checks) {
  console.log(`${c.ok ? 'PASS' : 'FAIL'}  ${c.name}${c.detail ? `  ->  ${c.detail}` : ''}`);
  if (!c.ok) failed += 1;
}

console.log(`\n${checks.length - failed}/${checks.length} 项通过`);
process.exit(failed === 0 ? 0 : 1);
