<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  Delete,
  EditPen,
  Monitor,
  Plus,
  Promotion,
  Refresh,
  Search,
  Share,
  MoreFilled,
  SwitchButton,
  Timer,
  View,
} from '@element-plus/icons-vue'
import { listPages, publishPage, removePage, updatePageStatus } from '@/api/page'
import ShareDialog from '@/components/share/ShareDialog.vue'
import VersionDialog from '@/components/share/VersionDialog.vue'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import type { PageListQuery, PageVO } from '@/types/api'

/** 页面列表：关键字 / 状态筛选 + 新建、设计、发布、版本、分享、大屏、启停、删除 */
const router = useRouter()
const userStore = useUserStore()

const canAdd = computed(() => hasPerm(userStore.permissions, 'page:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'page:edit'))
const canRemove = computed(() => hasPerm(userStore.permissions, 'page:remove'))
/** 发布：兼容契约的 page:edit 与后端实际使用的 page:publish */
const canPublish = computed(
  () => hasPerm(userStore.permissions, 'page:publish') || canEdit.value,
)
/** 版本列表只需 page:list；还原需要 page:edit */
const canViewVersions = computed(() => hasPerm(userStore.permissions, 'page:list'))

const loading = ref(false)
const list = ref<PageVO[]>([])
const total = ref(0)
const query = reactive({
  keyword: '',
  status: '' as number | '',
  pageNum: 1,
  pageSize: 10,
})

/** 发布中的页面 id（按钮 loading 态） */
const publishingId = ref<number | null>(null)
/** 分享 / 版本弹窗的目标页面 */
const shareTarget = ref<PageVO | null>(null)
const shareVisible = ref(false)
const versionTarget = ref<PageVO | null>(null)
const versionVisible = ref(false)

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

/** 新建页面下拉：空白页面 / 从模板新建（模板市场 pick 模式） */
function handleCreateCommand(command: string | number | object): void {
  if (command === 'template') {
    void router.push({ path: '/template', query: { pick: '1' } })
    return
  }
  goCreate()
}

function goDesigner(raw: unknown): void {
  // el-table 插槽的 row 类型为 Record<PropertyKey, any>，统一收敛为 PageVO
  const row = raw as PageVO
  void router.push(`/designer/${row.id}`)
}

/** 预览：跳转只读预览页（与设计器工具栏「预览」同一页面） */
function goPreview(raw: unknown): void {
  const row = raw as PageVO
  void router.push(`/designer/${row.id}/preview`)
}

/** 发布页面：提示填写版本备注，成功后刷新列表（组件数不变但更新时间会变） */
async function handlePublish(raw: unknown): Promise<void> {
  const row = raw as PageVO
  let remark = ''
  try {
    const result = await ElMessageBox.prompt(
      '发布会把当前页面内容保存为一个新版本，可填写本次发布说明：',
      `发布页面「${row.name}」`,
      {
        confirmButtonText: '发布',
        cancelButtonText: '取消',
        inputPlaceholder: '版本备注（可留空）',
        inputValidator: (value: string) =>
          (value ?? '').length <= 255 || '备注不能超过 255 个字符',
      },
    )
    remark = (result.value ?? '').trim()
  } catch {
    return
  }
  publishingId.value = row.id
  try {
    const version = await publishPage(row.id, remark)
    const versionText =
      version && typeof version.versionNo === 'number' ? `v${version.versionNo}` : '新版本'
    ElMessage.success(`发布成功（${versionText}）`)
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    publishingId.value = null
  }
}

/** 打开分享管理弹窗 */
function openShare(raw: unknown): void {
  const row = raw as PageVO
  shareTarget.value = row
  shareVisible.value = true
}

/** 打开版本管理弹窗 */
function openVersions(raw: unknown): void {
  const row = raw as PageVO
  versionTarget.value = row
  versionVisible.value = true
}

/** 新窗口打开大屏预览（/screen/:pageId，隐藏菜单） */
function openScreen(raw: unknown): void {
  const row = raw as PageVO
  const href = router.resolve(`/screen/${row.id}`).href
  window.open(href, '_blank')
}
/** 「更多」下拉命令：版本记录 / 大屏预览 / 启停 / 删除 */
function handleMoreCommand(command: string, raw: unknown): void {
  switch (command) {
    case 'versions':
      openVersions(raw)
      break
    case 'screen':
      openScreen(raw)
      break
    case 'toggle':
      void handleToggleStatus(raw)
      break
    case 'remove':
      void handleDelete(raw)
      break
    default:
      break
  }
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
          <!-- 新建页面：空白页面或从模板市场选择模板创建 -->
          <el-dropdown trigger="click" @command="handleCreateCommand">
            <el-button type="primary" :icon="Plus">
              新建页面
              <el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="blank">空白页面</el-dropdown-item>
                <el-dropdown-item command="template">从模板新建</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column label="名称" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <el-button link type="primary" @click="goDesigner(row)">
              {{ row.name }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="描述" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.description || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="组件数" width="80" align="center">
          <template #default="{ row }">
            {{ typeof row.componentCount === 'number' ? row.componentCount : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">
            {{ row.updateTime || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" fixed="right">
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
            <!-- 预览：与设计器工具栏「预览」同一只读页面 -->
            <el-button link type="primary" :icon="View" @click="goPreview(row)">
              预览
            </el-button>
            <el-button
              v-if="canPublish"
              link
              type="success"
              :icon="Promotion"
              :loading="publishingId === row.id"
              @click="handlePublish(row)"
            >
              发布
            </el-button>
            <el-button
              v-if="canEdit"
              link
              type="primary"
              :icon="Share"
              @click="openShare(row)"
            >
              分享
            </el-button>
            <el-dropdown
              v-if="canViewVersions || canEdit || canRemove"
              trigger="click"
              @command="(command: string) => handleMoreCommand(command, row)"
            >
              <el-button link type="info" :icon="MoreFilled">更多</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="canViewVersions" command="versions" :icon="Timer">
                    版本记录
                  </el-dropdown-item>
                  <el-dropdown-item command="screen" :icon="Monitor">
                    大屏预览
                  </el-dropdown-item>
                  <el-dropdown-item v-if="canEdit" command="toggle" :icon="SwitchButton">
                    {{ row.status === 1 ? '停用' : '启用' }}
                  </el-dropdown-item>
                  <el-dropdown-item v-if="canRemove" command="remove" :icon="Delete" divided>
                    删除
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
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

    <ShareDialog
      v-if="shareTarget"
      v-model="shareVisible"
      :page-id="shareTarget.id"
      :page-name="shareTarget.name"
    />
    <VersionDialog
      v-if="versionTarget"
      v-model="versionVisible"
      :page-id="versionTarget.id"
      :page-name="versionTarget.name"
      :can-edit="canEdit"
      @restored="load"
    />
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
