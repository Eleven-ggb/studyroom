import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus, { ElMessageBox } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'

import App from './App.vue'
import router from './router'

// 样式加载顺序：Element Plus 基底 -> 项目全局样式（后者覆盖主题变量）
import 'element-plus/dist/index.css'
import '@/styles/index.css'
import '@/styles/admin-pages.css'

/**
 * MessageBox 兜底挂到 body。
 *
 * 与 el-dialog 同理：默认就地渲染，一旦祖先（页面根节点）带 transform/动画，
 * 它就会成为 position: fixed 的包含块，遮罩只覆盖内容区而不是整屏。
 * 这里统一注入 appendToBody，调用点无需逐个传参。
 */
const boxConfirm = ElMessageBox.confirm
const boxAlert = ElMessageBox.alert
ElMessageBox.confirm = (message, title, options) =>
  boxConfirm(message, title, { appendToBody: true, ...options })
ElMessageBox.alert = (message, title, options) =>
  boxAlert(message, title, { appendToBody: true, ...options })

const app = createApp(App)

// 全量注册：Element Plus（中文语言包）、Pinia、Vue Router
app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })

app.mount('#app')
