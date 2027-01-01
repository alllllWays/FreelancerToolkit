import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'

import { getRunningTimeEntry, startTimer, stopTimer } from '@/api/timeEntries'
import { ApiError, type TimeEntryInfo } from '@/types'

/** 每秒刷新一次"已计时"显示。 */
const TICK_MS = 1000

function pad(n: number): string {
  return n < 10 ? `0${n}` : String(n)
}

/**
 * 全局计时器状态。
 *
 * 设计要点：
 * - 进行中记录一律以服务端 GET /v1/time-entries/running 为准，本地不做持久化，
 *   因此刷新页面、换标签页后仍能恢复显示（PRD US-015 验收项）。
 * - 已计时时长用服务端下发的 start_time 与本地当前时间做差，
 *   只依赖一次时钟读数，不会因为定时器丢帧而累积误差。
 * - revision 在每次开始/停止成功后自增，列表页监听它即可自动刷新，
 *   避免组件之间直接互相调用。
 */
export const useTimerStore = defineStore('timer', () => {
  const runningEntry = ref<TimeEntryInfo | null>(null)
  const loading = ref(false)
  const busy = ref(false)
  const nowTick = ref(Date.now())
  const revision = ref(0)

  let intervalId: ReturnType<typeof setInterval> | null = null

  // 用布尔判断而非 !== null：即使上游意外传入 undefined 也不会把空闲误判成计时中。
  const isRunning = computed(() => Boolean(runningEntry.value))
  const runningProjectName = computed(() => runningEntry.value?.project_name ?? '')
  const runningDescription = computed(() => runningEntry.value?.description ?? '')

  /** 已计时毫秒数；无进行中记录时为 0。 */
  const elapsedMs = computed(() => {
    const entry = runningEntry.value
    if (!entry) return 0
    const start = new Date(entry.start_time).getTime()
    if (Number.isNaN(start)) return 0
    return Math.max(0, nowTick.value - start)
  })

  /** 已计时文本 HH:MM:SS。 */
  const elapsedText = computed(() => {
    const totalSeconds = Math.floor(elapsedMs.value / 1000)
    const hours = Math.floor(totalSeconds / 3600)
    const minutes = Math.floor((totalSeconds % 3600) / 60)
    const seconds = totalSeconds % 60
    return `${pad(hours)}:${pad(minutes)}:${pad(seconds)}`
  })

  function startTicking(): void {
    if (intervalId !== null) return
    nowTick.value = Date.now()
    intervalId = setInterval(() => {
      nowTick.value = Date.now()
    }, TICK_MS)
  }

  function stopTicking(): void {
    if (intervalId === null) return
    clearInterval(intervalId)
    intervalId = null
  }

  // 有进行中记录才走秒级定时器，空闲时不产生无谓的重渲染。
  watch(
    isRunning,
    (running) => {
      if (running) startTicking()
      else stopTicking()
    },
    { immediate: true },
  )

  /**
   * 拉取服务端进行中记录。
   * 失败时保持原有状态不清空，避免网络抖动让计时器"凭空消失"。
   */
  async function fetchRunning(): Promise<void> {
    loading.value = true
    try {
      runningEntry.value = await getRunningTimeEntry()
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        // 未登录/登录过期由请求拦截器统一跳登录页，这里只需清掉本地状态
        runningEntry.value = null
      }
    } finally {
      loading.value = false
    }
  }

  /**
   * 开始计时。后端同一用户只允许一条进行中记录，
   * 命中 409 时重新拉取服务端状态，让界面与真实情况对齐。
   */
  async function start(projectId: string, description: string): Promise<boolean> {
    busy.value = true
    try {
      runningEntry.value = await startTimer({ project_id: projectId, description })
      revision.value += 1
      return true
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        await fetchRunning()
      }
      throw err
    } finally {
      busy.value = false
    }
  }

  /**
   * 停止计时。同样在 409（记录已停止）时回源校准。
   * 返回服务端下发的已完成记录，供调用方提示实际时长。
   */
  async function stop(): Promise<TimeEntryInfo | null> {
    const entry = runningEntry.value
    if (!entry) return null
    busy.value = true
    try {
      const stopped = await stopTimer(entry.id)
      runningEntry.value = null
      revision.value += 1
      return stopped
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        await fetchRunning()
      }
      throw err
    } finally {
      busy.value = false
    }
  }

  return {
    runningEntry,
    loading,
    busy,
    revision,
    isRunning,
    runningProjectName,
    runningDescription,
    elapsedMs,
    elapsedText,
    fetchRunning,
    start,
    stop,
  }
})
