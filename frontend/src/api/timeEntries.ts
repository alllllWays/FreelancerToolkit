import type {
  ManualTimeEntryRequest,
  PageResult,
  StartTimerRequest,
  TimeEntryInfo,
  TimeEntryUpdateRequest,
} from '@/types'
import { request } from '@/utils/request'

/**
 * 时间记录列表查询参数。
 * page 为 1 起始；start_date / end_date 为 YYYY-MM-DD，按记录的开始时间过滤（含端点）。
 */
export interface TimeEntryListParams {
  page?: number
  size?: number
  project_id?: string
  start_date?: string
  end_date?: string
}

export function listTimeEntries(
  params: TimeEntryListParams,
): Promise<PageResult<TimeEntryInfo>> {
  return request<PageResult<TimeEntryInfo>>({
    method: 'get',
    url: '/v1/time-entries',
    params,
  })
}

/**
 * 当前进行中的计时记录；没有进行中记录时返回 null。
 *
 * 注意：后端 ApiResponse 标了 @JsonInclude(NON_NULL)，data 为 null 时
 * 整个 data 键会被省略，解包结果是 undefined 而非 null。
 * 这里统一归一化为 null，避免调用方用 !== null 判断时把"空闲"误判成"计时中"。
 */
export async function getRunningTimeEntry(): Promise<TimeEntryInfo | null> {
  const data = await request<TimeEntryInfo | null | undefined>({
    method: 'get',
    url: '/v1/time-entries/running',
  })
  return data ?? null
}

/** 已有进行中记录时后端返回 409「A timer is already running」。 */
export function startTimer(payload: StartTimerRequest): Promise<TimeEntryInfo> {
  return request<TimeEntryInfo>({ method: 'post', url: '/v1/time-entries/start', data: payload })
}

/** 记录已停止时后端返回 409「Timer already stopped」。 */
export function stopTimer(id: string): Promise<TimeEntryInfo> {
  return request<TimeEntryInfo>({ method: 'post', url: `/v1/time-entries/${id}/stop` })
}

/** 手动补录。end_time 必填，禁止借此创建"进行中"记录。 */
export function createManualTimeEntry(
  payload: ManualTimeEntryRequest,
): Promise<TimeEntryInfo> {
  return request<TimeEntryInfo>({ method: 'post', url: '/v1/time-entries', data: payload })
}

/** 编辑已完成记录；编辑进行中的记录后端返回 409。 */
export function updateTimeEntry(
  id: string,
  payload: TimeEntryUpdateRequest,
): Promise<TimeEntryInfo> {
  return request<TimeEntryInfo>({ method: 'put', url: `/v1/time-entries/${id}`, data: payload })
}

/** 硬删除（区别于客户/项目的软删除）。 */
export function deleteTimeEntry(id: string): Promise<void> {
  return request<void>({ method: 'delete', url: `/v1/time-entries/${id}` })
}
