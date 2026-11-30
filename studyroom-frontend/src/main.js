import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus, { ElMessageBox } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'

import App from './App.vue'
import router from './router'

// 样式加载顺序：Element Plus 基底 -> 项目全局样式（后者覆盖主题变量）
import 'element-plus/dist/index.css'
import '@/styles/index.css'
import '@/styles/c-tokens.css'
import '@/styles/admin-pages.css'
import '@/styles/message-box.css'

/**
 * MessageBox 全局收口：挂载点 + 语义。
 *
 * <p><b>appendToBody：</b>默认就地渲染，一旦祖先（页面根节点）带 transform/动画，
 * 它就会成为 position: fixed 的包含块，遮罩只覆盖内容区而不是整屏。</p>
 *
 * <p><b>type 由「危不危险」推导，而不是让每个调用点自己记：</b>25 个确认弹窗如果
 * 各写各的 type，迟早出现「删帖子是黄三角、删评论是蓝 i」这种同一件事两种表达。
 * 这里统一读 confirmButtonClass 里的 danger：</p>
 * <ul>
 *   <li>危险（删除 / 强制取消 / 停用）→ warning 图标，由 CSS 染成红色圆形</li>
 *   <li>其余（发布 / 代核销 / 解封 / 退出）→ info 图标，蓝色圆形</li>
 * </ul>
 * <p>配色与排版规则集中在 styles/message-box.css，调用点不感知。</p>
 */
const decorate = (options = {}) => {
  const danger = String(options.confirmButtonClass || '').includes('danger')
  return {
    appendToBody: true,
    ...options,
    type: danger ? 'warning' : 'info',
    customClass: ['mb', danger ? 'mb--danger' : 'mb--info', options.customClass]
      .filter(Boolean)
      .join(' '),
  }
}

const boxConfirm = ElMessageBox.confirm
const boxAlert = ElMessageBox.alert
ElMessageBox.confirm = (message, title, options) => boxConfirm(message, title, decorate(options))
ElMessageBox.alert = (message, title, options) => boxAlert(message, title, decorate(options))

const app = createApp(App)

// 全量注册：Element Plus（中文语言包）、Pinia、Vue Router
app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })

app.mount('#app')
