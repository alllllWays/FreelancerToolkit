import type {
  PageResult,
  ProjectCreateRequest,
  ProjectInfo,
  ProjectStatus,
  ProjectStatusUpdateRequest,
  ProjectUpdateRequest,
} from '@/types'
import { request } from '@/utils/request'

/**
 * 项目列表查询参数。
 * page 为 1 起始；status 非法值后端返回 400；search 按项目名称不区分大小写包含匹配。
 */
export interface ProjectListParams {
  page?: number
  size?: number
  client_id?: string
  status?: ProjectStatus | ''
  search?: string
}

export function listProjects(params: ProjectListParams): Promise<PageResult<ProjectInfo>> {
  return request<PageResult<ProjectInfo>>({
    method: 'get',
    url: '/v1/projects',
    params,
  })
}

/** 详情接口会额外返回累计工时 total_minutes。 */
export function getProject(id: string): Promise<ProjectInfo> {
  return request<ProjectInfo>({ method: 'get', url: `/v1/projects/${id}` })
}

export function createProject(payload: ProjectCreateRequest): Promise<ProjectInfo> {
  return request<ProjectInfo>({ method: 'post', url: '/v1/projects', data: payload })
}

export function updateProject(id: string, payload: ProjectUpdateRequest): Promise<ProjectInfo> {
  return request<ProjectInfo>({ method: 'put', url: `/v1/projects/${id}`, data: payload })
}

/** 非法流转后端返回 409；前端已按状态机禁用非法目标作为第一道防线。 */
export function updateProjectStatus(
  id: string,
  payload: ProjectStatusUpdateRequest,
): Promise<ProjectInfo> {
  return request<ProjectInfo>({ method: 'put', url: `/v1/projects/${id}/status`, data: payload })
}

/** 后端为软归档（is_archived=true），归档后不再出现在列表中。 */
export function archiveProject(id: string): Promise<void> {
  return request<void>({ method: 'delete', url: `/v1/projects/${id}` })
}
