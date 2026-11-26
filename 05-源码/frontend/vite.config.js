import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// C · 极简分栏壳 + 同源请求层（S02-2）。
// 后端地址只出现在这里的代理目标里；src/ 下一律写相对路径 /api/v1/...。
// 默认 8080；本机 WinNAT 保留段会临时占掉一段端口（例如 8067—8166），
// 遇到 EADDRINUSE 时用 VITE_API_TARGET 指到别的端口，不改源码：
//   $env:VITE_API_TARGET='http://127.0.0.1:8280'; npm run dev -- --port 5241 --strictPort
const BACKEND = process.env.VITE_API_TARGET || 'http://127.0.0.1:8080'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    // 本机 WinNAT 保留段占用了 5173/5174（EACCES 且不顺延），实测统一用 5241：
    // npm run dev -- --port 5241 --strictPort
    proxy: {
      // 后端无 context-path，路径原样转发，不 rewrite。
      '/api': { target: BACKEND, changeOrigin: false },
    },
  },
  preview: {
    port: 5174,
    proxy: {
      '/api': { target: BACKEND, changeOrigin: false },
    },
  },
  build: {
    outDir: 'dist',
    // 显式声明：每次构建先清空 dist，避免本机残留上一次的 hash 资源文件。
    emptyOutDir: true,
  },
})