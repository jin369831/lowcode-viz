import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vitest/config'

// Vitest 配置：node 环境（纯逻辑单测），只收集 src 下的 *.spec.ts。
// 引入 vue 插件是为了让单测可以直接 import 渲染器注册表（内部会 import .vue 组件）。
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  test: {
    environment: 'node',
    include: ['src/**/*.spec.ts'],
  },
})
