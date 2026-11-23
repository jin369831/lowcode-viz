<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import {
  Connection,
  Delete,
  Edit,
  Plus,
  Refresh,
  Search,
} from '@element-plus/icons-vue'
import {
  createDataSource,
  listDataSources,
  removeDataSource,
  testDataSource,
  testSavedDataSource,
  updateDataSource,
  updateDataSourceStatus,
} from '@/api/datasource'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import type {
  ConnectionTestResult,
  DataSourcePayload,
  DataSourceQuery,
  DataSourceTestPayload,
  DataSourceType,
  DataSourceVO,
} from '@/types/api'

/** 表单模型：数字字段允许为空，提交前统一校验 */
interface DataSourceForm {
  name: string
  type: DataSourceType
  host: string
  port: number | undefined
  databaseName: string
  username: string
  password: string
  poolMax: number | undefined
  poolTimeout: number | undefined
  remark: string
}

const userStore = useUserStore()
const canAdd = computed(() => hasPerm(userStore.permissions, 'datasource:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'datasource:edit'))
const canRemove = computed(() =>
  hasPerm(userStore.permissions, 'datasource:remove'),
)
const canTest = computed(() => hasPerm(userStore.permissions, 'datasource:test'))

/* ------------------------------- 列表 ------------------------------- */
const loading = ref(false)
const list = ref<DataSourceVO[]>([])
const total = ref(0)
const query = reactive({
  keyword: '',
  status: '' as number | '',
  pageNum: 1,
  pageSize: 10,
})

async function load(): Promise<void> {
  loading.value = true
  try {
    const params: DataSourceQuery = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.status === 0 || query.status === 1) params.status = query.status
    const page = await listDataSources(params)
    list.value = page.records
    total.value = page.total
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNum = 1
  void load()
}

function handleReset(): void {
  query.keyword = ''
  query.status = ''
  query.pageNum = 1
  void load()
}

function handleSizeChange(): void {
  query.pageNum = 1
  void load()
}

/* ------------------------------- 表单 ------------------------------- */
const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)
const isEditing = computed(() => editingId.value !== null)

const form = reactive<DataSourceForm>({
  name: '',
  type: 'MYSQL',
  host: '',
  port: 3306,
  databaseName: '',
  username: '',
  password: '',
  poolMax: 10,
  // 后端 poolTimeout 单位为秒（默认 30，范围 1-600）
  poolTimeout: 30,
  remark: '',
})

/** H2 为内存库：主机/端口/用户名不参与连接，表单校验相应放宽 */
const isH2 = computed(() => form.type === 'H2')

const rules: FormRules = {
  name: [{ required: true, message: '请输入数据源名称', trigger: 'blur' }],
  host: [
    {
      validator: (_rule: unknown, value: string, callback: (error?: Error) => void) => {
        if (!isH2.value && !String(value ?? '').trim()) {
          callback(new Error('请输入主机地址'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  port: [
    {
      validator: (_rule: unknown, value: number, callback: (error?: Error) => void) => {
        if (isH2.value) {
          callback()
          return
        }
        if (value === undefined || value === null) {
          callback(new Error('请输入端口'))
          return
        }
        if (value < 1 || value > 65535) {
          callback(new Error('端口范围为 1-65535'))
          return
        }
        callback()
      },
      trigger: 'change',
    },
  ],
  databaseName: [{ required: true, message: '请输入数据库名', trigger: 'blur' }],
  username: [
    {
      validator: (_rule: unknown, value: string, callback: (error?: Error) => void) => {
        if (!isH2.value && !String(value ?? '').trim()) {
          callback(new Error('请输入用户名'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  password: [
    {
      // 新建必填；编辑留空表示不修改
      validator: (_rule: unknown, value: string, callback: (error?: Error) => void) => {
        if (!isEditing.value && !value) {
          callback(new Error('新建数据源时必须填写密码'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  poolMax: [
    {
      type: 'number',
      min: 1,
      max: 100,
      message: '连接池上限范围为 1-100',
      trigger: 'change',
    },
  ],
  poolTimeout: [
    {
      type: 'number',
      min: 1,
      max: 600,
      message: '连接池超时范围为 1-600 秒',
      trigger: 'change',
    },
  ],
}

/** 重置表单为初始值 */
function resetForm(): void {
  editingId.value = null
  form.name = ''
  form.type = 'MYSQL'
  form.host = ''
  form.port = 3306
  form.databaseName = ''
  form.username = ''
  form.password = ''
  form.poolMax = 10
  form.poolTimeout = 30
  form.remark = ''
  testResult.value = null
  formRef.value?.clearValidate()
}

function openCreate(): void {
  resetForm()
  dialogVisible.value = true
}

// el-table 插槽的 row 类型为 Record<PropertyKey, any>，无法直接赋给业务类型，
// 因此表格事件入口统一接收 unknown，并在此收敛为 DataSourceVO
function openEdit(raw: unknown): void {
  const row = raw as DataSourceVO
  resetForm()
  editingId.value = row.id
  form.name = row.name
  form.type = row.type
  form.host = row.host
  form.port = row.port
  form.databaseName = row.databaseName
  form.username = row.username
  // 后端不返回密码，编辑时留空表示不修改
  form.password = ''
  form.poolMax = row.poolMax
  form.poolTimeout = row.poolTimeout
  form.remark = row.remark ?? ''
  dialogVisible.value = true
}

/** 组装提交 / 测试用的入参；数字缺失时返回 null */
function buildPayload(): DataSourcePayload | null {
  const port = form.port
  const poolMax = form.poolMax
  const poolTimeout = form.poolTimeout
  if (port === undefined || poolMax === undefined || poolTimeout === undefined) {
    return null
  }
  return {
    name: form.name.trim(),
    type: form.type,
    host: form.host.trim(),
    port,
    databaseName: form.databaseName.trim(),
    username: form.username.trim(),
    password: form.password,
    poolMax,
    poolTimeout,
    remark: form.remark.trim() ? form.remark.trim() : null,
  }
}

/** 组装临时连接测试入参（只含连接参数，不含连接池等保存项） */
function buildTestPayload(): DataSourceTestPayload | null {
  const port = form.port
  if (port === undefined || !form.databaseName.trim()) {
    return null
  }
  if (!isH2.value && (!form.host.trim() || !form.username.trim())) {
    return null
  }
  return {
    type: form.type,
    host: form.host.trim(),
    port,
    databaseName: form.databaseName.trim(),
    username: form.username.trim(),
    password: form.password,
  }
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value || submitting.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const payload = buildPayload()
  if (!payload) {
    ElMessage.warning('请完整填写端口、连接池上限与超时时间')
    return
  }

  submitting.value = true
  try {
    if (editingId.value === null) {
      await createDataSource(payload)
      ElMessage.success('新建数据源成功')
    } else {
      await updateDataSource(editingId.value, payload)
      ElMessage.success('修改数据源成功')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    submitting.value = false
  }
}

/* ----------------------------- 连接测试 ----------------------------- */
const testing = ref(false)
const testResult = ref<ConnectionTestResult | null>(null)

/** 弹窗内临时连接测试（不落库） */
async function handleTestConnection(): Promise<void> {
  if (testing.value) return
  const payload = buildTestPayload()
  if (!payload) {
    ElMessage.warning('请先完整填写主机、端口、库名与用户名')
    return
  }
  if (isEditing.value && !payload.password) {
    ElMessage.warning('编辑状态下请输入密码，或使用列表中的“测试连接”')
    return
  }

  testing.value = true
  testResult.value = null
  try {
    const result = await testDataSource(payload)
    testResult.value = result
    if (result.success) {
      ElMessage.success(`连接成功，延迟 ${result.latencyMs} ms`)
    } else {
      ElMessage.error(result.message || '连接测试失败')
    }
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    testing.value = false
  }
}

const testingRowId = ref<number | null>(null)
const resultDialogVisible = ref(false)
const rowTestResult = ref<ConnectionTestResult | null>(null)
const rowTestName = ref('')

/** 测试已保存的数据源 */
async function handleRowTest(raw: unknown): Promise<void> {
  const row = raw as DataSourceVO
  if (testingRowId.value !== null) return
  testingRowId.value = row.id
  try {
    const result = await testSavedDataSource(row.id)
    rowTestName.value = row.name
    rowTestResult.value = result
    resultDialogVisible.value = true
    // 后端会把 last_check_time / last_check_ok 写回，刷新列表展示最新结果
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    testingRowId.value = null
  }
}

/* --------------------------- 状态 / 删除 --------------------------- */
async function handleToggleStatus(raw: unknown): Promise<void> {
  const row = raw as DataSourceVO
  const nextStatus = row.status === 1 ? 0 : 1
  const action = nextStatus === 1 ? '启用' : '停用'
  const confirmed = await ElMessageBox.confirm(
    `确定要${action}数据源「${row.name}」吗？`,
    `${action}确认`,
    { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' },
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) return

  try {
    await updateDataSourceStatus(row.id, nextStatus)
    ElMessage.success(`${action}成功`)
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

async function handleDelete(raw: unknown): Promise<void> {
  const row = raw as DataSourceVO
  const confirmed = await ElMessageBox.confirm(
    `删除后不可恢复，确定删除数据源「${row.name}」吗？`,
    '删除确认',
    {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消',
    },
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) return

  try {
    await removeDataSource(row.id)
    ElMessage.success('删除成功')
    // 当前页删空时回退一页
    if (list.value.length === 1 && query.pageNum > 1) {
      query.pageNum -= 1
    }
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="名称 / 主机 / 库名"
            clearable
            style="width: 220px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="query.status"
            placeholder="全部"
            clearable
            style="width: 120px"
          >
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">
            查询
          </el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
        <el-form-item v-if="canAdd" class="page__toolbar">
          <el-button type="primary" :icon="Plus" @click="openCreate">
            新建数据源
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="type" label="类型" width="100">
          <template #default="{ row }">
            <el-tag type="info" size="small">{{ row.type }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="主机" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.host }}:{{ row.port }}</template>
        </el-table-column>
        <el-table-column prop="databaseName" label="库名" min-width="120" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近检查" min-width="180">
          <template #default="{ row }">
            <template v-if="row.lastCheckTime">
              <el-tag
                :type="row.lastCheckOk ? 'success' : 'danger'"
                size="small"
                class="page__check-tag"
              >
                {{ row.lastCheckOk ? '正常' : '异常' }}
              </el-tag>
              <span class="page__muted">{{ row.lastCheckTime }}</span>
            </template>
            <span v-else class="page__muted">未检查</span>
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="170" />
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canTest"
              link
              type="primary"
              :icon="Connection"
              :loading="testingRowId === row.id"
              @click="handleRowTest(row)"
            >
              测试连接
            </el-button>
            <el-button
              v-if="canEdit"
              link
              type="primary"
              :icon="Edit"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="canEdit"
              link
              type="warning"
              @click="handleToggleStatus(row)"
            >
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button
              v-if="canRemove"
              link
              type="danger"
              :icon="Delete"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无数据源" />
        </template>
      </el-table>

      <div class="page__pagination">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @size-change="handleSizeChange"
          @current-change="load"
        />
      </div>
    </el-card>

    <!-- 新建 / 编辑 -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? '编辑数据源' : '新建数据源'"
      width="620px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="100px"
        @submit.prevent
      >
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="名称" prop="name">
              <el-input v-model="form.name" placeholder="如：业务库" maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="类型" prop="type">
              <el-select v-model="form.type" style="width: 100%">
                <el-option label="MySQL" value="MYSQL" />
                <el-option label="H2（演示用）" value="H2" />
              </el-select>
              <div v-if="form.type === 'H2'" class="page__hint">
                H2 为本机内存库，仅用于演示与自动化测试：连接只使用「数据库名」，
                主机/端口/用户名不参与连接。
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="主机" prop="host">
              <el-input v-model="form.host" placeholder="如：127.0.0.1" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="端口" prop="port">
              <el-input-number
                v-model="form.port"
                :min="1"
                :max="65535"
                controls-position="right"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="数据库名" prop="databaseName">
              <el-input v-model="form.databaseName" placeholder="如：lowcode" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="用户名" prop="username">
              <el-input v-model="form.username" placeholder="数据库用户名" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="密码" prop="password">
              <el-input
                v-model="form.password"
                type="password"
                show-password
                :placeholder="isEditing ? '留空表示不修改' : '请输入密码'"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="连接池上限" prop="poolMax">
              <el-input-number
                v-model="form.poolMax"
                :min="1"
                :max="100"
                controls-position="right"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="连接池超时" prop="poolTimeout">
              <el-input-number
                v-model="form.poolTimeout"
                :min="1"
                :max="600"
                controls-position="right"
                style="width: 100%"
              />
              <span class="page__unit">秒</span>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input
                v-model="form.remark"
                type="textarea"
                :rows="2"
                maxlength="255"
                show-word-limit
                placeholder="选填"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-alert
          v-if="testResult"
          :type="testResult.success ? 'success' : 'error'"
          :title="
            testResult.success
              ? '连接成功'
              : `连接失败：${testResult.message || '未知错误'}`
          "
          :description="
            testResult.success
              ? `${testResult.productName || 'MySQL'} ${
                  testResult.productVersion || ''
                }　延迟 ${testResult.latencyMs} ms`
              : undefined
          "
          show-icon
          :closable="false"
          class="page__test-alert"
        />
      </el-form>

      <template #footer>
        <el-button v-if="canTest" :loading="testing" @click="handleTestConnection">
          测试连接
        </el-button>
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          保 存
        </el-button>
      </template>
    </el-dialog>

    <!-- 已保存数据源的测试结果 -->
    <el-dialog v-model="resultDialogVisible" title="连接测试结果" width="440px">
      <el-descriptions v-if="rowTestResult" :column="1" border>
        <el-descriptions-item label="数据源">
          {{ rowTestName }}
        </el-descriptions-item>
        <el-descriptions-item label="结果">
          <el-tag :type="rowTestResult.success ? 'success' : 'danger'" size="small">
            {{ rowTestResult.success ? '成功' : '失败' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="延迟">
          {{ rowTestResult.latencyMs }} ms
        </el-descriptions-item>
        <el-descriptions-item label="产品">
          {{ rowTestResult.productName || '-' }}
          {{ rowTestResult.productVersion || '' }}
        </el-descriptions-item>
        <el-descriptions-item label="信息">
          {{ rowTestResult.message || '-' }}
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="resultDialogVisible = false">
          知道了
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page__toolbar {
  margin-left: auto;
  margin-right: 0;
}

.page__table-card {
  min-height: 320px;
}

.page__pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.page__muted {
  margin-left: 6px;
  color: var(--app-text-secondary);
  font-size: 12px;
}

.page__check-tag {
  margin-right: 2px;
}

.page__unit {
  margin-left: 8px;
  color: var(--app-text-secondary);
  font-size: 12px;
}

.page__test-alert {
  margin-top: 4px;
}

.page__hint {
  margin-top: 4px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
</style>
