<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/types'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const fieldErrors = reactive<Record<string, string>>({})

const form = reactive({
  email: '',
  password: '',
})

const rules: FormRules = {
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
  ],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function onSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  fieldErrors.email = ''
  fieldErrors.password = ''
  try {
    await authStore.login({ email: form.email, password: form.password })
    const redirect = route.query.redirect
    await router.replace(typeof redirect === 'string' && redirect ? redirect : { name: 'dashboard' })
  } catch (err) {
    if (err instanceof ApiError) {
      // 400 字段错误逐条显示到对应输入框下方
      err.fieldErrors.forEach((fe) => {
        fieldErrors[fe.field] = fe.message
      })
      if (err.fieldErrors.length === 0) {
        fieldErrors.form = err.message
      }
    } else {
      fieldErrors.form = '登录失败，请稍后重试'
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
          <h2>登录</h2>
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
        <el-form-item
          label="邮箱"
          prop="email"
          :error="fieldErrors.email || undefined"
        >
          <el-input
            v-model="form.email"
            type="email"
            placeholder="you@example.com"
            autocomplete="username"
          />
        </el-form-item>

        <el-form-item
          label="密码"
          prop="password"
          :error="fieldErrors.password || undefined"
        >
          <el-input
            v-model="form.password"
            type="password"
            placeholder="至少 8 位"
            show-password
            autocomplete="current-password"
          />
        </el-form-item>

        <el-button type="primary" class="submit-btn" :loading="loading" @click="onSubmit">
          登录
        </el-button>
      </el-form>

      <div class="switch-link">
        还没有账号？<router-link :to="{ name: 'register' }">立即注册</router-link>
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
