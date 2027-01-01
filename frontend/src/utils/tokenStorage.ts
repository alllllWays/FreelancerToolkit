/**
 * Token 持久化。
 *
 * Phase 1 取舍：Refresh Token 存 localStorage（PRD US-012 明确要求）。
 * 生产环境应改为 HttpOnly Cookie + BFF，避免 XSS 窃取 Token。
 */
const ACCESS_TOKEN_KEY = 'ft_access_token'
const REFRESH_TOKEN_KEY = 'ft_refresh_token'

export const tokenStorage = {
  getAccessToken(): string | null {
    return localStorage.getItem(ACCESS_TOKEN_KEY)
  },

  getRefreshToken(): string | null {
    return localStorage.getItem(REFRESH_TOKEN_KEY)
  },

  setTokens(accessToken: string, refreshToken?: string | null): void {
    localStorage.setItem(ACCESS_TOKEN_KEY, accessToken)
    if (refreshToken) {
      localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken)
    }
  },

  clear(): void {
    localStorage.removeItem(ACCESS_TOKEN_KEY)
    localStorage.removeItem(REFRESH_TOKEN_KEY)
  },
}
