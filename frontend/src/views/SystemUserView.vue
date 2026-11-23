<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { Delete, Edit, Key, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  createUser,
  listUsers,
  removeUser,
  resetUserPassword,
  updateUser,
  updateUserStatus,
} from '@/api/user'
import { roleOptions } from '@/api/role'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import type {
  RoleBrief,
  UserCreatePayload,
  UserQuery,
  UserUpdatePayload,
  UserVO,
} from '@/types/api'

/** 表单模型：编辑时 username / password 不参与提交 */
interface UserForm {
  username: string
  nickname: string
  password: string
  email: string
  phone: string
  status: number
  roleIds: number[]
}

const userStore = useUserStore()
const canAdd = computed(() => hasPerm(userStore.permissions, 'system:user:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'system:user:edit'))
const canRemove = computed(() =>
  hasPerm(userStore.permissions, 'system:user:remove'),
)
const canResetPwd = computed(() =>
  hasPerm(userStore.permissions, 'system:user:resetPwd'),
)
/** 当前登录用户 id：禁止删除 / 禁用自己 */
const selfId = computed(() => userStore.userInfo?.id ?? null)

/* ------------------------------- 列表 ------------------------------- */
const loading = ref(false)
const list = ref<UserVO[]>([])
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
    const params: UserQuery = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.status === 0 || query.status === 1) params.status = query.status
    const page = await listUsers(params)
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

/* ----------------------------- 角色选项 ----------------------------- */
const roles = ref<RoleBrief[]>([])

async function loadRoles(): Promise<void> {
  if (roles.value.length > 0) return
  try {
    roles.value = await roleOptions()
  } catch {
    // 角色下拉加载失败不阻塞列表
  }
}

/* ------------------------------- 表单 ------------------------------- */
const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)
const isEditing = computed(() => editingId.value !== null)

const form = reactive<UserForm>({
  username: '',
  nickname: '',
  password: '',
  email: '',
  phone: '',
  status: 1,
  roleIds: [],
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    {
      // 与后端 UserCreateRequest 校验保持一致：非空、最长 64
      pattern: /^[A-Za-z0-9_]{1,64}$/,
      message: '用户名只能包含字母、数字或下划线，最长 64 位',
      trigger: 'blur',
    },
  ],
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { max: 64, message: '昵称长度不能超过 64', trigger: 'blur' },
  ],
  password: [
    {
      // 仅新建时必填；后端要求 6-64 位
      validator: (_rule: unknown, value: string, callback: (error?: Error) => void) => {
        if (isEditing.value) {
          callback()
          return
        }
        if (!value) {
          callback(new Error('请输入初始密码'))
          return
        }
        if (value.length < 6 || value.length > 64) {
          callback(new Error('密码长度需在 6-64 位之间'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  email: [
    {
      validator: (_rule: unknown, value: string, callback: (error?: Error) => void) => {
        if (!value) {
          callback()
          return
        }
        if (value.length > 128) {
          callback(new Error('邮箱长度不能超过 128'))
          return
        }
        const ok = /^[\w.+-]+@[\w-]+(\.[\w-]+)+$/.test(value)
        callback(ok ? undefined : new Error('邮箱格式不正确'))
      },
      trigger: 'blur',
    },
  ],
  phone: [
    {
      // 后端仅限制最长 32，这里放宽为数字与常见分隔符
      validator: (_rule: unknown, value: string, callback: (error?: Error) => void) => {
        if (!value) {
          callback()
          return
        }
        if (value.length > 32) {
          callback(new Error('手机号长度不能超过 32'))
          return
        }
        const ok = /^[\d+\-() ]+$/.test(value)
        callback(ok ? undefined : new Error('手机号格式不正确'))
      },
      trigger: 'blur',
    },
  ],
  roleIds: [
    {
      type: 'array',
      required: true,
      message: '请至少选择一个角色',
      trigger: 'change',
    },
  ],
}

function buildUpdatePayload(): UserUpdatePayload {
  return {
    nickname: form.nickname.trim(),
    email: form.email.trim() ? form.email.trim() : null,
    phone: form.phone.trim() ? form.phone.trim() : null,
    status: form.status,
    roleIds: form.roleIds,
  }
}

function resetForm(): void {
  editingId.value = null
  form.username = ''
  form.nickname = ''
  form.password = ''
  form.email = ''
  form.phone = ''
  form.status = 1
  form.roleIds = []
  formRef.value?.clearValidate()
}

function openCreate(): void {
  resetForm()
  void loadRoles()
  dialogVisible.value = true
}

// el-table 插槽的 row 类型为 Record<PropertyKey, any>，无法直接赋给业务类型，
// 因此表格事件入口统一接收 unknown，并在此收敛为 UserVO
function openEdit(raw: unknown): void {
  const row = raw as UserVO
  resetForm()
  void loadRoles()
  editingId.value = row.id
  form.username = row.username
  form.nickname = row.nickname
  form.password = ''
  form.email = row.email ?? ''
  form.phone = row.phone ?? ''
  form.status = row.status
  form.roleIds = row.roles.map((role) => role.id)
  dialogVisible.value = true
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value || submitting.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    if (editingId.value === null) {
      const payload: UserCreatePayload = {
        username: form.username.trim(),
        nickname: form.nickname.trim(),
        password: form.password,
        email: form.email.trim() ? form.email.trim() : null,
        phone: form.phone.trim() ? form.phone.trim() : null,
        status: form.status,
        roleIds: form.roleIds,
      }
      await createUser(payload)
      ElMessage.success('新建用户成功')
    } else {
      await updateUser(editingId.value, buildUpdatePayload())
      ElMessage.success('修改用户成功')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    submitting.value = false
  }
}

/* --------------------------- 重置密码 / 状态 / 删除 --------------------------- */
async function handleResetPassword(raw: unknown): Promise<void> {
  const row = raw as UserVO
  const result = await ElMessageBox.prompt(
    `请输入「${row.username}」的新密码（6-64 位）`,
    '重置密码',
    {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputType: 'password',
      inputValidator: (value: string) =>
        value.length >= 6 && value.length <= 64
          ? true
          : '密码长度需在 6-64 位之间',
    },
  )
    .then((data) => data)
    .catch(() => null)
  if (!result) return

  try {
    await resetUserPassword(row.id, result.value)
    ElMessage.success('密码重置成功')
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

async function handleToggleStatus(raw: unknown): Promise<void> {
  const row = raw as UserVO
  const nextStatus = row.status === 1 ? 0 : 1
  const action = nextStatus === 1 ? '启用' : '停用'
  const confirmed = await ElMessageBox.confirm(
    `确定要${action}用户「${row.username}」吗？`,
    `${action}确认`,
    { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' },
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) return

  try {
    await updateUserStatus(row.id, nextStatus)
    ElMessage.success(`${action}成功`)
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

async function handleDelete(raw: unknown): Promise<void> {
  const row = raw as UserVO
  const confirmed = await ElMessageBox.confirm(
    `删除后不可恢复，确定删除用户「${row.username}」吗？`,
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
    await removeUser(row.id)
    ElMessage.success('删除成功')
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
            placeholder="用户名 / 昵称"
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
            新建用户
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column prop="username" label="用户名" min-width="130" />
        <el-table-column prop="nickname" label="昵称" min-width="130" />
        <el-table-column label="角色" min-width="180">
          <template #default="{ row }">
            <el-tag
              v-for="role in row.roles"
              :key="role.id"
              size="small"
              class="page__role-tag"
            >
              {{ role.name }}
            </el-tag>
            <span v-if="row.roles.length === 0" class="page__muted">未分配</span>
          </template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="170">
          <template #default="{ row }">{{ row.email || '-' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="130">
          <template #default="{ row }">{{ row.phone || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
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
              v-if="canResetPwd"
              link
              type="primary"
              :icon="Key"
              @click="handleResetPassword(row)"
            >
              重置密码
            </el-button>
            <el-button
              v-if="canEdit"
              link
              type="warning"
              :disabled="row.id === selfId"
              @click="handleToggleStatus(row)"
            >
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button
              v-if="canRemove"
              link
              type="danger"
              :icon="Delete"
              :disabled="row.id === selfId"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无用户" />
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

    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? '编辑用户' : '新建用户'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="90px"
        @submit.prevent
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            :disabled="isEditing"
            maxlength="64"
            placeholder="字母、数字或下划线，最长 64 位"
          />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" maxlength="64" placeholder="请输入昵称" />
        </el-form-item>
        <el-form-item v-if="!isEditing" label="初始密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            maxlength="64"
            placeholder="6-64 位"
          />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" maxlength="128" placeholder="选填" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="32" placeholder="选填" />
        </el-form-item>
        <el-form-item label="角色" prop="roleIds">
          <el-select
            v-model="form.roleIds"
            multiple
            placeholder="请选择角色"
            style="width: 100%"
          >
            <el-option
              v-for="role in roles"
              :key="role.id"
              :label="role.name"
              :value="role.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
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

.page__role-tag {
  margin-right: 4px;
}

.page__muted {
  color: var(--app-text-secondary);
  font-size: 12px;
}
</style>
