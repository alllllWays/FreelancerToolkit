import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { loginApi, logoutApi } from '@/api/auth'
import type { LoginRequest, UserInfo } from '@/types'
import { tokenStorage } from '@/utils/tokenStorage'

const USER_KEY = 'ft_user'

function loadUser(): UserInfo | null {
  const raw = localStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as UserInfo
  } catch {
    localStorage.removeItem(USER_KEY)
    return null
  }
}

/**
 * 认证状态。
 * accessToken / refreshToken 由 tokenStorage 落盘，user 信息单独缓存用于顶栏展示。
 */
export const useAuthStore = defineStore('auth', () => {
  const user = ref<UserInfo | null>(loadUser())

  const isAuthenticated = computed(() => Boolean(tokenStorage.getAccessToken()))
  const userName = computed(() => user.value?.name ?? '')
  const userEmail = computed(() => user.value?.email ?? '')

  function persistLogin(accessToken: string, refreshToken: string, info: UserInfo): void {
    tokenStorage.setTokens(accessToken, refreshToken)
    user.value = info
    localStorage.setItem(USER_KEY, JSON.stringify(info))
  }

  async function login(payload: LoginRequest): Promise<void> {
    const resp = await loginApi(payload)
    persistLogin(resp.access_token, resp.refresh_token, resp.user)
  }

  /** 注册成功后由页面调用 login，保持单一登录入口。 */
  function clearAuth(): void {
    tokenStorage.clear()
    user.value = null
    localStorage.removeItem(USER_KEY)
  }

  /**
   * 登出：尽力通知后端撤销 Refresh Token；无论成功失败都清理本地状态。
   */
  async function logout(): Promise<void> {
    const refreshToken = tokenStorage.getRefreshToken()
    if (refreshToken) {
      try {
        await logoutApi(refreshToken)
      } catch {
        // 后端撤销失败不阻塞本地登出
      }
    }
    clearAuth()
  }

  return {
    user,
    isAuthenticated,
    userName,
    userEmail,
    login,
    logout,
    clearAuth,
  }
})
