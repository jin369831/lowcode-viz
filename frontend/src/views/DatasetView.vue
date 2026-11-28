<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Delete,
  Edit,
  Plus,
  Refresh,
  Search,
  SwitchButton,
} from '@element-plus/icons-vue'
import {
  listDatasets,
  removeDataset,
  updateDatasetStatus,
} from '@/api/dataset'
import { listDataSources } from '@/api/datasource'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import { buildSqlSummary, countEnabledFilters } from '@/utils/dataset'
import type { DatasetQuery, DatasetVO, DataSourceVO } from '@/types/api'

const router = useRouter()
const userStore = useUserStore()

const canAdd = computed(() => hasPerm(userStore.permissions, 'dataset:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'dataset:edit'))
const canRemove = computed(() => hasPerm(userStore.permissions, 'dataset:remove'))

/* ------------------------------- 列表 ------------------------------- */
const loading = ref(false)
const list = ref<DatasetVO[]>([])
const total = ref(0)
const query = reactive({
  keyword: '',
  datasourceId: '' as number | '',
  status: '' as number | '',
  pageNum: 1,
  pageSize: 10,
})

/** 数据源筛选下拉选项（一次性取前 100 条，足够筛选使用） */
const datasourceOptions = ref<DataSourceVO[]>([])

async function loadDatasourceOptions(): Promise<void> {
  try {
    const page = await listDataSources({ pageNum: 1, pageSize: 100 })
    datasourceOptions.value = page.records
  } catch {
    // 选项加载失败不影响列表展示，错误提示由 request 拦截器统一处理
  }
}

async function load(): Promise<void> {
  loading.value = true
  try {
    const params: DatasetQuery = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    }
    if (query.keyword.trim()) {
      params.keyword = query.keyword.trim()
    }
    if (typeof query.datasourceId === 'number') {
      params.datasourceId = query.datasourceId
    }
    if (query.status === 0 || query.status === 1) {
      params.status = query.status
    }

    const page = await listDatasets(params)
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
  query.datasourceId = ''
  query.status = ''
  query.pageNum = 1
  void load()
}

function handleSizeChange(): void {
  query.pageNum = 1
  void load()
}

/* ------------------------------- 操作 ------------------------------- */
function goCreate(): void {
  // id 为 new 表示新建
  void router.push('/dataset/new/edit')
}

function goEdit(raw: unknown): void {
  // el-table 插槽的 row 类型为 Record<PropertyKey, any>，无法直接赋给业务类型，
  // 因此表格事件入口统一接收 unknown，并在此收敛为 DatasetVO
  const row = raw as DatasetVO
  void router.push(`/dataset/${row.id}/edit`)
}

async function handleToggleStatus(raw: unknown): Promise<void> {
  const row = raw as DatasetVO
  const nextStatus = row.status === 1 ? 0 : 1
  const action = nextStatus === 1 ? '启用' : '停用'
  const confirmed = await ElMessageBox.confirm(
    `确定要${action}数据集「${row.name}」吗？`,
    `${action}确认`,
    { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' },
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) {
    return
  }

  try {
    await updateDatasetStatus(row.id, nextStatus)
    ElMessage.success(`${action}成功`)
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

async function handleDelete(raw: unknown): Promise<void> {
  const row = raw as DatasetVO
  const confirmed = await ElMessageBox.confirm(
    `删除后不可恢复，确定删除数据集「${row.name}」吗？`,
    '删除确认',
    {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消',
    },
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) {
    return
  }

  try {
    await removeDataset(row.id)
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
  void loadDatasourceOptions()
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
            placeholder="名称 / SQL"
            clearable
            style="width: 220px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="数据源">
          <el-select
            v-model="query.datasourceId"
            placeholder="全部"
            clearable
            style="width: 180px"
          >
            <el-option
              v-for="item in datasourceOptions"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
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
          <el-button type="primary" :icon="Plus" @click="goCreate">
            新建数据集
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="数据源" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.datasourceName || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="SQL 摘要" min-width="260">
          <template #default="{ row }">
            <div class="page__sql-cell">
              <span class="page__sql" :title="row.sqlText">{{ buildSqlSummary(row.sqlText) }}</span>
              <!-- 过滤规则标记：仅有启用的规则时展示条数 -->
              <el-tag
                v-if="countEnabledFilters(row.filterRules) > 0"
                size="small"
                type="info"
                class="page__filter-tag"
              >
                {{ countEnabledFilters(row.filterRules) }} 条过滤
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template #default="{ row }">
            {{ row.updateTime || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canEdit"
              link
              type="primary"
              :icon="Edit"
              @click="goEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="canEdit"
              link
              type="warning"
              :icon="SwitchButton"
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
          <el-empty description="暂无数据集，点击右上角「新建数据集」开始" />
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

.page__sql-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
}

.page__sql {
  max-width: 100%;
  overflow: hidden;
  font-family: var(--app-font-mono);
  font-size: 12px;
  color: var(--app-text);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.page__filter-tag {
  flex-shrink: 0;
}
</style>
