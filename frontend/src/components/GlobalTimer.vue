<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { VideoPause, VideoPlay } from '@element-plus/icons-vue'

import { listProjects } from '@/api/projects'
import { useTimerStore } from '@/stores/timer'
import { ApiError, type ProjectInfo } from '@/types'
import { formatMinutes } from '@/utils/format'
import { statusLabel } from '@/utils/projectStatus'

const timerStore = useTimerStore()

const projects = ref<ProjectInfo[]>([])
const projectsLoading = ref(false)
const projectsError = ref('')

const startProjectId = ref('')
const startDescription = ref('')
const showStartPopover = ref(false)

/**
 * 项目下拉数据：取前 100 个未归档项目（后端列表已排除归档）。
 * 非进行中状态的项目仍允许计时（后端不校验状态），
 * 但在选项上标注状态，避免用户误记到已完成的项目上。
 */
const projectOptions = computed(() =>
  projects.value.map((p) => ({
    value: p.id,
    label: p.status === 'ACTIVE' ? p.name : `${p.name}（${statusLabel(p.status)}）`,
  })),
)

const canSubmitStart = computed(
  () => startProjectId.value !== '' && !timerStore.busy && !projectsLoading.value,
)

async function loadProjects(): Promise<void> {
  projectsLoading.value = true
  projectsError.value = ''
  try {
    const result = await listProjects({ page: 1, size: 100 })
    projects.value = result.items
  } catch (err) {
    projects.value = []
    projectsError.value = err instanceof ApiError ? err.message : '项目列表加载失败'
  } finally {
    projectsLoading.value = false
  }
}

/** 弹出层每次展开都刷新项目列表，覆盖"刚建完项目就来计时"的场景。 */
function onStartPanelShow(): void {
  void loadProjects()
}

async function onStart(): Promise<void> {
  if (!canSubmitStart.value) return
  try {
    await timerStore.start(startProjectId.value, startDescription.value.trim())
    showStartPopover.value = false
    startProjectId.value = ''
    startDescription.value = ''
    ElMessage.success('计时已开始')
  } catch (err) {
    ElMessage.error(err instanceof ApiError ? err.message : '开始计时失败')
  }
}

async function onStop(): Promise<void> {
  try {
    const stopped = await timerStore.stop()
    if (stopped) {
      ElMessage.success(`计时已停止，本次时长 ${formatMinutes(stopped.duration_minutes)}`)
    } else {
      ElMessage.success('计时已停止')
    }
  } catch (err) {
    ElMessage.error(err instanceof ApiError ? err.message : '停止计时失败')
  }
}

onMounted(() => {
  // 以服务端的进行中记录为准恢复计时状态，刷新页面后依然显示。
  void timerStore.fetchRunning()
})
</script>

<template>
  <div class="global-timer">
    <template v-if="timerStore.isRunning">
      <span class="dot" aria-hidden="true" />
      <span class="elapsed">{{ timerStore.elapsedText }}</span>
      <span class="meta">
        <span class="project">{{ timerStore.runningProjectName || '未命名项目' }}</span>
        <span v-if="timerStore.runningDescription" class="desc">
          · {{ timerStore.runningDescription }}
        </span>
      </span>
      <el-button
        type="danger"
        size="small"
        :icon="VideoPause"
        :loading="timerStore.busy"
        @click="onStop"
      >
        停止
      </el-button>
    </template>

    <el-popover
      v-else
      v-model:visible="showStartPopover"
      placement="bottom-end"
      :width="360"
      trigger="click"
      popper-class="timer-start-popover"
      @show="onStartPanelShow"
    >
      <template #reference>
        <el-button type="primary" size="small" :icon="VideoPlay">开始计时</el-button>
      </template>

      <div class="start-panel">
        <div class="panel-title">开始计时</div>

        <el-alert
          v-if="projectsError"
          type="error"
          :closable="false"
          show-icon
          class="panel-alert"
        >
          <template #default>
            <span>{{ projectsError }}</span>
            <el-button link type="primary" size="small" @click="loadProjects">重试</el-button>
          </template>
        </el-alert>

        <el-form label-position="top" @submit.prevent="onStart">
          <el-form-item label="项目" required>
            <el-select
              v-model="startProjectId"
              placeholder="选择要计时的项目"
              filterable
              :loading="projectsLoading"
              class="full"
            >
              <el-option
                v-for="opt in projectOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="描述（可选）">
            <el-input
              v-model="startDescription"
              placeholder="这次在做什么"
              maxlength="500"
              show-word-limit
            />
          </el-form-item>

          <div class="panel-actions">
            <el-button size="small" @click="showStartPopover = false">取消</el-button>
            <el-button
              type="primary"
              size="small"
              :disabled="!canSubmitStart"
              :loading="timerStore.busy"
              @click="onStart"
            >
              开始
            </el-button>
          </div>
        </el-form>
      </div>
    </el-popover>
  </div>
</template>

<style scoped>
.global-timer {
  display: flex;
  align-items: center;
  gap: 10px;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background-color: #f56c6c;
  animation: pulse 1.6s ease-in-out infinite;
}

@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.25;
  }
}

.elapsed {
  font-variant-numeric: tabular-nums;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.meta {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #606266;
  font-size: 13px;
}

.desc {
  color: #909399;
}

.start-panel {
  padding: 4px 2px;
}

.panel-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 12px;
}

.panel-alert {
  margin-bottom: 12px;
}

.full {
  width: 100%;
}

.panel-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
