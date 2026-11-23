<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Document, Refresh, Search } from '@element-plus/icons-vue'
import { clearLoginLogs, clearOperLogs, listLoginLogs, listOperLogs } from '@/api/log'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import {
  formatDateTime,
  formatLogStatus,
  pickPageRecords,
  withLogTimeRange,
} from '@/utils/system'
import type { LoginLogQuery, LoginLogVO, OperLogQuery, OperLogVO } from '@/types/api'

/**
 * 日志管理（P0 五期）：
 * - 登录日志：用户名 / 状态 / 时间范围筛选，支持清空；
 * - 操作日志：标题 / 操作人 / 状态 / 时间范围筛选，支持查看详情与清空；
 * 分页字段统一使用后端 PageResult 的 records / total。
 */

const userStore = useUserStore()
const canRemove = computed(() => hasPerm(userStore.permissions, 'system:log:remove'))

type TabName = 'login' | 'oper'
const activeTab = ref<TabName>('login')

const statusOptions = [
  { label: '成功', value: 0 },
  { label: '失败', value: 1 },
]

/** 时间范围选择器的快捷项 */
const timeShortcuts = [
  {
    text: '最近一天',
    value: (): [Date, Date] => {
      const end = new Date()
      const begin = new Date(end.getTime() - 24 * 60 * 60 * 1000)
      return [begin, end]
    },
  },
  {
    text: '最近七天',
    value: (): [Date, Date] => {
      const end = new Date()
      const begin = new Date(end.getTime() - 7 * 24 * 60 * 60 * 1000)
      return [begin, end]
    },
  },
  {
    text: '最近三十天',
    value: (): [Date, Date] => {
      const end = new Date()
      const begin = new Date(end.getTime() - 30 * 24 * 60 * 60 * 1000)
      return [begin, end]
    },
  },
]

/* ----------------------------- 登录日志 ----------------------------- */
const loginLoading = ref(false)
const loginList = ref<LoginLogVO[]>([])
const loginTotal = ref(0)
const loginQuery = reactive({
  username: '',
  status: '' as number | '',
  pageNum: 1,
  pageSize: 10,
})
const loginTimeRange = ref<string[]>()

async function loadLoginLogs(): Promise<void> {
  loginLoading.value = true
  try {
    const base: LoginLogQuery = {
      pageNum: loginQuery.pageNum,
      pageSize: loginQuery.pageSize,
    }
    if (loginQuery.username.trim()) base.username = loginQuery.username.trim()
    if (loginQuery.status === 0 || loginQuery.status === 1) base.status = loginQuery.status
    const page = await listLoginLogs(withLogTimeRange(base, loginTimeRange.value))
    loginList.value = pickPageRecords<LoginLogVO>(page)
    loginTotal.value = page?.total ?? 0
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loginLoading.value = false
  }
}

function searchLogin(): void {
  loginQuery.pageNum = 1
  void loadLoginLogs()
}

function resetLogin(): void {
  loginQuery.username = ''
  loginQuery.status = ''
  loginTimeRange.value = undefined
  loginQuery.pageNum = 1
  void loadLoginLogs()
}

async function handleClearLogin(): Promise<void> {
  try {
    await ElMessageBox.confirm('清空后登录日志将无法恢复，确认清空？', '清空登录日志', {
      type: 'warning',
      confirmButtonText: '确认清空',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await clearLoginLogs()
    ElMessage.success('登录日志已清空')
    loginQuery.pageNum = 1
    await loadLoginLogs()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

/* ----------------------------- 操作日志 ----------------------------- */
const operLoading = ref(false)
const operList = ref<OperLogVO[]>([])
const operTotal = ref(0)
const operQuery = reactive({
  title: '',
  operName: '',
  status: '' as number | '',
  pageNum: 1,
  pageSize: 10,
})
const operTimeRange = ref<string[]>()

async function loadOperLogs(): Promise<void> {
  operLoading.value = true
  try {
    const base: OperLogQuery = {
      pageNum: operQuery.pageNum,
      pageSize: operQuery.pageSize,
    }
    if (operQuery.title.trim()) base.title = operQuery.title.trim()
    if (operQuery.operName.trim()) base.operName = operQuery.operName.trim()
    if (operQuery.status === 0 || operQuery.status === 1) base.status = operQuery.status
    const page = await listOperLogs(withLogTimeRange(base, operTimeRange.value))
    operList.value = pickPageRecords<OperLogVO>(page)
    operTotal.value = page?.total ?? 0
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    operLoading.value = false
  }
}

function searchOper(): void {
  operQuery.pageNum = 1
  void loadOperLogs()
}

function resetOper(): void {
  operQuery.title = ''
  operQuery.operName = ''
  operQuery.status = ''
  operTimeRange.value = undefined
  operQuery.pageNum = 1
  void loadOperLogs()
}

async function handleClearOper(): Promise<void> {
  try {
    await ElMessageBox.confirm('清空后操作日志将无法恢复，确认清空？', '清空操作日志', {
      type: 'warning',
      confirmButtonText: '确认清空',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await clearOperLogs()
    ElMessage.success('操作日志已清空')
    operQuery.pageNum = 1
    await loadOperLogs()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

/* ----------------------------- 详情弹窗 ----------------------------- */
const detailVisible = ref(false)
const detail = ref<OperLogVO | null>(null)

function openDetail(raw: unknown): void {
  detail.value = raw as OperLogVO
  detailVisible.value = true
}

function formatCostTime(costMs: number | null | undefined): string {
  if (typeof costMs !== 'number' || !Number.isFinite(costMs)) return '-'
  return costMs < 1000 ? `${costMs} ms` : `${(costMs / 1000).toFixed(2)} s`
}

function formatLogTime(value: string | null | undefined): string {
  if (!value) return '-'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : formatDateTime(date)
}

onMounted(() => {
  void loadLoginLogs()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="page__header-card">
      <div class="page__header">
        <div>
          <h2 class="page__title">日志管理</h2>
          <p class="page__subtitle">查看系统登录记录与关键操作记录，支持按条件筛选与清空。</p>
        </div>
      </div>
    </el-card>

    <el-tabs v-model="activeTab" class="log-tabs" @tab-change="activeTab === 'oper' && loadOperLogs()">
      <!-- 登录日志 -->
      <el-tab-pane label="登录日志" name="login">
        <el-card shadow="never" class="page__table-card">
          <div class="page__toolbar">
            <el-input
              v-model="loginQuery.username"
              placeholder="用户名"
              clearable
              class="page__input"
              @keyup.enter="searchLogin"
            />
            <el-select v-model="loginQuery.status" placeholder="状态" clearable class="page__select">
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-date-picker
              v-model="loginTimeRange"
              type="datetimerange"
              range-separator="至"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              value-format="YYYY-MM-DD HH:mm:ss"
              :shortcuts="timeShortcuts"
              class="page__date-range"
            />
            <el-button type="primary" :icon="Search" @click="searchLogin">查询</el-button>
            <el-button :icon="Refresh" @click="resetLogin">重置</el-button>
            <el-button
              v-if="canRemove"
              type="danger"
              plain
              :icon="Delete"
              @click="handleClearLogin"
            >
              清空日志
            </el-button>
          </div>

          <el-table v-loading="loginLoading" :data="loginList" border stripe>
            <el-table-column prop="username" label="用户名" min-width="140" />
            <el-table-column prop="ip" label="IP 地址" min-width="150" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 0 ? 'success' : 'danger'" disable-transitions>
                  {{ formatLogStatus(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="message" label="描述" min-width="200" show-overflow-tooltip />
            <el-table-column label="登录时间" width="180">
              <template #default="{ row }">{{ formatLogTime(row.loginTime) }}</template>
            </el-table-column>
            <el-table-column prop="userAgent" label="User-Agent" min-width="220" show-overflow-tooltip />
            <template #empty>
              <el-empty description="暂无登录日志" />
            </template>
          </el-table>

          <div class="page__pagination">
            <el-pagination
              v-model:current-page="loginQuery.pageNum"
              v-model:page-size="loginQuery.pageSize"
              :total="loginTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              background
              @size-change="searchLogin"
              @current-change="loadLoginLogs"
            />
          </div>
        </el-card>
      </el-tab-pane>

      <!-- 操作日志 -->
      <el-tab-pane label="操作日志" name="oper">
        <el-card shadow="never" class="page__table-card">
          <div class="page__toolbar">
            <el-input
              v-model="operQuery.title"
              placeholder="操作标题"
              clearable
              class="page__input"
              @keyup.enter="searchOper"
            />
            <el-input
              v-model="operQuery.operName"
              placeholder="操作人"
              clearable
              class="page__input"
              @keyup.enter="searchOper"
            />
            <el-select v-model="operQuery.status" placeholder="状态" clearable class="page__select">
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-date-picker
              v-model="operTimeRange"
              type="datetimerange"
              range-separator="至"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              value-format="YYYY-MM-DD HH:mm:ss"
              :shortcuts="timeShortcuts"
              class="page__date-range"
            />
            <el-button type="primary" :icon="Search" @click="searchOper">查询</el-button>
            <el-button :icon="Refresh" @click="resetOper">重置</el-button>
            <el-button
              v-if="canRemove"
              type="danger"
              plain
              :icon="Delete"
              @click="handleClearOper"
            >
              清空日志
            </el-button>
          </div>

          <el-table v-loading="operLoading" :data="operList" border stripe>
            <el-table-column prop="title" label="操作标题" min-width="140" show-overflow-tooltip />
            <el-table-column prop="businessType" label="业务类型" width="100" />
            <el-table-column prop="operName" label="操作人" width="100" />
            <el-table-column prop="requestUri" label="请求地址" min-width="150" show-overflow-tooltip />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 0 ? 'success' : 'danger'" disable-transitions>
                  {{ formatLogStatus(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="80">
              <template #default="{ row }">{{ formatCostTime(row.costMs) }}</template>
            </el-table-column>
            <el-table-column label="操作时间" width="170">
              <template #default="{ row }">{{ formatLogTime(row.operTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" :icon="Document" @click="openDetail(row)">
                  详情
                </el-button>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty description="暂无操作日志" />
            </template>
          </el-table>

          <div class="page__pagination">
            <el-pagination
              v-model:current-page="operQuery.pageNum"
              v-model:page-size="operQuery.pageSize"
              :total="operTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              background
              @size-change="searchOper"
              @current-change="loadOperLogs"
            />
          </div>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="detailVisible" title="操作日志详情" width="760px" destroy-on-close>
      <el-descriptions v-if="detail" :column="2" border>
        <el-descriptions-item label="操作标题">{{ detail.title || '-' }}</el-descriptions-item>
        <el-descriptions-item label="业务类型">{{ detail.businessType || '-' }}</el-descriptions-item>
        <el-descriptions-item label="操作人">{{ detail.operName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="操作 IP">{{ detail.operIp || '-' }}</el-descriptions-item>
        <el-descriptions-item label="请求方式">{{ detail.requestMethod || '-' }}</el-descriptions-item>
        <el-descriptions-item label="耗时">{{ formatCostTime(detail.costMs) }}</el-descriptions-item>
        <el-descriptions-item label="请求地址" :span="2">
          {{ detail.requestUri || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="方法" :span="2">
          {{ detail.method || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="detail.status === 0 ? 'success' : 'danger'" disable-transitions>
            {{ formatLogStatus(detail.status) }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="操作时间">{{ formatLogTime(detail.operTime) }}</el-descriptions-item>
        <el-descriptions-item label="请求参数" :span="2">
          <pre class="log-detail__code">{{ detail.operParam || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="返回结果" :span="2">
          <pre class="log-detail__code">{{ detail.jsonResult || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item v-if="detail.errorMsg" label="异常信息" :span="2">
          <pre class="log-detail__code log-detail__code--error">{{ detail.errorMsg }}</pre>
        </el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<style scoped>
.log-tabs {
  margin-top: 12px;
}

.page__date-range {
  width: 360px;
}

.log-detail__code {
  margin: 0;
  max-height: 220px;
  overflow: auto;
  font-family: var(--app-font-mono);
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;
}

.log-detail__code--error {
  color: var(--el-color-danger);
}
</style>
