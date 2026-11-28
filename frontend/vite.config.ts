import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// Vite 配置：@ 别名指向 src，开发端口 5173，/api 代理到后端 8080
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    // 编辑器/工具保存文件时会生成临时目录（如 .api.ts.4756.xxx.tmpdir），
    // Windows 上这些目录常处于占用状态，被 Vite 监听到会直接 EBUSY 崩溃，故忽略。
    watch: {
      ignored: ['**/.*.tmpdir/**', '**/*.tmp', '**/*~'],
    },
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
