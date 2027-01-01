import ElementPlus from 'element-plus'
import { createPinia } from 'pinia'
import { createApp } from 'vue'

import 'element-plus/dist/index.css'
import '@/styles/main.css'

import App from '@/App.vue'
import router from '@/router'
import { useAuthStore } from '@/stores/auth'
import { setUnauthorizedHandler } from '@/utils/request'
import { tokenStorage } from '@/utils/tokenStorage'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)
app.use(ElementPlus)

/**
 * Access Token 失效且刷新失败时：清理本地状态并跳转登录页。
 * 在 pinia 安装后注册，确保 store 可用。
 */
const authStore = useAuthStore(pinia)
setUnauthorizedHandler(() => {
  authStore.clearAuth()
  tokenStorage.clear()
  const current = router.currentRoute.value
  if (current.name !== 'login') {
    void router.replace({
      name: 'login',
      query: current.fullPath === '/' ? {} : { redirect: current.fullPath },
    })
  }
})

app.mount('#app')
