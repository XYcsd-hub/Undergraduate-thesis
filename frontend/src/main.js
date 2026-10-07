import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import { Delete, Edit, Plus, Refresh, SwitchButton } from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'
import './assets/styles.css'

const app = createApp(App)

for (const [key, component] of Object.entries({ Delete, Edit, Plus, Refresh, SwitchButton })) {
  app.component(key, component)
}

app.use(ElementPlus)
app.use(router)
app.mount('#app')
