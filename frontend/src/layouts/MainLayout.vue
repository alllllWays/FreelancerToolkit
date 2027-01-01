<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useAuthStore } from '@/stores/auth'
import GlobalTimer from '@/components/GlobalTimer.vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const loggingOut = ref(false)

const activePath = computed(() => route.path)
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '')

async function onLogout(): Promise<void> {
  loggingOut.value = true
  try {
    await authStore.logout()
    await router.replace({ name: 'login' })
  } finally {
    loggingOut.value = false
  }
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="logo">Freelancer Toolkit</div>
      <el-menu :default-active="activePath" router class="menu">
        <el-menu-item index="/">仪表盘</el-menu-item>
        <el-menu-item index="/clients">客户管理</el-menu-item>
        <el-menu-item index="/projects">项目管理</el-menu-item>
        <el-menu-item index="/time-entries">时间记录</el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <span class="page-title">{{ pageTitle }}</span>
        <div class="header-right">
          <GlobalTimer />
          <div class="user-area">
            <span class="user-name">{{ authStore.userName }}</span>
            <el-button text type="primary" :loading="loggingOut" @click="onLogout">
              退出登录
            </el-button>
          </div>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
}

.aside {
  background-color: #fff;
  border-right: 1px solid #e4e7ed;
}

.logo {
  height: 60px;
  line-height: 60px;
  text-align: center;
  font-weight: 600;
  font-size: 16px;
  color: #303133;
  border-bottom: 1px solid #e4e7ed;
}

.menu {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #fff;
  border-bottom: 1px solid #e4e7ed;
}

.page-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 20px;
}

.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user-name {
  color: #606266;
  font-size: 14px;
}

.main {
  padding: 20px;
}
</style>
