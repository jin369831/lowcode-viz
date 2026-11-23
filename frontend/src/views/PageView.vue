<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Delete,
  EditPen,
  Plus,
  Refresh,
  Search,
  SwitchButton,
} from '@element-plus/icons-vue'
import { listPages, removePage, updatePageStatus } from '@/api/page'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import type { PageListQuery, PageVO } from '@/types/api'

/** 页面列表：关键字 / 状态筛选 + 新建、设计、启停、删除 */
const router = useRouter()
const userStore = useUserStore()

const canAdd = computed(() => hasPerm(userStore.permissions, 'page:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'page:edit'))
const canRemove = computed(() => hasPerm(userStore.permissions, 'page:remove'))

const loading = ref(false)
const list = ref<PageVO[]>([])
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
    const params: PageListQuery = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    }
    if (query.keyword.trim()) {
      params.keyword = query.keyword.trim()
    }
    if (query.status === 0 || query.status === 1) {
      params.status = query.status
    }
    const page = await listPages(params)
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

/* ------------------------------- 操作 ------------------------------- */
function goCreate(): void {
  // id 为 new 表示新建页面
  void router.push('/designer/new')
}

function goDesigner(raw: unknown): void {
  // el-table 插槽的 row 类型为 Record<PropertyKey, any>，统一收敛为 PageVO
  const row = raw as PageVO
  void router.push(`/designer/${row.id}`)
}

async function handleToggleStatus(raw: unknown): Promise<void> {
  const row = raw as PageVO
  const nextStatus = row.status === 1 ? 0 : 1
  const action = nextStatus === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(
      `确定要${action}页面「${row.name}」吗？`,
      `${action}确认`,
      { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await updatePageStatus(row.id, nextStatus)
    ElMessage.success(`${action}成功`)
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

async function handleDelete(raw: unknown): Promise<void> {
  const row = raw as PageVO
  try {
    await ElMessageBox.confirm(
      `删除页面「${row.name}」后，其全部组件将一并删除，确定继续吗？`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }
  try {
    await removePage(row.id)
    ElMessage.success('删除成功')
    // 当前页删空后回退一页，避免停留在空页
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
      <el-form :inline="true" @submit.prevent>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="页面名称 / 备注"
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
          <el-button type="primary" :icon="Plus" @click="goCreate">
            新建页面
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column label="名称" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <el-button link type="primary" @click="goDesigner(row)">
              {{ row.name }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="描述" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.description || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="组件数" width="100" align="center">
          <template #default="{ row }">
            {{ typeof row.componentCount === 'number' ? row.componentCount : '-' }}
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
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canEdit"
              link
              type="primary"
              :icon="EditPen"
              @click="goDesigner(row)"
            >
              设计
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
          <el-empty description="暂无页面，点击右上角「新建页面」开始" />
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
</style>
