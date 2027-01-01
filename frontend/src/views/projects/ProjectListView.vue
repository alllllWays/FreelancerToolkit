<script setup lang="ts">
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { computed, onMounted, reactive, ref } from 'vue'

import { listClients } from '@/api/clients'
import {
  archiveProject,
  createProject,
  getProject,
  listProjects,
  updateProject,
  updateProjectStatus,
} from '@/api/projects'
import { ApiError, type ClientInfo, type PageResult, type ProjectInfo, type ProjectStatus } from '@/types'
import { formatDate, formatDateTime, formatMinutes } from '@/utils/format'
import {
  ALL_STATUSES,
  allowedTargets,
  canTransitionTo,
  isTerminal,
  needsConfirm,
  statusLabel,
  statusTagType,
} from '@/utils/projectStatus'

/** 表单模型。可选字段用空串/null 表示未填写。 */
interface ProjectForm {
  name: string
  client_id: string | null
  description: string
  budget: number | null
  deadline: string | null
}

function emptyForm(): ProjectForm {
  return { name: '', client_id: null, description: '', budget: null, deadline: null }
}

// ---------- 列表状态 ----------
const loading = ref(false)
const loadError = ref('')
const projects = ref<ProjectInfo[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

// ---------- 筛选条件 ----------
const statusFilter = ref<ProjectStatus | ''>('')
const clientFilter = ref<string>('')
const searchInput = ref('')
const appliedSearch = ref('')
/** 客户下拉选项：后端 size 上限为 100，足够覆盖个人自由职业者的客户量。 */
const clientOptions = ref<ClientInfo[]>([])

/** 是否存在筛选条件，用于区分"无数据"与"无匹配结果"两种空状态。 */
const hasFilter = computed(
  () => Boolean(statusFilter.value || clientFilter.value || appliedSearch.value),
)

function isEmpty(): boolean {
  return !loading.value && !loadError.value && projects.value.length === 0
}

async function fetchClients(): Promise<void> {
  try {
    const result = await listClients({ page: 1, size: 100 })
    clientOptions.value = result.items
  } catch {
    // 客户选项加载失败不阻断项目列表本身，下拉留空即可
    clientOptions.value = []
  }
}

async function fetchList(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result: PageResult<ProjectInfo> = await listProjects({
      page: page.value,
      size: size.value,
      client_id: clientFilter.value || undefined,
      status: statusFilter.value || undefined,
      search: appliedSearch.value || undefined,
    })
    projects.value = result.items
    total.value = result.total
  } catch (err) {
    projects.value = []
    total.value = 0
    loadError.value = err instanceof ApiError ? err.message : '加载项目列表失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function applyFilters(): void {
  page.value = 1
  void fetchList()
}

function onSearch(): void {
  appliedSearch.value = searchInput.value.trim()
  applyFilters()
}

function onResetFilters(): void {
  statusFilter.value = ''
  clientFilter.value = ''
  searchInput.value = ''
  appliedSearch.value = ''
  applyFilters()
}

function onPageChange(newPage: number): void {
  page.value = newPage
  void fetchList()
}

function onSizeChange(newSize: number): void {
  size.value = newSize
  page.value = 1
  void fetchList()
}

onMounted(async () => {
  await fetchClients()
  await fetchList()
})

// ---------- 详情（累计工时） ----------
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<ProjectInfo | null>(null)

/** 列表接口不聚合工时（返回 null），详情必须单独拉取才有 total_minutes。 */
const detailHours = computed(() => {
  const minutes = detail.value?.total_minutes
  if (minutes === null || minutes === undefined) return null
  return Math.round((minutes / 60) * 10) / 10
})

async function openDetail(row: ProjectInfo): Promise<void> {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getProject(row.id)
  } catch (err) {
    detailVisible.value = false
    ElMessage.error(err instanceof ApiError ? err.message : '加载项目详情失败')
  } finally {
    detailLoading.value = false
  }
}

// ---------- 新建/编辑 ----------
const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingId = ref('')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<ProjectForm>(emptyForm())
const fieldErrors = reactive<Record<string, string>>({})
const formAlert = ref('')

const rules: FormRules = {
  name: [
    { required: true, message: '请输入项目名称', trigger: 'blur' },
    { max: 300, message: '名称不能超过 300 个字符', trigger: 'blur' },
  ],
}

function clearErrors(): void {
  formAlert.value = ''
  Object.keys(fieldErrors).forEach((key) => {
    fieldErrors[key] = ''
  })
}

function openCreate(): void {
  dialogMode.value = 'create'
  editingId.value = ''
  Object.assign(form, emptyForm())
  clearErrors()
  dialogVisible.value = true
  void formRef.value?.clearValidate()
}

function openEdit(row: ProjectInfo): void {
  dialogMode.value = 'edit'
  editingId.value = row.id
  Object.assign(form, {
    name: row.name ?? '',
    client_id: row.client_id ?? null,
    description: row.description ?? '',
    budget: row.budget ?? null,
    deadline: row.deadline ?? null,
  })
  clearErrors()
  dialogVisible.value = true
  void formRef.value?.clearValidate()
}

/**
 * el-select 清空时会把模型置为 undefined，统一归一化为 null 再提交，
 * 否则 TS 类型与后端期望的可空字段不匹配。
 */
function buildPayload(): ProjectForm {
  return {
    ...form,
    client_id: form.client_id ?? null,
    deadline: form.deadline || null,
    budget: form.budget ?? null,
  }
}

async function onSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  clearErrors()
  const payload = buildPayload()
  try {
    if (dialogMode.value === 'create') {
      // 新建默认 ACTIVE，状态由后续流转接口管理
      await createProject({ ...payload, description: payload.description, status: 'ACTIVE' })
      ElMessage.success('项目创建成功')
      page.value = 1
    } else {
      await updateProject(editingId.value, {
        name: payload.name,
        client_id: payload.client_id,
        description: payload.description,
        budget: payload.budget,
        deadline: payload.deadline,
      })
      ElMessage.success('项目更新成功')
    }
    dialogVisible.value = false
    await fetchList()
  } catch (err) {
    if (err instanceof ApiError) {
      err.fieldErrors.forEach((fe) => {
        fieldErrors[fe.field] = fe.message
      })
      formAlert.value = err.fieldErrors.length === 0 ? err.message : ''
    } else {
      formAlert.value = '保存失败，请稍后重试'
    }
  } finally {
    submitting.value = false
  }
}

// ---------- 状态流转（按状态机禁用非法操作） ----------
const statusSubmittingId = ref('')

function isTransitionDisabled(row: ProjectInfo, target: ProjectStatus): boolean {
  return !canTransitionTo(row.status, target)
}

function transitionHint(row: ProjectInfo): string {
  if (isTerminal(row.status)) {
    return `${statusLabel(row.status)}为终态，不可再变更`
  }
  return `当前状态可流转为：${allowedTargets(row.status).map(statusLabel).join(' / ')}`
}

/**
 * 非法目标在下拉中被 disabled（前端第一道防线）；
 * 若通过其它途径提交了非法流转，后端返回 409 并由下方 catch 提示（第二道防线）。
 */
async function onTransition(row: ProjectInfo, target: ProjectStatus): Promise<void> {
  if (!canTransitionTo(row.status, target)) {
    ElMessage.warning(`不能从「${statusLabel(row.status)}」变更为「${statusLabel(target)}」`)
    return
  }

  if (needsConfirm(target)) {
    try {
      await ElMessageBox.confirm(
        `确定将项目「${row.name}」变更为「${statusLabel(target)}」吗？该状态为终态，变更后不可再修改状态。`,
        '确认状态变更',
        {
          type: 'warning',
          confirmButtonText: '确定变更',
          cancelButtonText: '取消',
        },
      )
    } catch {
      return
    }
  }

  statusSubmittingId.value = row.id
  try {
    await updateProjectStatus(row.id, { status: target })
    ElMessage.success(`已变更为「${statusLabel(target)}」`)
    await fetchList()
  } catch (err) {
    if (err instanceof ApiError && err.status === 409) {
      ElMessage.error('状态流转不被允许（后端校验拦截）')
    } else {
      ElMessage.error(err instanceof ApiError ? err.message : '状态变更失败，请稍后重试')
    }
    await fetchList()
  } finally {
    statusSubmittingId.value = ''
  }
}

// ---------- 归档 ----------
async function onArchive(row: ProjectInfo): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定归档项目「${row.name}」吗？归档后该项目将不再出现在列表中，其历史时间记录仍会保留。`,
      '归档确认',
      {
        type: 'warning',
        confirmButtonText: '确定归档',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }

  try {
    await archiveProject(row.id)
    ElMessage.success('项目已归档')
    if (projects.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await fetchList()
  } catch (err) {
    ElMessage.error(err instanceof ApiError ? err.message : '归档失败，请稍后重试')
  }
}
</script>

<template>
  <el-card shadow="never">
    <!-- 筛选工具栏 -->
    <div class="toolbar">
      <div class="filters">
        <el-select
          v-model="statusFilter"
          placeholder="全部状态"
          clearable
          class="filter-item"
          @change="applyFilters"
        >
          <el-option
            v-for="s in ALL_STATUSES"
            :key="s"
            :label="statusLabel(s)"
            :value="s"
          />
        </el-select>

        <el-select
          v-model="clientFilter"
          placeholder="全部客户"
          clearable
          class="filter-item"
          @change="applyFilters"
        >
          <el-option
            v-for="c in clientOptions"
            :key="c.id"
            :label="c.name"
            :value="c.id"
          />
        </el-select>

        <el-input
          v-model="searchInput"
          placeholder="按项目名称搜索"
          clearable
          class="filter-item search"
          @keyup.enter="onSearch"
          @clear="onSearch"
        />
        <el-button @click="onSearch">搜索</el-button>
        <el-button v-if="hasFilter" text type="primary" @click="onResetFilters">
          重置筛选
        </el-button>
      </div>

      <el-button type="primary" @click="openCreate">新建项目</el-button>
    </div>

    <!-- 失败态 -->
    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      :closable="false"
      class="state-block"
    >
      <el-button size="small" type="primary" @click="fetchList">重试</el-button>
    </el-alert>

    <!-- 空态 -->
    <div v-else-if="isEmpty()" class="state-block">
      <el-empty
        :description="hasFilter ? '没有符合条件的项目' : '还没有项目，先创建一个吧'"
      >
        <el-button v-if="hasFilter" @click="onResetFilters">清除筛选条件</el-button>
        <el-button v-else type="primary" @click="openCreate">新建项目</el-button>
      </el-empty>
    </div>

    <!-- 加载态 / 数据态 -->
    <template v-else>
      <el-table v-loading="loading" :data="projects" border stripe>
        <el-table-column prop="name" label="项目名称" min-width="180" show-overflow-tooltip />
        <el-table-column label="客户" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.client_name || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预算" width="120" align="right">
          <template #default="{ row }">
            {{ row.budget === null || row.budget === undefined ? '—' : Number(row.budget).toFixed(2) }}
          </template>
        </el-table-column>
        <el-table-column label="截止日期" width="120">
          <template #default="{ row }">{{ formatDate(row.deadline) }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.created_at) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="openDetail(row)">详情</el-button>
            <el-button text type="primary" @click="openEdit(row)">编辑</el-button>

            <el-dropdown
              trigger="click"
              :disabled="isTerminal(row.status)"
              @command="(target: ProjectStatus) => onTransition(row, target)"
            >
              <el-button
                text
                type="primary"
                :loading="statusSubmittingId === row.id"
                :disabled="isTerminal(row.status)"
              >
                变更状态
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    v-for="s in ALL_STATUSES.filter((x) => x !== row.status)"
                    :key="s"
                    :command="s"
                    :disabled="isTransitionDisabled(row, s)"
                  >
                    {{ statusLabel(s) }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>

            <el-button text type="danger" @click="onArchive(row)">归档</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </div>
    </template>
  </el-card>

  <!-- 详情抽屉 -->
  <el-drawer v-model="detailVisible" title="项目详情" size="420px">
    <div v-loading="detailLoading" class="detail-body">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="项目名称">{{ detail.name }}</el-descriptions-item>
          <el-descriptions-item label="客户">
            {{ detail.client_name || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTagType(detail.status)" size="small">
              {{ statusLabel(detail.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="预算">
            {{ detail.budget === null || detail.budget === undefined ? '—' : Number(detail.budget).toFixed(2) }}
          </el-descriptions-item>
          <el-descriptions-item label="截止日期">
            {{ formatDate(detail.deadline) }}
          </el-descriptions-item>
          <el-descriptions-item label="累计工时">
            <div class="hours">
              <span v-if="detailHours === null">—</span>
              <template v-else>
                <strong>{{ detailHours }}</strong> 小时
                <span class="hours-sub">（{{ formatMinutes(detail.total_minutes) }}）</span>
              </template>
            </div>
          </el-descriptions-item>
          <el-descriptions-item label="描述">
            {{ detail.description || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="创建时间">
            {{ formatDateTime(detail.created_at) }}
          </el-descriptions-item>
          <el-descriptions-item label="更新时间">
            {{ formatDateTime(detail.updated_at) }}
          </el-descriptions-item>
        </el-descriptions>

        <el-alert
          v-if="isTerminal(detail.status)"
          :title="`${statusLabel(detail.status)}为终态，不可再变更状态`"
          type="info"
          :closable="false"
          show-icon
          class="detail-hint"
        />
        <el-alert
          v-else
          :title="transitionHint(detail)"
          type="info"
          :closable="false"
          class="detail-hint"
        />
      </template>
    </div>
  </el-drawer>

  <!-- 新建/编辑对话框 -->
  <el-dialog
    v-model="dialogVisible"
    :title="dialogMode === 'create' ? '新建项目' : '编辑项目'"
    width="560px"
    destroy-on-close
    @closed="clearErrors"
  >
    <el-alert
      v-if="formAlert"
      :title="formAlert"
      type="error"
      show-icon
      :closable="false"
      class="form-alert"
    />

    <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
      <el-form-item label="名称" prop="name" :error="fieldErrors.name || undefined">
        <el-input v-model="form.name" placeholder="必填，最多 300 字" maxlength="300" />
      </el-form-item>

      <el-form-item
        label="客户"
        prop="client_id"
        :error="fieldErrors.clientId || fieldErrors.client_id || undefined"
      >
        <el-select
          v-model="form.client_id"
          placeholder="可选，选择所属客户"
          clearable
          class="full-width"
        >
          <el-option v-for="c in clientOptions" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
      </el-form-item>

      <el-form-item
        label="预算"
        prop="budget"
        :error="fieldErrors.budget || undefined"
      >
        <el-input-number
          v-model="form.budget"
          :min="0"
          :precision="2"
          :step="100"
          :controls="false"
          placeholder="可选"
          class="full-width"
        />
      </el-form-item>

      <el-form-item
        label="截止日期"
        prop="deadline"
        :error="fieldErrors.deadline || undefined"
      >
        <el-date-picker
          v-model="form.deadline"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="可选"
          class="full-width"
        />
      </el-form-item>

      <el-form-item
        label="描述"
        prop="description"
        :error="fieldErrors.description || undefined"
      >
        <el-input v-model="form.description" type="textarea" :rows="3" placeholder="可选" />
      </el-form-item>
    </el-form>

    <p v-if="dialogMode === 'edit'" class="edit-hint">
      说明：后端更新接口仅覆盖有值字段，预算与截止日期一旦填写便不能通过此表单清空。
    </p>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="onSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.filter-item {
  width: 160px;
}

.filter-item.search {
  width: 220px;
}

.state-block {
  padding: 24px 0;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.form-alert {
  margin-bottom: 16px;
}

.full-width {
  width: 100%;
}

.edit-hint {
  margin: 0 0 0 80px;
  font-size: 12px;
  color: #909399;
  line-height: 1.6;
}

.detail-body {
  min-height: 120px;
}

.detail-hint {
  margin-top: 16px;
}

.hours strong {
  font-size: 16px;
  color: #303133;
}

.hours-sub {
  margin-left: 6px;
  color: #909399;
  font-size: 12px;
}
</style>
