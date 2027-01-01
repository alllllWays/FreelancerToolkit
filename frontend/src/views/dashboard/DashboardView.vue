<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()
</script>

<template>
  <el-empty description="仪表盘将在 US-016 中实现">
    <template #image>
      <span class="placeholder-icon">📊</span>
    </template>
    <p class="welcome">你好，{{ authStore.userName }}</p>
  </el-empty>
</template>

<style scoped>
.placeholder-icon {
  font-size: 48px;
}

.welcome {
  color: #606266;
}
</style>
