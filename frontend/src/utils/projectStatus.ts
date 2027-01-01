import type { ProjectStatus } from '@/types'

/**
 * 前端状态机，必须与后端 ProjectStatus.TRANSITIONS 完全一致：
 * ACTIVE -> PAUSED / COMPLETED / CANCELLED
 * PAUSED -> ACTIVE / COMPLETED / CANCELLED
 * COMPLETED / CANCELLED -> 终态，无任何可流转目标
 *
 * 前端据此禁用非法流转按钮；后端 updateStatus 仍会用 409 兜底校验（双保险）。
 */
const TRANSITIONS: Record<ProjectStatus, ProjectStatus[]> = {
  ACTIVE: ['PAUSED', 'COMPLETED', 'CANCELLED'],
  PAUSED: ['ACTIVE', 'COMPLETED', 'CANCELLED'],
  COMPLETED: [],
  CANCELLED: [],
}

/** 全部状态，顺序与下拉选项一致。 */
export const ALL_STATUSES: ProjectStatus[] = ['ACTIVE', 'PAUSED', 'COMPLETED', 'CANCELLED']

/** 中文展示名。 */
export const STATUS_LABELS: Record<ProjectStatus, string> = {
  ACTIVE: '进行中',
  PAUSED: '已暂停',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}

/** el-tag 配色。 */
export const STATUS_TAG_TYPES: Record<ProjectStatus, 'success' | 'warning' | 'info' | 'danger'> = {
  ACTIVE: 'success',
  PAUSED: 'warning',
  COMPLETED: 'info',
  CANCELLED: 'danger',
}

/** 终态不可再变更状态。 */
export function isTerminal(status: ProjectStatus): boolean {
  return status === 'COMPLETED' || status === 'CANCELLED'
}

/** 当前状态允许流转到的目标状态列表。 */
export function allowedTargets(status: ProjectStatus): ProjectStatus[] {
  return TRANSITIONS[status] ?? []
}

/** 能否从 current 流转到 target（与后端 canTransitionTo 等价）。 */
export function canTransitionTo(current: ProjectStatus, target: ProjectStatus): boolean {
  return allowedTargets(current).includes(target)
}

/** 状态中文名，未知值原样返回，避免展示 undefined。 */
export function statusLabel(status: string | null | undefined): string {
  if (!status) return '—'
  return STATUS_LABELS[status as ProjectStatus] ?? status
}

/** 状态标签配色，未知值退回 info。 */
export function statusTagType(status: string | null | undefined): 'success' | 'warning' | 'info' | 'danger' {
  if (!status) return 'info'
  return STATUS_TAG_TYPES[status as ProjectStatus] ?? 'info'
}

/**
 * 进入终态属于不可逆操作（终态无任何出边），流转前需二次确认。
 */
export function needsConfirm(target: ProjectStatus): boolean {
  return isTerminal(target)
}
