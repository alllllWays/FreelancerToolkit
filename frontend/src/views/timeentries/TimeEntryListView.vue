<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'

import { listProjects } from '@/api/projects'
import {
  createManualTimeEntry,
  deleteTimeEntry,
  listTimeEntries,
  updateTimeEntry,
} from '@/api/timeEntries'
import { useTimerStore } from '@/stores/timer'
import { ApiError, type ProjectInfo, type TimeEntryInfo } from '@/types'
import { formatDateTime, formatMinutes, PLACEHOLDER } from '@/utils/format'
import { statusLabel } from '@/utils/projectStatus'

const timerStore = useTimerStore()

// ---------- 列表 ----------

const list = ref<TimeEntryInfo[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const listError = ref('')

// ---------- 筛选 ----------

const projectFilter = ref('')
const dateRange = ref<[string, string] | null>(null)

const projects = ref<ProjectInfo[]>([])

const projectOptions = computed(() =>
  projects.value.map((p) => ({
    value: p.id,
    label: p.status === 'ACTIVE' ? p.name : `${p.name}（${statusLabel(p.status)}）`,
  })),
)

const hasFilter = computed(() => projectFilter.value !== '' || dateRange.value !== null)

function buildParams() {
  const params: Record<string, string | number> = { page: page.value, size: size.value }
  if (projectFilter.value) params.project_id = projectFilter.value
  if (dateRange.value) {
    params.start_date = dateRange.value[0]
    params.end_date = dateRange.value[1]
  }
  return params
}

async function fetchList(): Promise<void> {
  loading.value = true
  listError.value = ''
  try {
    const result = await listTimeEntries(buildParams())
    list.value = result.items
    total.value = result.total
    // 删除末页最后一条后总页数会变小，回退到有效页避免空白列表。
    if (result.items.length === 0 && result.total > 0 && page.value > result.total_pages) {
      page.value = result.total_pages
      await fetchList()
    }
  } catch (err) {
    list.value = []
    total.value = 0
    listError.value = err instanceof ApiError ? err.message : '时间记录加载失败'
  } finally {
    loading.value = false
  }
}

async function loadProjectOptions(): Promise<void> {
  try {
    const result = await listProjects({ page: 1, size: 100 })
    projects.value = result.items
  } catch {
    projects.value = []
  }
}

function applyFilters(): void {
  page.value = 1
  void fetchList()
}

function resetFilters(): void {
  projectFilter.value = ''
  dateRange.value = null
  applyFilters()
}

// 计时开始/停止后 store 的 revision 自增，列表随之刷新，
// 这样顶栏计时器与本页无需直接互相调用。
watch(
  () => timerStore.revision,
  () => {
    void fetchList()
  },
)

onMounted(() => {
  void loadProjectOptions()
  void fetchList()
  // 若其它页面已在计时，进入本页时同步一次服务端状态。
  void timerStore.fetchRunning()
})

// ---------- 对话框（补录 / 编辑共用） ----------

type DialogMode = 'create' | 'edit'

const dialogVisible = ref(false)
const dialogMode = ref<DialogMode>('create')
const submitting = ref(false)
const formAlert = ref('')
const formRef = ref<FormInstance>()
const editingId = ref('')

interface EntryForm {
  project_id: string
  /** el-date-picker 直接给 Date 对象，提交时转 ISO 字符串（UTC，带 Z 偏移）。 */
  start_time: Date | null
  end_time: Date | null
  description: string
}

const form = reactive<EntryForm>({
  project_id: '',
  start_time: null,
  end_time: null,
  description: '',
})

const dialogTitle = computed(() => (dialogMode.value === 'create' ? '补录时间记录' : '编辑时间记录'))

const rules: FormRules<EntryForm> = {
  project_id: [{ required: true, message: '请选择项目', trigger: 'change' }],
  start_time: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  end_time: [
    { required: true, message: '请选择结束时间', trigger: 'change' },
    {
      validator: (_rule, value: Date | null, callback) => {
        if (!value || !form.start_time) {
          callback()
          return
        }
        if (value.getTime() <= form.start_time.getTime()) {
          callback(new Error('结束时间必须晚于开始时间'))
          return
        }
        if (value.getTime() - form.start_time.getTime() > 24 * 60 * 60 * 1000) {
          callback(new Error('单条时长不能超过 24 小时'))
          return
        }
        callback()
      },
      trigger: 'change',
    },
  ],
}

/** 提交前的时长预览，便于用户在保存前核对。 */
const durationPreview = computed(() => {
  if (!form.start_time || !form.end_time) return ''
  const ms = form.end_time.getTime() - form.start_time.getTime()
  if (ms <= 0) return ''
  // 与后端一致：向上取整到分钟且至少 1 分钟。
  const minutes = Math.max(1, Math.ceil(ms / 60000))
  return formatMinutes(minutes)
})

/** 开始时间不允许选到未来（后端有 5 分钟容差，这里按天粒度拦截）。 */
function disableFutureDate(date: Date): boolean {
  const today = new Date()
  today.setHours(23, 59, 59, 999)
  return date.getTime() > today.getTime()
}

function resetForm(): void {
  form.project_id = ''
  form.start_time = null
  form.end_time = null
  form.description = ''
  formAlert.value = ''
  editingId.value = ''
  formRef.value?.clearValidate()
}

function openCreate(): void {
  dialogMode.value = 'create'
  resetForm()
  dialogVisible.value = true
  void loadProjectOptions()
}

function openEdit(row: TimeEntryInfo): void {
  dialogMode.value = 'edit'
  resetForm()
  editingId.value = row.id
  form.project_id = row.project_id
  form.start_time = new Date(row.start_time)
  form.end_time = row.end_time ? new Date(row.end_time) : null
  form.description = row.description ?? ''
  dialogVisible.value = true
}

/** Date → 后端 OffsetDateTime 可解析的 ISO-8601 字符串。 */
function toIso(date: Date): string {
  return date.toISOString()
}

async function onSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  formAlert.value = ''
  try {
    if (dialogMode.value === 'create') {
      await createManualTimeEntry({
        project_id: form.project_id,
        start_time: toIso(form.start_time as Date),
        end_time: toIso(form.end_time as Date),
        description: form.description.trim(),
      })
      ElMessage.success('补录成功')
    } else {
      await updateTimeEntry(editingId.value, {
        start_time: toIso(form.start_time as Date),
        end_time: toIso(form.end_time as Date),
        description: form.description.trim(),
      })
      ElMessage.success('已保存')
    }
    dialogVisible.value = false
    await fetchList()
  } catch (err) {
    formAlert.value = err instanceof ApiError ? err.message : '保存失败，请重试'
  } finally {
    submitting.value = false
  }
}

// ---------- 删除 ----------

async function onDelete(row: TimeEntryInfo): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定删除这条时间记录吗？项目「${row.project_name ?? '未知项目'}」的 ` +
        `${formatMinutes(row.duration_minutes)} 工时将被移除，且无法恢复。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return // 用户取消
  }

  try {
    await deleteTimeEntry(row.id)
    ElMessage.success('已删除')
    await fetchList()
  } catch (err) {
    ElMessage.error(err instanceof ApiError ? err.message : '删除失败')
  }
}

/** 进行中的记录不能编辑（后端返回 409），直接在界面上禁用。 */
function isRunningRow(row: TimeEntryInfo): boolean {
  return row.end_time === null
}
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <div class="toolbar">
        <div class="filters">
          <el-select
            v-model="projectFilter"
            placeholder="全部项目"
            clearable
            filterable
            class="filter-project"
            @change="applyFilters"
          >
            <el-option
              v-for="opt in projectOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>

          <el-date-picker
            v-model="dateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            unlink-panels
            @change="applyFilters"
          />

          <el-button v-if="hasFilter" link type="primary" @click="resetFilters">
            重置筛选
          </el-button>
        </div>

        <el-button type="primary" @click="openCreate">补录时间</el-button>
      </div>

      <el-alert
        v-if="listError"
        type="error"
        :closable="false"
        show-icon
        class="list-alert"
        :title="listError"
      >
        <el-button link type="primary" size="small" @click="fetchList">重试</el-button>
      </el-alert>

      <el-table v-else v-loading="loading" :data="list" class="table" empty-text=" ">
        <el-table-column label="项目" min-width="160">
          <template #default="{ row }">
            {{ row.project_name || PLACEHOLDER }}
          </template>
        </el-table-column>

        <el-table-column label="开始时间" min-width="150">
          <template #default="{ row }">{{ formatDateTime(row.start_time) }}</template>
        </el-table-column>

        <el-table-column label="结束时间" min-width="150">
          <template #default="{ row }">
            <el-tag v-if="isRunningRow(row)" type="success" size="small" effect="light">
              计时中
            </el-tag>
            <span v-else>{{ formatDateTime(row.end_time) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="时长" width="110">
          <template #default="{ row }">
            <span v-if="isRunningRow(row)" class="running-hint">进行中</span>
            <span v-else>{{ formatMinutes(row.duration_minutes) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="描述" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.description || PLACEHOLDER }}</template>
        </el-table-column>

        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-tooltip
              :disabled="!isRunningRow(row)"
              content="计时进行中，请先停止后再编辑"
              placement="top"
            >
              <span>
                <el-button
                  link
                  type="primary"
                  :disabled="isRunningRow(row)"
                  @click="openEdit(row)"
                >
                  编辑
                </el-button>
              </span>
            </el-tooltip>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty :image-size="90">
            <template #description>
              <p v-if="hasFilter">没有符合条件的时间记录</p>
              <template v-else>
                <p>还没有时间记录</p>
                <p class="empty-hint">
                  可以用顶部的「开始计时」实时记录，或点「补录时间」补记历史工时
                </p>
              </template>
            </template>
          </el-empty>
        </template>
      </el-table>

      <div v-if="total > 0" class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="fetchList"
          @size-change="applyFilters"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogTitle"
      width="520px"
      :close-on-click-modal="false"
      @closed="resetForm"
    >
      <el-alert v-if="formAlert" type="error" :closable="false" show-icon class="dialog-alert" :title="formAlert" />

      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="项目" prop="project_id">
          <el-select
            v-model="form.project_id"
            placeholder="选择项目"
            filterable
            class="full"
            :disabled="dialogMode === 'edit'"
          >
            <el-option
              v-for="opt in projectOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="开始时间" prop="start_time">
          <el-date-picker
            v-model="form.start_time"
            type="datetime"
            placeholder="选择开始时间"
            format="YYYY-MM-DD HH:mm"
            :disabled-date="disableFutureDate"
            class="full"
          />
        </el-form-item>

        <el-form-item label="结束时间" prop="end_time">
          <el-date-picker
            v-model="form.end_time"
            type="datetime"
            placeholder="选择结束时间"
            format="YYYY-MM-DD HH:mm"
            :disabled-date="disableFutureDate"
            class="full"
          />
        </el-form-item>

        <el-form-item v-if="durationPreview" label="本次时长">
          <span class="preview">{{ durationPreview }}</span>
        </el-form-item>

        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="做了什么（可选）"
          />
        </el-form-item>
      </el-form>

      <p v-if="dialogMode === 'create'" class="form-hint">
        时长由开始/结束时间自动计算并向上取整到分钟，单条不超过 24 小时。
      </p>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="onSubmit">
          {{ dialogMode === 'create' ? '保存' : '确定' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.filters {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.filter-project {
  width: 220px;
}

.list-alert {
  margin-bottom: 12px;
}

.table {
  width: 100%;
}

.running-hint {
  color: #67c23a;
  font-size: 13px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.dialog-alert {
  margin-bottom: 16px;
}

.full {
  width: 100%;
}

.preview {
  font-weight: 600;
  color: #409eff;
}

.form-hint {
  margin: 0;
  padding-left: 90px;
  color: #909399;
  font-size: 12px;
  line-height: 1.6;
}

.empty-hint {
  margin: 4px 0 0;
  color: #909399;
  font-size: 13px;
}
</style>
