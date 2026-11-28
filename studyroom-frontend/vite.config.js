import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  // 开发态代理目标：.env.development 中的后端地址，缺省回落本机 8080
  const apiTarget = env.VITE_API_BASE_URL || 'http://localhost:8080'

  return {
    plugins: [vue()],

    resolve: {
      // @ -> src，全项目统一使用绝对别名，避免 ../../.. 相对路径
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
      extensions: ['.js', '.json', '.vue'],
    },

    server: {
      port: 5173,
      // 端口被占用时顺延，不直接失败
      strictPort: false,
      proxy: {
        // 后端接口本身以 /api 开头（C 端 /api、B 端 /api/admin），因此不做 rewrite
        '/api': {
          target: apiTarget,
          changeOrigin: true,
        },
      },
    },

    build: {
      outDir: 'dist',
      assetsDir: 'assets',
      sourcemap: false,
    },
  }
})
