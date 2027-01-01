import type { ProjectDistributionReport, WorkHoursPeriod, WorkHoursReport } from '@/types'
import { request } from '@/utils/request'

/**
 * 工时报表：period 仅接受 'week'（本自然周，周一起）或 'month'（本自然月）。
 * 后端对无数据返回空 daily_stats 与 0，不抛异常。
 */
export function getWorkHoursReport(period: WorkHoursPeriod): Promise<WorkHoursReport> {
  return request<WorkHoursReport>({
    method: 'get',
    url: '/v1/reports/work-hours',
    params: { period },
  })
}

/**
 * 项目工时分布：start_date / end_date 为 YYYY-MM-DD，按记录开始时间过滤（含端点）。
 * 后端用最大余额法计算 percentage，合计恰为 100.0。
 */
export function getProjectDistribution(
  startDate: string,
  endDate: string,
): Promise<ProjectDistributionReport> {
  return request<ProjectDistributionReport>({
    method: 'get',
    url: '/v1/reports/project-distribution',
    params: { start_date: startDate, end_date: endDate },
  })
}
