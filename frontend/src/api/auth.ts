import type { LoginRequest, LoginResponse, RegisterRequest, RegisterResponse } from '@/types'
import { request } from '@/utils/request'

/** 注册。后端返回 201 与用户基本信息。 */
export function registerApi(payload: RegisterRequest): Promise<RegisterResponse> {
  return request<RegisterResponse>({
    url: '/v1/auth/register',
    method: 'POST',
    data: payload,
  })
}

/** 登录。返回 access/refresh token 与用户信息。 */
export function loginApi(payload: LoginRequest): Promise<LoginResponse> {
  return request<LoginResponse>({
    url: '/v1/auth/login',
    method: 'POST',
    data: payload,
  })
}

/** 登出。后端撤销 Refresh Token；请求体必传 refresh_token。 */
export function logoutApi(refreshToken: string): Promise<void> {
  return request<void>({
    url: '/v1/auth/logout',
    method: 'POST',
    data: { refresh_token: refreshToken },
  })
}
