<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { CopyDocument, Delete, Plus } from '@element-plus/icons-vue'
import { listPageVersions } from '@/api/page'
import { createShare, listShares, removeShare, updateShare } from '@/api/share'
import { buildShareLink, copyText, formatExpireAt, formatShareAccessMode } from '@/utils/view'
import type { PageVersionVO, ShareAccessMode, ShareVO } from '@/types/api'

/**
 * 分享管理弹窗（P0 四期）：
 * - 列出页面已有的分享链接（公开 / 密码访问），支持复制链接、启停、删除；
 * - 新建分享：可选版本（默认最新发布版本）、访问模式、密码、有效期；
 * - 链接由前端拼接 `${location.origin}/view/${token}`。
 */
const props = defineProps<{
  modelValue: boolean
  pageId: number
  pageName?: string
}>()

const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const shares = ref<ShareVO[]>([])
const versions = ref<PageVersionVO[]>([])
const loading = ref(false)
const creating = ref(false)
const formRef = ref<FormInstance>()

interface ShareForm {
  accessMode: ShareAccessMode
  password: string
  expireAt: string | null
  versionId: number | null
}

const form = reactive<ShareForm>({
  accessMode: 'PUBLIC',
  password: '',
  expireAt: null,
  versionId: null,
})

/** 密码规则仅在选择密码模式时生效 */
const rules = computed<FormRules<ShareForm>>(() => ({
  accessMode: [{ required: true, message: '请选择访问模式', trigger: 'change' }],
  password:
    form.accessMode === 'PASSWORD'
      ? [
          { required: true, message: '请输入访问密码', trigger: 'blur' },
          { min: 4, max: 32, message: '密码长度需为 4-32 位', trigger: 'blur' },
        ]
      : [],
}))

/**
 * el-table 插槽的 row 类型为 Record<PropertyKey, any>（element-plus DefaultRow），
 * 索引签名不满足具体接口，因此事件处理函数先收 unknown 再显式收敛。
 */
function asShare(raw: unknown): ShareVO {
  return raw as ShareVO
}

/** 分享链接（浏览器端拼接） */
function shareLink(raw: unknown): string {
  return buildShareLink(asShare(raw).token, window.location.origin)
}

async function loadShares(): Promise<void> {
  loading.value = true
  try {
    shares.value = await listShares(props.pageId)
  } catch {
    shares.value = []
  } finally {
    loading.value = false
  }
}

async function loadVersions(): Promise<void> {
  try {
    versions.value = await listPageVersions(props.pageId)
  } catch {
    versions.value = []
  }
}

function resetForm(): void {
  form.accessMode = 'PUBLIC'
  form.password = ''
  form.expireAt = null
  form.versionId = null
  formRef.value?.clearValidate()
}

/** 新建分享 */
async function handleCreate(): Promise<void> {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  creating.value = true
  try {
    await createShare({
      pageId: props.pageId,
      accessMode: form.accessMode,
      password: form.accessMode === 'PASSWORD' ? form.password.trim() : null,
      expireAt: form.expireAt || null,
      versionId: form.versionId,
    })
    ElMessage.success('分享链接已创建')
    resetForm()
    await loadShares()
  } finally {
    creating.value = false
  }
}

/** 复制分享链接 */
async function handleCopy(raw: unknown): Promise<void> {
  const ok = await copyText(shareLink(raw))
  if (ok) {
    ElMessage.success('链接已复制')
  } else {
    ElMessage.error('复制失败，请手动选择链接复制')
  }
}

/** 启用 / 停用分享（切换 enabled） */
async function handleToggleEnabled(raw: unknown): Promise<void> {
  const share = asShare(raw)
  const enabled = share.enabled ? 0 : 1
  await updateShare(share.id, { enabled })
  ElMessage.success(enabled ? '分享已启用' : '分享已停用')
  await loadShares()
}

/** 删除分享 */
async function handleRemove(raw: unknown): Promise<void> {
  const share = asShare(raw)
  try {
    await ElMessageBox.confirm('删除后该链接立即失效，确定删除吗？', '删除分享', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await removeShare(share.id)
  ElMessage.success('分享已删除')
  await loadShares()
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void Promise.all([loadShares(), loadVersions()])
    }
  },
  // 打开即加载（组件由 v-if 控制，初次创建时 modelValue 已是 true，watch 需要 immediate）
  { immediate: true },
)
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="`分享管理${props.pageName ? ` · ${props.pageName}` : ''}`"
    width="1080px"
  >
    <!-- 新建分享 -->
    <el-form ref="formRef" :model="form" :rules="rules" inline label-width="88px" class="share-dialog__form">
      <el-form-item label="访问模式" prop="accessMode">
        <el-radio-group v-model="form.accessMode">
          <el-radio value="PUBLIC">公开访问</el-radio>
          <el-radio value="PASSWORD">密码访问</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="form.accessMode === 'PASSWORD'" label="访问密码" prop="password">
        <el-input
          v-model="form.password"
          type="password"
          show-password
          maxlength="32"
          placeholder="4-32 位"
          class="share-dialog__password"
        />
      </el-form-item>
      <el-form-item label="版本">
        <el-select v-model="form.versionId" clearable placeholder="最新发布版本" class="share-dialog__version">
          <el-option
            v-for="item in versions"
            :key="item.id"
            :label="item.remark ? `v${item.versionNo} · ${item.remark}` : `v${item.versionNo}`"
            :value="item.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="有效期">
        <el-date-picker
          v-model="form.expireAt"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
          placeholder="留空表示永久"
          class="share-dialog__expire"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :icon="Plus" :loading="creating" @click="handleCreate">
          生成链接
        </el-button>
      </el-form-item>
    </el-form>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="链接格式为 /view/{token}；密码模式需访问者输入密码，有效期留空表示永久有效。"
      class="share-dialog__tip"
    />

    <!-- 已有分享 -->
    <el-table v-loading="loading" :data="shares" empty-text="暂无分享链接" max-height="360">
      <el-table-column label="访问链接" min-width="300">
        <template #default="{ row }">
          <div class="share-dialog__link-cell">
            <span class="share-dialog__link">{{ shareLink(row) }}</span>
            <el-button link type="primary" :icon="CopyDocument" @click="handleCopy(row)">复制</el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="访问方式" width="110">
        <template #default="{ row }">
          <el-tag :type="row.accessMode === 'PASSWORD' ? 'warning' : 'success'" size="small">
            {{ formatShareAccessMode(row.accessMode) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="版本" width="80">
        <template #default="{ row }">{{ row.versionNo ? `v${row.versionNo}` : '-' }}</template>
      </el-table-column>
      <el-table-column prop="viewCount" label="访问次数" width="90" />
      <el-table-column label="有效期" width="170">
        <template #default="{ row }">{{ formatExpireAt(row.expireAt) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
            {{ row.enabled ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="warning" @click="handleToggleEnabled(row)">
            {{ row.enabled ? '停用' : '启用' }}
          </el-button>
          <el-button link type="danger" :icon="Delete" @click="handleRemove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>
</template>

<style scoped>
.share-dialog__form {
  margin-bottom: 4px;
}

.share-dialog__password {
  width: 180px;
}

.share-dialog__version {
  width: 220px;
}

.share-dialog__expire {
  width: 220px;
}

.share-dialog__tip {
  margin: 4px 0 12px;
}

.share-dialog__link-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.share-dialog__link {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-family: var(--app-font-mono);
  font-size: 12px;
  color: #4a5a72;
}
</style>
