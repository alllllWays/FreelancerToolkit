<script setup lang="ts">
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { onMounted, reactive, ref } from 'vue'

import { createClient, deleteClient, listClients, updateClient } from '@/api/clients'
import { ApiError, type ClientInfo, type PageResult } from '@/types'
import { formatDateTime } from '@/utils/format'

/** 表单模型。可选字段用空串表示未填写，提交时可真正清空后端旧值。 */
interface ClientForm {
  name: string
  email: string
  phone: string
  address: string
  notes: string
}

function emptyForm(): ClientForm {
  return { name: '', email: '', phone: '', address: '', notes: '' }
}

// ---------- 列表状态 ----------
const loading = ref(false)
const loadError = ref('')
const clients = ref<ClientInfo[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
/** 已生效的搜索词（点击搜索/回车后才更新，避免每输入一个字符就请求）。 */
const appliedSearch = ref('')
/** 搜索框草稿值。 */
const searchInput = ref('')

async function fetchList(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result: PageResult<ClientInfo> = await listClients({
      page: page.value,
      size: size.value,
      search: appliedSearch.value || undefined,
    })
    clients.value = result.items
    total.value = result.total
  } catch (err) {
    clients.value = []
    total.value = 0
    loadError.value = err instanceof ApiError ? err.message : '加载客户列表失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function onSearch(): void {
  appliedSearch.value = searchInput.value.trim()
  page.value = 1
  void fetchList()
}

function onResetSearch(): void {
  searchInput.value = ''
  appliedSearch.value = ''
  page.value = 1
  void fetchList()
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

/** 搜索无结果与完全没有客户，展示不同的空状态文案。 */
function isEmpty(): boolean {
  return !loading.value && !loadError.value && clients.value.length === 0
}

onMounted(() => {
  void fetchList()
})

// ---------- 新建/编辑对话框 ----------
const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingId = ref('')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<ClientForm>(emptyForm())
const fieldErrors = reactive<Record<string, string>>({})
const formAlert = ref('')

const rules: FormRules = {
  name: [
    { required: true, message: '请输入客户名称', trigger: 'blur' },
    { max: 200, message: '名称不能超过 200 个字符', trigger: 'blur' },
  ],
  email: [
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
    { max: 255, message: '邮箱不能超过 255 个字符', trigger: 'blur' },
  ],
  phone: [{ max: 50, message: '电话不能超过 50 个字符', trigger: 'blur' }],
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
  // 关闭后重开需清掉上一次的校验残留状态
  void formRef.value?.clearValidate()
}

function openEdit(row: ClientInfo): void {
  dialogMode.value = 'edit'
  editingId.value = row.id
  Object.assign(form, {
    name: row.name ?? '',
    email: row.email ?? '',
    phone: row.phone ?? '',
    address: row.address ?? '',
    notes: row.notes ?? '',
  })
  clearErrors()
  dialogVisible.value = true
  void formRef.value?.clearValidate()
}

async function onSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  clearErrors()
  const payload: ClientForm = { ...form }
  try {
    if (dialogMode.value === 'create') {
      await createClient(payload)
      ElMessage.success('客户创建成功')
      // 新建的客户按创建时间倒序排在最前，回到第一页才看得到
      page.value = 1
    } else {
      await updateClient(editingId.value, payload)
      ElMessage.success('客户更新成功')
    }
    dialogVisible.value = false
    await fetchList()
  } catch (err) {
    if (err instanceof ApiError) {
      // 后端 400 字段错误逐条显示到对应输入框下方（field 为 Java 属性名）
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

// ---------- 删除（二次确认） ----------
async function onDelete(row: ClientInfo): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定删除客户「${row.name}」吗？该客户下的历史时间记录仍会保留。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    // 用户取消，不做任何操作
    return
  }

  try {
    await deleteClient(row.id)
    ElMessage.success('客户已删除')
    // 删掉当前页最后一条时退回上一页，避免停在空白页
    if (clients.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await fetchList()
  } catch (err) {
    ElMessage.error(err instanceof ApiError ? err.message : '删除失败，请稍后重试')
  }
}
</script>

<template>
  <el-card shadow="never">
    <!-- 工具栏：搜索 + 新建 -->
    <div class="toolbar">
      <el-input
        v-model="searchInput"
        placeholder="按客户名称搜索"
        clearable
        class="search-input"
        @keyup.enter="onSearch"
        @clear="onResetSearch"
      >
        <template #append>
          <el-button @click="onSearch">搜索</el-button>
        </template>
      </el-input>
      <el-button type="primary" @click="openCreate">新建客户</el-button>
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
        :description="appliedSearch ? '没有匹配的客户' : '还没有客户，先创建一位吧'"
      >
        <el-button v-if="appliedSearch" @click="onResetSearch">清除搜索条件</el-button>
        <el-button v-else type="primary" @click="openCreate">新建客户</el-button>
      </el-empty>
    </div>

    <!-- 加载态 / 数据态 -->
    <template v-else>
      <el-table v-loading="loading" :data="clients" border stripe>
        <el-table-column prop="name" label="名称" min-width="160" show-overflow-tooltip />
        <el-table-column label="邮箱" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.email || '—' }}</template>
        </el-table-column>
        <el-table-column label="电话" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ row.phone || '—' }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.created_at) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button text type="danger" @click="onDelete(row)">删除</el-button>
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

  <!-- 新建/编辑对话框 -->
  <el-dialog
    v-model="dialogVisible"
    :title="dialogMode === 'create' ? '新建客户' : '编辑客户'"
    width="520px"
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

    <el-form ref="formRef" :model="form" :rules="rules" label-width="72px">
      <el-form-item label="名称" prop="name" :error="fieldErrors.name || undefined">
        <el-input v-model="form.name" placeholder="必填，最多 200 字" maxlength="200" />
      </el-form-item>

      <el-form-item label="邮箱" prop="email" :error="fieldErrors.email || undefined">
        <el-input v-model="form.email" type="email" placeholder="可选" maxlength="255" />
      </el-form-item>

      <el-form-item label="电话" prop="phone" :error="fieldErrors.phone || undefined">
        <el-input v-model="form.phone" placeholder="可选" maxlength="50" />
      </el-form-item>

      <el-form-item label="地址" prop="address" :error="fieldErrors.address || undefined">
        <el-input v-model="form.address" type="textarea" :rows="2" placeholder="可选" />
      </el-form-item>

      <el-form-item label="备注" prop="notes" :error="fieldErrors.notes || undefined">
        <el-input v-model="form.notes" type="textarea" :rows="3" placeholder="可选" />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="onSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.search-input {
  width: 320px;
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
</style>
