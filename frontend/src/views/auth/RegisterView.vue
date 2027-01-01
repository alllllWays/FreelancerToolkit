<script setup lang="ts">
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'

import { registerApi } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/types'

const router = useRouter()
const authStore = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const fieldErrors = reactive<Record<string, string>>({})

const form = reactive({
  email: '',
  password: '',
  confirmPassword: '',
  name: '',
})

const validateConfirm = (_rule: unknown, value: string, callback: (e?: Error) => void): void => {
  if (value !== form.password) {
    callback(new Error('两次输入的密码不一致'))
    return
  }
  callback()
}

const rules: FormRules = {
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
  ],
  name: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { max: 100, message: '姓名不能超过 100 个字符', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, max: 64, message: '密码长度需在 8~64 位之间', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    { validator: validateConfirm, trigger: 'blur' },
  ],
}

async function onSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  fieldErrors.email = ''
  fieldErrors.password = ''
  fieldErrors.name = ''
  fieldErrors.form = ''
  try {
    await registerApi({ email: form.email, password: form.password, name: form.name })
    ElMessage.success('注册成功，请登录')
    // 注册成功后直接自动登录，减少一步操作
    await authStore.login({ email: form.email, password: form.password })
    await router.replace({ name: 'dashboard' })
  } catch (err) {
    if (err instanceof ApiError) {
      err.fieldErrors.forEach((fe) => {
        fieldErrors[fe.field] = fe.message
      })
      if (err.fieldErrors.length === 0) {
        // 例如 409 邮箱已存在
        fieldErrors.form = err.message
      }
    } else {
      fieldErrors.form = '注册失败，请稍后重试'
    }
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <template #header>
        <div class="card-header">
          <h2>注册</h2>
          <p>Freelancer Toolkit</p>
        </div>
      </template>

      <el-alert
        v-if="fieldErrors.form"
        :title="fieldErrors.form"
        type="error"
        show-icon
        :closable="false"
        class="form-alert"
      />

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="onSubmit"
      >
        <el-form-item label="姓名" prop="name" :error="fieldErrors.name || undefined">
          <el-input v-model="form.name" placeholder="你的称呼" autocomplete="name" />
        </el-form-item>

        <el-form-item label="邮箱" prop="email" :error="fieldErrors.email || undefined">
          <el-input
            v-model="form.email"
            type="email"
            placeholder="you@example.com"
            autocomplete="username"
          />
        </el-form-item>

        <el-form-item label="密码" prop="password" :error="fieldErrors.password || undefined">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="8~64 位"
            show-password
            autocomplete="new-password"
          />
        </el-form-item>

        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            placeholder="再次输入密码"
            show-password
            autocomplete="new-password"
          />
        </el-form-item>

        <el-button type="primary" class="submit-btn" :loading="loading" @click="onSubmit">
          注册
        </el-button>
      </el-form>

      <div class="switch-link">
        已有账号？<router-link :to="{ name: 'login' }">去登录</router-link>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.auth-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #eef2f7 0%, #dfe9f3 100%);
}

.auth-card {
  width: 400px;
}

.card-header h2 {
  margin: 0;
  font-size: 20px;
  color: #303133;
}

.card-header p {
  margin: 4px 0 0;
  font-size: 13px;
  color: #909399;
}

.form-alert {
  margin-bottom: 16px;
}

.submit-btn {
  width: 100%;
}

.switch-link {
  margin-top: 16px;
  text-align: center;
  font-size: 13px;
  color: #909399;
}
</style>
