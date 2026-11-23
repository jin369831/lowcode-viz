<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { createConfig, listConfigs, removeConfig, updateConfig } from '@/api/config'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import { pickPageRecords } from '@/utils/system'
import type { ConfigPayload, ConfigQuery, ConfigVO } from '@/types/api'

/**
 * 参数配置（P0 五期）：
 * - 列表：按参数名称 / 参数键名筛选，分页展示；
 * - 新建 / 编辑弹窗：参数键名唯一（重复由后端返回 400）；
 * - 删除前二次确认。
 */

const userStore = useUserStore()
const canAdd = computed(() => hasPerm(userStore.permissions, 'system:config:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'system:config:edit'))
const canRemove = computed(() => hasPerm(userStore.permissions, 'system:config:remove'))

const configTypeOptions = [
  { label: '系统内置', value: 'SYSTEM' },
  { label: '业务配置', value: 'BIZ' },
]

/* ------------------------------- 列表 ------------------------------- */
const loading = ref(false)
const list = ref<ConfigVO[]>([])
const total = ref(0)
const query = reactive<ConfigQuery>({
  pageNum: 1,
  pageSize: 10,
  configName: '',
  configKey: '',
})

async function load(): Promise<void> {
  loading.value = true
  try {
    const params: ConfigQuery = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    }
    if (query.configName?.trim()) params.configName = query.configName.trim()
    if (query.configKey?.trim()) params.configKey = query.configKey.trim()
    const page = await listConfigs(params)
    list.value = pickPageRecords<ConfigVO>(page)
    total.value = page?.total ?? 0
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
  query.configName = ''
  query.configKey = ''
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

const form = reactive<ConfigPayload>({
  configName: '',
  configKey: '',
  configValue: '',
  configType: 'SYSTEM',
  remark: '',
})

const rules: FormRules<ConfigPayload> = {
  configName: [
    { required: true, message: '请输入参数名称', trigger: 'blur' },
    { max: 100, message: '参数名称最多 100 个字符', trigger: 'blur' },
  ],
  configKey: [
    { required: true, message: '请输入参数键名', trigger: 'blur' },
    { max: 100, message: '参数键名最多 100 个字符', trigger: 'blur' },
  ],
  configValue: [
    { required: true, message: '请输入参数键值', trigger: 'blur' },
    { max: 500, message: '参数键值最多 500 个字符', trigger: 'blur' },
  ],
  configType: [{ required: true, message: '请选择参数类型', trigger: 'change' }],
  remark: [{ max: 255, message: '备注最多 255 个字符', trigger: 'blur' }],
}

function openCreate(): void {
  editingId.value = null
  form.configName = ''
  form.configKey = ''
  form.configValue = ''
  form.configType = 'SYSTEM'
  form.remark = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(raw: unknown): void {
  const row = raw as ConfigVO
  editingId.value = row.id
  form.configName = row.configName
  form.configKey = row.configKey
  form.configValue = row.configValue
  form.configType = row.configType
  form.remark = row.remark ?? ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  const payload: ConfigPayload = {
    configName: form.configName.trim(),
    configKey: form.configKey.trim(),
    configValue: form.configValue.trim(),
    configType: form.configType,
    remark: form.remark?.trim() ?? '',
  }
  submitting.value = true
  try {
    if (editingId.value === null) {
      await createConfig(payload)
      ElMessage.success('参数已创建')
    } else {
      await updateConfig(editingId.value, payload)
      ElMessage.success('参数已更新')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    submitting.value = false
  }
}

async function handleRemove(raw: unknown): Promise<void> {
  const row = raw as ConfigVO
  try {
    await ElMessageBox.confirm(`确认删除参数「${row.configName}」？`, '删除参数', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await removeConfig(row.id)
    ElMessage.success('参数已删除')
    if (list.value.length === 1 && query.pageNum > 1) {
      query.pageNum -= 1
    }
    await load()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

function configTypeLabel(configType: string | null | undefined): string {
  return configTypeOptions.find((item) => item.value === configType)?.label ?? '-'
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="page__header-card">
      <div class="page__header">
        <div>
          <h2 class="page__title">参数配置</h2>
          <p class="page__subtitle">维护系统运行参数，参数键名全局唯一。</p>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="page__table-card">
      <div class="page__toolbar">
        <el-input
          v-model="query.configName"
          placeholder="参数名称"
          clearable
          class="page__input"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.configKey"
          placeholder="参数键名"
          clearable
          class="page__input"
          @keyup.enter="handleSearch"
        />
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        <el-button v-if="canAdd" type="primary" :icon="Plus" @click="openCreate">新建参数</el-button>
      </div>

      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column prop="configName" label="参数名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="configKey" label="参数键名" min-width="200" show-overflow-tooltip />
        <el-table-column prop="configValue" label="参数键值" min-width="200" show-overflow-tooltip />
        <el-table-column label="参数类型" width="110">
          <template #default="{ row }">
            <el-tag :type="row.configType === 'SYSTEM' ? 'warning' : 'info'" disable-transitions>
              {{ configTypeLabel(row.configType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canEdit" link type="primary" :icon="Edit" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button v-if="canRemove" link type="danger" :icon="Delete" @click="handleRemove(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无参数配置" />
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
      :title="editingId === null ? '新建参数' : '编辑参数'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="参数名称" prop="configName">
          <el-input v-model="form.configName" placeholder="例如：系统名称" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="参数键名" prop="configKey">
          <el-input
            v-model="form.configKey"
            placeholder="例如：system.name"
            maxlength="100"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="参数键值" prop="configValue">
          <el-input
            v-model="form.configValue"
            type="textarea"
            :rows="2"
            placeholder="例如：低代码可视化平台"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="参数类型" prop="configType">
          <el-select v-model="form.configType" class="config-form__select">
            <el-option
              v-for="item in configTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="255" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.config-form__select {
  width: 100%;
}
</style>
