<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import Chart from 'chart.js/auto'

import { getProjectDistribution, getWorkHoursReport } from '@/api/reports'
import { useAuthStore } from '@/stores/auth'
import {
  ApiError,
  type ProjectDistributionReport,
  type WorkHoursPeriod,
  type WorkHoursReport,
} from '@/types'
import { formatMinutes } from '@/utils/format'

const authStore = useAuthStore()

// ---------- 数据 ----------

const weekReport = ref<WorkHoursReport | null>(null)
const monthReport = ref<WorkHoursReport | null>(null)
const distribution = ref<ProjectDistributionReport | null>(null)

const loading = ref(false)
const error = ref('')

// ---------- 卡片 ----------

const weekHours = computed(() => weekReport.value?.total_hours ?? 0)
const monthHours = computed(() => monthReport.value?.total_hours ?? 0)
const weekMinutes = computed(() => weekReport.value?.total_minutes ?? 0)
const monthMinutes = computed(() => monthReport.value?.total_minutes ?? 0)

// ---------- 柱状图（本周 / 本月切换） ----------

const barPeriod = ref<WorkHoursPeriod>('week')
const barData = computed(() => (barPeriod.value === 'week' ? weekReport.value : monthReport.value))
const hasBarData = computed(() => (barData.value?.daily_stats.length ?? 0) > 0)

// ---------- 饼图（本月项目分布） ----------

const hasPieData = computed(() => (distribution.value?.distribution.length ?? 0) > 0)

/** 当前自然月的 [首日, 末日]，用于项目分布查询。 */
function currentMonthRange(): { start: string; end: string } {
  const now = new Date()
  const y = now.getFullYear()
  const m = now.getMonth() // 0-based
  const pad = (n: number) => (n < 10 ? `0${n}` : String(n))
  const lastDay = new Date(y, m + 1, 0).getDate()
  return { start: `${y}-${pad(m + 1)}-01`, end: `${y}-${pad(m + 1)}-${pad(lastDay)}` }
}

// ---------- 图表实例 ----------

const barCanvas = ref<HTMLCanvasElement | null>(null)
const pieCanvas = ref<HTMLCanvasElement | null>(null)
let barChart: Chart | null = null
let pieChart: Chart | null = null

const PALETTE = [
  '#409eff',
  '#67c23a',
  '#e6a23c',
  '#f56c6c',
  '#9254de',
  '#13c2c2',
  '#fa8c16',
  '#909399',
]

function renderBarChart(): void {
  if (!barCanvas.value) return
  barChart?.destroy()
  barChart = null

  const stats = barData.value?.daily_stats ?? []
  if (stats.length === 0) return

  barChart = new Chart(barCanvas.value, {
    type: 'bar',
    data: {
      labels: stats.map((s) => s.date.slice(5)), // YYYY-MM-DD -> MM-DD
      datasets: [
        {
          label: '工时（小时）',
          data: stats.map((s) => s.hours),
          backgroundColor: '#409eff',
          borderRadius: 4,
          maxBarThickness: 48,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            label: (ctx) => ` ${ctx.parsed.y} 小时`,
          },
        },
      },
      scales: {
        y: { beginAtZero: true, title: { display: true, text: '小时' } },
      },
    },
  })
}

function renderPieChart(): void {
  if (!pieCanvas.value) return
  pieChart?.destroy()
  pieChart = null

  const items = distribution.value?.distribution ?? []
  if (items.length === 0) return

  pieChart = new Chart(pieCanvas.value, {
    type: 'doughnut',
    data: {
      labels: items.map((i) => i.project_name),
      datasets: [
        {
          data: items.map((i) => i.minutes),
          backgroundColor: items.map((_, idx) => PALETTE[idx % PALETTE.length]),
          borderWidth: 1,
          borderColor: '#fff',
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: '55%',
      plugins: {
        legend: { position: 'bottom', labels: { boxWidth: 12, padding: 12 } },
        tooltip: {
          callbacks: {
            label: (ctx) => {
              const item = items[ctx.dataIndex]
              return ` ${item.project_name}：${formatMinutes(item.minutes)}（${item.percentage}%）`
            },
          },
        },
      },
    },
  })
}

// 切换柱状图周期时重绘
watch(barPeriod, () => {
  void nextTick(renderBarChart)
})

// ---------- 加载 ----------

async function loadAll(): Promise<void> {
  loading.value = true
  error.value = ''
  const range = currentMonthRange()
  try {
    const [week, month, dist] = await Promise.all([
      getWorkHoursReport('week'),
      getWorkHoursReport('month'),
      getProjectDistribution(range.start, range.end),
    ])
    weekReport.value = week
    monthReport.value = month
    distribution.value = dist
    await nextTick()
    renderBarChart()
    renderPieChart()
  } catch (err) {
    weekReport.value = null
    monthReport.value = null
    distribution.value = null
    error.value = err instanceof ApiError ? err.message : '仪表盘数据加载失败'
  } finally {
    loading.value = false
  }
}

function refresh(): void {
  void loadAll().then(() => ElMessage.success('已刷新'))
}

onMounted(() => {
  void loadAll()
})

onBeforeUnmount(() => {
  barChart?.destroy()
  pieChart?.destroy()
  barChart = null
  pieChart = null
})
</script>

<template>
  <div class="page">
    <div class="page-header">
      <h2 class="title">你好，{{ authStore.userName }}</h2>
      <el-button :icon="Refresh" :loading="loading" @click="refresh">刷新</el-button>
    </div>

    <el-alert
      v-if="error"
      type="error"
      :closable="false"
      show-icon
      class="page-alert"
      :title="error"
    >
      <el-button link type="primary" size="small" @click="loadAll">重试</el-button>
    </el-alert>

    <template v-else>
      <!-- 工时卡片 -->
      <el-row :gutter="16" class="cards">
        <el-col :xs="24" :sm="12">
          <el-card shadow="never" v-loading="loading">
            <div class="stat">
              <div class="stat-label">本周工时</div>
              <div class="stat-value">{{ weekHours.toFixed(1) }}<span class="unit">h</span></div>
              <div class="stat-sub">{{ formatMinutes(weekMinutes) }}</div>
            </div>
          </el-card>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-card shadow="never" v-loading="loading">
            <div class="stat">
              <div class="stat-label">本月工时</div>
              <div class="stat-value">{{ monthHours.toFixed(1) }}<span class="unit">h</span></div>
              <div class="stat-sub">{{ formatMinutes(monthMinutes) }}</div>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <!-- 图表区 -->
      <el-row :gutter="16" class="charts">
        <el-col :xs="24" :lg="14">
          <el-card shadow="never" v-loading="loading">
            <template #header>
              <div class="card-header">
                <span>每日工时</span>
                <el-radio-group v-model="barPeriod" size="small">
                  <el-radio-button value="week">本周</el-radio-button>
                  <el-radio-button value="month">本月</el-radio-button>
                </el-radio-group>
              </div>
            </template>
            <div v-show="hasBarData" class="chart-box">
              <canvas ref="barCanvas"></canvas>
            </div>
            <el-empty v-if="!loading && !hasBarData" :image-size="90">
              <template #description>
                <p>{{ barPeriod === 'week' ? '本周' : '本月' }}还没有工时记录</p>
                <p class="empty-hint">去「时间记录」开始计时或补录一条吧</p>
              </template>
            </el-empty>
          </el-card>
        </el-col>

        <el-col :xs="24" :lg="10">
          <el-card shadow="never" v-loading="loading">
            <template #header>
              <div class="card-header"><span>本月项目分布</span></div>
            </template>
            <div v-show="hasPieData" class="chart-box">
              <canvas ref="pieCanvas"></canvas>
            </div>
            <el-empty v-if="!loading && !hasPieData" :image-size="90">
              <template #description>
                <p>本月还没有项目工时分布</p>
                <p class="empty-hint">记录工时后，这里会按项目展示占比</p>
              </template>
            </el-empty>
          </el-card>
        </el-col>
      </el-row>
    </template>
  </div>
</template>

<style scoped>
.page {
  padding: 4px;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
}

.page-alert {
  margin-bottom: 16px;
}

.cards {
  margin-bottom: 16px;
}

.stat {
  text-align: center;
  padding: 8px 0;
}

.stat-label {
  color: #909399;
  font-size: 14px;
  margin-bottom: 8px;
}

.stat-value {
  font-size: 34px;
  font-weight: 700;
  color: #409eff;
  line-height: 1.1;
}

.stat-value .unit {
  font-size: 18px;
  font-weight: 500;
  margin-left: 4px;
  color: #909399;
}

.stat-sub {
  margin-top: 6px;
  color: #909399;
  font-size: 13px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
}

.chart-box {
  position: relative;
  height: 300px;
}

.empty-hint {
  margin: 4px 0 0;
  color: #909399;
  font-size: 13px;
}
</style>
