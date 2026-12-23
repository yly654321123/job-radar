import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElConfigProvider, ElDatePicker, ElDialog, ElDrawer, ElInput, ElOption, ElSelect } from 'element-plus'
import 'element-plus/dist/index.css'
import './styles.css'
import App from './App.vue'
import router from './router'

const app = createApp(App)
app.use(createPinia())
app.use(router)
// 按需注册实际用到的组件，避免把整套 Element Plus 打进首屏包
for (const c of [ElConfigProvider, ElDatePicker, ElDialog, ElDrawer, ElInput, ElOption, ElSelect]) {
  app.component(c.name, c)
}
app.mount('#app')
