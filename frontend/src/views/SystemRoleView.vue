<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { Delete, Edit, Key, Plus, Refresh } from '@element-plus/icons-vue'
import {
  createRole,
  listRoles,
  removeRole,
  updateRole,
} from '@/api/role'
import RolePermissionDialog from '@/components/system/RolePermissionDialog.vue'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import type { RoleCreatePayload, RoleUpdatePayload, RoleVO } from '@/types/api'

/** 表单模型 */
interface RoleForm {
  code: string
  name: string
  description: string
  status: number
}

const userStore = useUserStore()
const canAdd = computed(() => hasPerm(userStore.permissions, 'system:role:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'system:role:edit'))
const canRemove = computed(() =>
  hasPerm(userStore.permissions, 'system:role:remove'),
)

/* ------------------------------- 列表 ------------------------------- */
const loading = ref(false)
const list = ref<RoleVO[]>([])

async function load(): Promise<void> {
  loading.value = true
  try {
    list.value = await listRoles()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loading.value = false
  }
}

/* ------------------------------- 表单 ------------------------------- */
const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)
const isEditing = computed(() => editingId.value !== null)

const form = reactive<RoleForm>({
  code: '',
  name: '',
  description: '',
  status: 1,
})

const rules: FormRules = {
  code: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    {
      // 与后端 RoleCreateRequest 校验保持一致：字母开头，可含字母/数字/下划线，最长 64
      pattern: /^[A-Za-z][A-Za-z0-9_]*$/,
      message: '编码只能包含字母、数字和下划线，且以字母开头',
      trigger: 'blur',
    },
    { max: 64, message: '编码长度不能超过 64', trigger: 'blur' },
  ],
  name: [
    { required: true, message: '请输入角色名称', trigger: 'blur' },
    { max: 64, message: '角色名称长度不能超过 64', trigger: 'blur' },
  ],
}

function resetForm(): void {
  editingId.value = null
  form.code = ''
  form.name = ''
  form.description = ''
  form.status = 1
  formRef.value?.clearValidate()
}

function openCreate(): void {
  resetForm()
  dialogVisible.value = true
}

// el-table 插槽的 row 类型为 Record<PropertyKey, any>，无法直接赋给业务类型，
// 因此表格事件入口统一接收 unknown，并在此收敛为 RoleVO
function openEdit(raw: unknown): void {
  const row = raw as RoleVO
  resetForm()
  editingId.value = row.id
  form.code = row.code
  form.name = row.name
  form.description = row.description ?? ''
  form.status = row.status
  dialogVisible.value = true
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value || submitting.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    if (editingId.value === null) {
      const payload: RoleCreatePayload = {
        code: form.code.trim(),
        name: form.name.trim(),
        description: form.description.trim() ? form.description.trim() : null,
      }
      await createRole(payload)
      ElMessage.success('新建角色成功')
    } else {
      const payload: RoleUpdatePayload = {
        name: form.name.trim(),
        description: form.description.trim() ? form.description.trim() : null,
        status: form.status,
      }
      await updateRole(editingId.value, payload)
      ElMessage.success('修改角色成功')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    submitting.value = false
  }
}

async function handleDelete(raw: unknown): Promise<void> {
  const row = raw as RoleVO
  const confirmed = await ElMessageBox.confirm(
    `确定删除角色「${row.name}（${row.code}）」吗？删除后不可恢复。`,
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
    await removeRole(row.id)
    ElMessage.success('删除成功')
    await load()
  } catch {
    // 内置角色或仍被用户引用时后端返回 400，提示由拦截器展示
  }
}

onMounted(() => {
  void load()
})

/* ----------------------------- 分配权限 ----------------------------- */
/** 角色分配权限（system:role:edit） */
const canAssign = computed(() => hasPerm(userStore.permissions, 'system:role:edit'))
const permissionVisible = ref(false)
const permissionRole = ref<RoleVO | null>(null)

function openPermission(raw: unknown): void {
  const row = raw as RoleVO
  permissionRole.value = row
  permissionVisible.value = true
}

function handlePermissionSaved(): void {
  void load()
}

</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <div class="page__header">
        <span class="page__hint">
          角色决定用户可见的菜单与操作权限；内置角色不可删除、编码不可修改。
        </span>
        <div class="page__actions">
          <el-button :icon="Refresh" @click="load">刷新</el-button>
          <el-button v-if="canAdd" type="primary" :icon="Plus" @click="openCreate">
            新建角色
          </el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column prop="code" label="编码" min-width="140" />
        <el-table-column prop="name" label="名称" min-width="140" />
        <el-table-column prop="description" label="描述" min-width="220">
          <template #default="{ row }">{{ row.description || '-' }}</template>
        </el-table-column>
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="row.builtin ? 'warning' : 'info'" size="small">
              {{ row.builtin ? '内置' : '自定义' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canAssign"
              link
              type="primary"
              :icon="Key"
              @click="openPermission(row)"
            >
              分配权限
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
              v-if="canRemove"
              link
              type="danger"
              :icon="Delete"
              :disabled="Boolean(row.builtin)"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无角色" />
        </template>
      </el-table>
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? '编辑角色' : '新建角色'"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="90px"
        @submit.prevent
      >
        <el-form-item label="编码" prop="code">
          <el-input
            v-model="form.code"
            :disabled="isEditing"
            maxlength="64"
            placeholder="如：REPORT_DESIGNER"
          />
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="如：报表设计者" maxlength="64" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="选填"
          />
        </el-form-item>
        <el-form-item v-if="isEditing" label="状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            active-text="启用"
            inactive-text="停用"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          保 存
        </el-button>
      </template>
    </el-dialog>

    <!-- 分配权限：菜单树勾选（show-checkbox，node-key=id，默认展开） -->
    <RolePermissionDialog
      v-if="permissionRole"
      v-model="permissionVisible"
      :role="permissionRole"
      @saved="handlePermissionSaved"
    />
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.page__hint {
  color: var(--app-text-secondary);
  font-size: 13px;
}

.page__actions {
  display: flex;
  gap: 8px;
}

.page__table-card {
  min-height: 320px;
}
</style>
