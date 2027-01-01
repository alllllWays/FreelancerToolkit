/** 后端统一响应包装体。 */
export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  timestamp?: string
  errors?: FieldError[]
}

/** 字段级校验错误。field 为后端 Java 属性名（如 email、password、name）。 */
export interface FieldError {
  field: string
  message: string
}

/** 分页结果。 */
export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  size: number
  total_pages: number
}

export interface UserInfo {
  id: string
  email: string
  name: string
}

export interface LoginResponse {
  access_token: string
  refresh_token: string
  expires_in: number
  user: UserInfo
}

export interface RefreshResponse {
  access_token: string
  refresh_token: string
  expires_in: number
}

export interface RegisterResponse {
  id: string
  email: string
  name: string
}

export interface RegisterRequest {
  email: string
  password: string
  name: string
}

export interface LoginRequest {
  email: string
  password: string
}

/** 客户实体（后端 ClientResponse，字段为 snake_case）。可选字段后端可能返回 null。 */
export interface ClientInfo {
  id: string
  name: string
  email: string | null
  phone: string | null
  address: string | null
  notes: string | null
  created_at: string
  updated_at: string
}

/**
 * 客户创建/更新载荷。
 * 表单一次性提交全部字段：可选字段留空提交空串而非 null，
 * 这样编辑时才能真正清空（后端 update 仅对非 null 字段赋值）。
 */
export interface ClientCreateRequest {
  name: string
  email: string
  phone: string
  address: string
  notes: string
}

export type ClientUpdateRequest = ClientCreateRequest

/**
 * 归一化后的 API 错误。
 * fieldErrors 便于表单逐字段展示后端返回的 400 校验错误。
 */
export class ApiError extends Error {
  readonly status: number
  readonly code: number
  readonly fieldErrors: FieldError[]

  constructor(status: number, code: number, message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }

  /** 按字段名取第一条错误信息，用于表单 :error 绑定。 */
  fieldMessage(field: string): string | undefined {
    return this.fieldErrors.find((e) => e.field === field)?.message
  }
}
