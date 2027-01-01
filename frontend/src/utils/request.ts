import axios, {
  type AxiosError,
  type AxiosInstance,
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from 'axios'

import type { ApiResponse, FieldError, RefreshResponse } from '@/types'
import { ApiError } from '@/types'
import { tokenStorage } from '@/utils/tokenStorage'

/** 认证相关路径：这些请求自身失败（如登录密码错误）不触发刷新重试。 */
const AUTH_PATHS = ['/api/v1/auth/login', '/api/v1/auth/register', '/api/v1/auth/refresh']

/**
 * 刷新失败（含 Refresh Token 过期/被撤销）时的回调。
 * 由 main.ts 注册为跳转登录页，避免本模块直接 import router 造成循环依赖。
 */
let onUnauthorized: (() => void) | null = null

export function setUnauthorizedHandler(handler: () => void): void {
  onUnauthorized = handler
}

export const http: AxiosInstance = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

// 请求拦截器：自动携带 Access Token
http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = tokenStorage.getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// ---------- 401 单飞刷新 ----------

let isRefreshing = false
let refreshQueue: Array<(token: string | null) => void> = []

function flushQueue(token: string | null): void {
  refreshQueue.forEach((cb) => cb(token))
  refreshQueue = []
}

/** 用裸 axios 调用刷新接口，避免走 http 实例的拦截器造成递归。 */
async function doRefresh(): Promise<string> {
  const refreshToken = tokenStorage.getRefreshToken()
  if (!refreshToken) {
    throw new Error('No refresh token')
  }
  const resp = await axios.post<ApiResponse<RefreshResponse>>('/api/v1/auth/refresh', {
    refresh_token: refreshToken,
  })
  const body = resp.data
  tokenStorage.setTokens(body.data.access_token, body.data.refresh_token)
  return body.data.access_token
}

function isAuthPath(url?: string): boolean {
  if (!url) return false
  return AUTH_PATHS.some((p) => url.includes(p))
}

interface RetryableConfig extends AxiosRequestConfig {
  _retry?: boolean
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const original = error.config as RetryableConfig | undefined
    const status = error.response?.status ?? 0

    // 仅对 401、非认证接口、未重试过的请求做刷新
    if (!original || status !== 401 || original._retry || isAuthPath(original.url)) {
      return Promise.reject(normalizeError(error))
    }

    if (isRefreshing) {
      // 已有刷新在进行：排队，等刷新完成后用新 Token 重放
      return new Promise((resolve, reject) => {
        refreshQueue.push((token) => {
          if (!token) {
            reject(normalizeError(error))
            return
          }
          original._retry = true
          original.headers = { ...(original.headers ?? {}), Authorization: `Bearer ${token}` }
          resolve(http(original))
        })
      })
    }

    isRefreshing = true
    original._retry = true
    try {
      const newToken = await doRefresh()
      flushQueue(newToken)
      original.headers = { ...(original.headers ?? {}), Authorization: `Bearer ${newToken}` }
      return await http(original)
    } catch {
      flushQueue(null)
      tokenStorage.clear()
      onUnauthorized?.()
      return Promise.reject(normalizeError(error))
    } finally {
      isRefreshing = false
    }
  },
)

/** 把 axios 错误归一化为 ApiError，携带后端 code 与字段错误。 */
function normalizeError(error: AxiosError<ApiResponse<unknown>>): ApiError {
  const resp = error.response
  const data = resp?.data as ApiResponse<unknown> | undefined
  const fieldErrors: FieldError[] = Array.isArray(data?.errors)
    ? (data!.errors as FieldError[])
    : []
  const message =
    data?.message ?? (resp ? `Request failed with status ${resp.status}` : 'Network error')
  return new ApiError(resp?.status ?? 0, data?.code ?? resp?.status ?? 0, message, fieldErrors)
}

/**
 * 业务请求薄封装：自动解包 ApiResponse.data，并把错误归一化为 ApiError。
 * 泛型 T 为 data 的类型，保证调用方类型安全。
 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const resp = await http.request<ApiResponse<T>>(config)
  return resp.data.data
}

export default http
