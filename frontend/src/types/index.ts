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
 * 项目状态枚举，取值必须与后端 ProjectStatus 完全一致。
 * COMPLETED / CANCELLED 为终态，不可再流转。
 */
export type ProjectStatus = 'ACTIVE' | 'PAUSED' | 'COMPLETED' | 'CANCELLED'

/**
 * 项目实体（后端 ProjectResponse）。
 * 注意 total_minutes 仅在详情接口 GET /v1/projects/{id} 中填充，
 * 列表接口返回 null（后端为分页性能不做逐行聚合）。
 */
export interface ProjectInfo {
  id: string
  name: string
  client_id: string | null
  client_name: string | null
  description: string | null
  status: ProjectStatus
  budget: number | null
  /** YYYY-MM-DD */
  deadline: string | null
  total_minutes: number | null
  created_at: string
  updated_at: string
}

/** 项目创建载荷。status 缺省时后端按 ACTIVE 处理。 */
export interface ProjectCreateRequest {
  name: string
  client_id: string | null
  description: string
  status?: ProjectStatus
  budget: number | null
  /** YYYY-MM-DD */
  deadline: string | null
}

/**
 * 项目基本信息更新载荷（不含状态，状态走单独的流转接口）。
 * 后端仅对非 null 字段赋值，因此 budget/deadline 传 null 表示"不修改"而非"清空"。
 */
export interface ProjectUpdateRequest {
  name: string
  client_id: string | null
  description: string
  budget: number | null
  deadline: string | null
}

export interface ProjectStatusUpdateRequest {
  status: ProjectStatus
}

/**
 * 时间记录实体（后端 TimeEntryResponse）。
 * end_time / duration_minutes 为 null 表示该记录仍在计时中；
 * project_name 由服务端批量回填，可能为 null（极端情况下项目已不存在）。
 */
export interface TimeEntryInfo {
  id: string
  project_id: string
  project_name: string | null
  start_time: string
  end_time: string | null
  duration_minutes: number | null
  description: string | null
  created_at: string
}

/** 开始计时载荷。start_time 由服务端生成，不信任客户端时钟。 */
export interface StartTimerRequest {
  project_id: string
  description: string
}

/**
 * 手动补录载荷。start_time / end_time 为 ISO-8601 带时区偏移字符串。
 * 后端约束：end 必须晚于 start、时长不超过 24 小时、start 不得晚于当前时间（含 5 分钟容差）。
 */
export interface ManualTimeEntryRequest {
  project_id: string
  start_time: string
  end_time: string
  description: string
}

/**
 * 编辑时间记录载荷（仅已完成记录可编辑，进行中记录后端返回 409）。
 * 后端仅对非 null 字段赋值，description 传空串表示清空。
 */
export interface TimeEntryUpdateRequest {
  start_time: string
  end_time: string
  description: string
}

/** 工时报表周期，取值必须与后端 ReportService 一致。 */
export type WorkHoursPeriod = 'week' | 'month'

/** 每日工时明细（后端 DailyStat，date 为 YYYY-MM-DD）。 */
export interface DailyStat {
  date: string
  minutes: number
  hours: number
}

/** 工时报表（后端 WorkHoursReportResponse）。 */
export interface WorkHoursReport {
  total_minutes: number
  total_hours: number
  daily_stats: DailyStat[]
}

/** 项目工时分布单项（后端 ProjectDistributionItem）。 */
export interface ProjectDistributionItem {
  project_id: string
  project_name: string
  minutes: number
  percentage: number
}

/** 项目工时分布（后端 ProjectDistributionResponse）。 */
export interface ProjectDistributionReport {
  total_minutes: number
  distribution: ProjectDistributionItem[]
}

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
