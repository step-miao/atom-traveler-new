import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

// 前端独立位于 frontend/，.env 仍放在仓库根目录（与后端共用），通过 envDir 指向上级目录读取。
const repositoryRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, repositoryRoot, '')
  const backendUrl = env.BACKEND_URL || 'http://127.0.0.1:8080'

  return {
    plugins: [vue()],
    envDir: repositoryRoot,
    server: {
      port: 5173,
      proxy: {
        // 前后端分离：所有 /api 请求代理到 Spring Boot 后端
        '/api': {
          target: backendUrl,
          changeOrigin: true
        }
      }
    }
  }
})
