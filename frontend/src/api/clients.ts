import type {
  ClientCreateRequest,
  ClientInfo,
  ClientUpdateRequest,
  PageResult,
} from '@/types'
import { request } from '@/utils/request'

/**
 * 客户列表查询参数。
 * page 为 1 起始（与后端一致）；search 仅按客户名称做不区分大小写的包含匹配。
 */
export interface ClientListParams {
  page?: number
  size?: number
  search?: string
}

export function listClients(params: ClientListParams): Promise<PageResult<ClientInfo>> {
  return request<PageResult<ClientInfo>>({
    method: 'get',
    url: '/v1/clients',
    params,
  })
}

export function getClient(id: string): Promise<ClientInfo> {
  return request<ClientInfo>({ method: 'get', url: `/v1/clients/${id}` })
}

export function createClient(payload: ClientCreateRequest): Promise<ClientInfo> {
  return request<ClientInfo>({ method: 'post', url: '/v1/clients', data: payload })
}

export function updateClient(id: string, payload: ClientUpdateRequest): Promise<ClientInfo> {
  return request<ClientInfo>({ method: 'put', url: `/v1/clients/${id}`, data: payload })
}

/** 后端为软删除，成功返回 200 且 data 为 null。 */
export function deleteClient(id: string): Promise<void> {
  return request<void>({ method: 'delete', url: `/v1/clients/${id}` })
}
