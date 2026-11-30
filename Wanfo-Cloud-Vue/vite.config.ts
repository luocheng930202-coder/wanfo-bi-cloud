import { defineConfig, loadEnv } from 'vite'
import path from 'path'
import fs from 'node:fs'
import createVitePlugins from './vite/plugins'

// https://vitejs.dev/config/
export default defineConfig(({ mode, command }) => {
  const env = loadEnv(mode, process.cwd())
  const baseUrl = env.VITE_GATEWAY_API_TARGET || 'http://127.0.0.1:8080'
  const { VITE_APP_ENV } = env
  // Existing local development retains its private panels; production stays explicit.
  const localDevRoot=path.resolve(__dirname,'../.local/enterprise/frontend')
  const developmentRoot=command==='serve' && fs.existsSync(path.join(localDevRoot,'index.ts'))?localDevRoot:undefined
  const privateRoot=process.env.WANFO_ENTERPRISE_FRONTEND_ROOT || developmentRoot
  const edition=process.env.WANFO_EDITION || (developmentRoot?'enterprise':'community')
  if(!['community','enterprise'].includes(edition))throw Error('WANFO_EDITION must be community or enterprise')
  const enterpriseEntry=edition==='enterprise'?path.resolve(privateRoot || '', 'index.ts'):path.resolve(__dirname,'src/editions/enterprise.ts')
  if(edition==='enterprise' && (!privateRoot || !fs.existsSync(enterpriseEntry)))throw Error('Enterprise build requires a separate private frontend entry')
  return {
    // 部署生产环境和开发环境下的URL。
    // 默认情况下，vite 会假设你的应用是被部署在一个域名的根路径上
    // 例如 https://www.ruoyi.vip/。如果应用被部署在一个子路径上，你就需要用这个选项指定这个子路径。例如，如果你的应用被部署在 https://www.ruoyi.vip/admin/，则设置 baseUrl 为 /admin/。
    base: VITE_APP_ENV === 'production' ? '/' : '/',
    plugins: createVitePlugins(env, command === 'build'),
    resolve: {
      // https://cn.vitejs.dev/config/#resolve-alias
      alias: {
        '@wanfo/enterprise':enterpriseEntry,
        // 设置路径
        '~': path.resolve(__dirname, './'),
        // 设置别名
        '@': path.resolve(__dirname, './src')
      },
      dedupe:['vue','element-plus'],
      // https://cn.vitejs.dev/config/#resolve-extensions
      extensions: ['.mjs', '.js', '.ts', '.jsx', '.tsx', '.json', '.vue']
    },
    // 打包配置
    build: {
      // https://vite.dev/config/build-options.html
      sourcemap: command === 'build' ? false : 'inline',
      outDir: 'dist',
      assetsDir: 'assets',
      chunkSizeWarningLimit: 2000,
      rollupOptions: {
        output: {
          chunkFileNames: 'static/js/[name]-[hash].js',
          entryFileNames: 'static/js/[name]-[hash].js',
          assetFileNames: 'static/[ext]/[name]-[hash].[ext]'
        }
      }
    },
    // vite 相关配置
    server: {
      port: Number(env.VITE_DEV_PORT || 80),
      host: true,
      open: true,
      proxy: {
        // https://cn.vitejs.dev/config/#server-proxy
        '/dev-api/bi': {
          target: env.VITE_BI_API_TARGET || 'http://127.0.0.1:9206',
          changeOrigin: true,
          rewrite: (p) => p.replace(/^\/dev-api/, '')
        },
        '/dev-api': {
          target: baseUrl,
          changeOrigin: true,
          rewrite: (p) => p.replace(/^\/dev-api/, '')
        }
      }
    },
    css: {
      postcss: {
        plugins: [
          {
            postcssPlugin: 'internal:charset-removal',
            AtRule: {
              charset: (atRule: any) => {
                if (atRule.name === 'charset') {
                  atRule.remove()
                }
              }
            }
          }
        ]
      }
    }
  }
})
