<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  createDictData,
  createDictType,
  listDictData,
  listDictTypes,
  removeDictData,
  removeDictType,
  updateDictData,
  updateDictType,
} from '@/api/dict'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import { pickPageRecords, toElTagType } from '@/utils/system'
import type {
  DictDataPayload,
  DictDataVO,
  DictTypePayload,
  DictTypeQuery,
  DictTypeVO,
} from '@/types/api'

/**
 * 字典管理（P0 五期）：
 * - 左侧：字典类型列表（分页 + 新建 / 编辑 / 删除）；
 * - 右侧：选中类型的字典数据（不分页，支持新建 / 编辑 / 删除）；
 * - tagType 通过 el-tag 上色展示（空值视为默认 primary）。
 */

const userStore = useUserStore()
const canAdd = computed(() => hasPerm(userStore.permissions, 'system:dict:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'system:dict:edit'))
const canRemove = computed(() => hasPerm(userStore.permissions, 'system:dict:remove'))

/** 字典类型编码：只允许字母、数字、下划线 */
const DICT_TYPE_PATTERN = /^[A-Za-z0-9_]+$/

/* --------------------------- 字典类型列表 --------------------------- */
const typeLoading = ref(false)
const typeList = ref<DictTypeVO[]>([])
const typeTotal = ref(0)
const typeQuery = reactive<DictTypeQuery>({
  pageNum: 1,
  pageSize: 10,
  dictName: '',
  dictType: '',
})

const selectedType = ref<DictTypeVO | null>(null)

async function loadTypes(): Promise<void> {
  typeLoading.value = true
  try {
    const params: DictTypeQuery = {
      pageNum: typeQuery.pageNum,
      pageSize: typeQuery.pageSize,
    }
    if (typeQuery.dictName?.trim()) params.dictName = typeQuery.dictName.trim()
    if (typeQuery.dictType?.trim()) params.dictType = typeQuery.dictType.trim()
    const page = await listDictTypes(params)
    typeList.value = pickPageRecords<DictTypeVO>(page)
    typeTotal.value = page?.total ?? 0
    // 当前选中类型被删除 / 翻页后不在列表中时，自动选中第一条
    const current = selectedType.value
    const matched = current
      ? typeList.value.find((item) => item.dictType === current.dictType)
      : undefined
    if (matched) {
      selectedType.value = matched
    } else {
      selectedType.value = typeList.value[0] ?? null
      void loadData()
    }
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    typeLoading.value = false
  }
}

function searchTypes(): void {
  typeQuery.pageNum = 1
  void loadTypes()
}

function resetTypes(): void {
  typeQuery.dictName = ''
  typeQuery.dictType = ''
  typeQuery.pageNum = 1
  void loadTypes()
}

function selectType(raw: unknown): void {
  const row = raw as DictTypeVO
  if (selectedType.value?.dictType === row.dictType) return
  selectedType.value = row
  void loadData()
}

/* --------------------------- 字典类型表单 --------------------------- */
const typeDialogVisible = ref(false)
const typeSubmitting = ref(false)
const typeFormRef = ref<FormInstance>()
const editingTypeId = ref<number | null>(null)
const typeForm = reactive<DictTypePayload>({
  dictName: '',
  dictType: '',
  status: 1,
  remark: '',
})

const typeRules: FormRules<DictTypePayload> = {
  dictName: [
    { required: true, message: '请输入字典名称', trigger: 'blur' },
    { max: 100, message: '字典名称最多 100 个字符', trigger: 'blur' },
  ],
  dictType: [
    { required: true, message: '请输入字典类型编码', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        const text = typeof value === 'string' ? value.trim() : ''
        if (!text) {
          callback(new Error('请输入字典类型编码'))
          return
        }
        if (!DICT_TYPE_PATTERN.test(text)) {
          callback(new Error('字典类型只能包含字母、数字与下划线'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  remark: [{ max: 255, message: '备注最多 255 个字符', trigger: 'blur' }],
}

function openTypeCreate(): void {
  editingTypeId.value = null
  typeForm.dictName = ''
  typeForm.dictType = ''
  typeForm.status = 1
  typeForm.remark = ''
  typeDialogVisible.value = true
  typeFormRef.value?.clearValidate()
}

function openTypeEdit(raw: unknown): void {
  const row = raw as DictTypeVO
  editingTypeId.value = row.id
  typeForm.dictName = row.dictName
  typeForm.dictType = row.dictType
  typeForm.status = row.status
  typeForm.remark = row.remark ?? ''
  typeDialogVisible.value = true
  typeFormRef.value?.clearValidate()
}

async function submitType(): Promise<void> {
  if (!typeFormRef.value) return
  const valid = await typeFormRef.value.validate().catch(() => false)
  if (!valid) return
  typeSubmitting.value = true
  try {
    if (editingTypeId.value === null) {
      await createDictType({
        dictName: typeForm.dictName.trim(),
        dictType: typeForm.dictType.trim(),
        status: typeForm.status,
        remark: (typeForm.remark ?? '').trim(),
      })
      ElMessage.success('字典类型已创建')
    } else {
      await updateDictType(editingTypeId.value, {
        dictName: typeForm.dictName.trim(),
        dictType: typeForm.dictType.trim(),
        status: typeForm.status,
        remark: (typeForm.remark ?? '').trim(),
      })
      ElMessage.success('字典类型已更新')
    }
    typeDialogVisible.value = false
    await loadTypes()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    typeSubmitting.value = false
  }
}

async function removeType(raw: unknown): Promise<void> {
  const row = raw as DictTypeVO
  try {
    await ElMessageBox.confirm(
      `删除字典类型「${row.dictName}」后，其下所有字典数据将一并删除，确认删除？`,
      '删除字典类型',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await removeDictType(row.id)
    ElMessage.success('字典类型已删除')
    if (selectedType.value?.id === row.id) {
      selectedType.value = null
    }
    await loadTypes()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

/* --------------------------- 字典数据列表 --------------------------- */
const dataLoading = ref(false)
const dataList = ref<DictDataVO[]>([])

async function loadData(): Promise<void> {
  const current = selectedType.value
  if (!current) {
    dataList.value = []
    return
  }
  dataLoading.value = true
  try {
    dataList.value = await listDictData(current.dictType)
  } catch {
    dataList.value = []
  } finally {
    dataLoading.value = false
  }
}

/* --------------------------- 字典数据表单 --------------------------- */
const dataDialogVisible = ref(false)
const dataSubmitting = ref(false)
const dataFormRef = ref<FormInstance>()
const editingDataId = ref<number | null>(null)
const dataForm = reactive<DictDataPayload>({
  dictType: '',
  dictLabel: '',
  dictValue: '',
  dictSort: 0,
  tagType: '',
  status: 1,
  remark: '',
})

const dataRules: FormRules<DictDataPayload> = {
  dictLabel: [
    { required: true, message: '请输入字典标签', trigger: 'blur' },
    { max: 100, message: '字典标签最多 100 个字符', trigger: 'blur' },
  ],
  dictValue: [
    { required: true, message: '请输入字典键值', trigger: 'blur' },
    { max: 100, message: '字典键值最多 100 个字符', trigger: 'blur' },
  ],
  dictSort: [{ required: true, message: '请输入排序号', trigger: 'change' }],
  remark: [{ max: 255, message: '备注最多 255 个字符', trigger: 'blur' }],
}

function openDataCreate(): void {
  const current = selectedType.value
  if (!current) {
    ElMessage.warning('请先在左侧选择字典类型')
    return
  }
  editingDataId.value = null
  dataForm.dictType = current.dictType
  dataForm.dictLabel = ''
  dataForm.dictValue = ''
  dataForm.dictSort = dataList.value.length + 1
  dataForm.tagType = ''
  dataForm.status = 1
  dataForm.remark = ''
  dataDialogVisible.value = true
  dataFormRef.value?.clearValidate()
}

function openDataEdit(raw: unknown): void {
  const row = raw as DictDataVO
  editingDataId.value = row.id
  dataForm.dictType = row.dictType
  dataForm.dictLabel = row.dictLabel
  dataForm.dictValue = row.dictValue
  dataForm.dictSort = row.dictSort
  dataForm.tagType = row.tagType
  dataForm.status = row.status
  dataForm.remark = row.remark ?? ''
  dataDialogVisible.value = true
  dataFormRef.value?.clearValidate()
}

async function submitData(): Promise<void> {
  if (!dataFormRef.value) return
  const valid = await dataFormRef.value.validate().catch(() => false)
  if (!valid) return
  const payload: DictDataPayload = {
    ...dataForm,
    dictLabel: dataForm.dictLabel.trim(),
    dictValue: dataForm.dictValue.trim(),
    remark: dataForm.remark?.trim() ?? '',
  }
  dataSubmitting.value = true
  try {
    if (editingDataId.value === null) {
      await createDictData(payload)
      ElMessage.success('字典数据已创建')
    } else {
      await updateDictData(editingDataId.value, payload)
      ElMessage.success('字典数据已更新')
    }
    dataDialogVisible.value = false
    await loadData()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    dataSubmitting.value = false
  }
}

async function removeData(raw: unknown): Promise<void> {
  const row = raw as DictDataVO
  try {
    await ElMessageBox.confirm(
      `确认删除字典数据「${row.dictLabel}」？`,
      '删除字典数据',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await removeDictData(row.id)
    ElMessage.success('字典数据已删除')
    await loadData()
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

onMounted(() => {
  void loadTypes()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="page__header-card">
      <div class="page__header">
        <div>
          <h2 class="page__title">字典管理</h2>
          <p class="page__subtitle">维护系统字典类型与字典数据，标签颜色通过 tagType 控制。</p>
        </div>
      </div>
    </el-card>

    <div class="dict-layout">
      <!-- 左侧：字典类型 -->
      <el-card shadow="never" class="page__table-card dict-layout__type">
        <div class="page__toolbar">
          <el-input
            v-model="typeQuery.dictName"
            placeholder="字典名称"
            clearable
            class="page__input"
            @keyup.enter="searchTypes"
          />
          <el-input
            v-model="typeQuery.dictType"
            placeholder="字典类型"
            clearable
            class="page__input"
            @keyup.enter="searchTypes"
          />
          <el-button type="primary" :icon="Search" @click="searchTypes">查询</el-button>
          <el-button :icon="Refresh" @click="resetTypes">重置</el-button>
          <el-button v-if="canAdd" type="primary" :icon="Plus" @click="openTypeCreate">
            新建类型
          </el-button>
        </div>

        <el-table
          v-loading="typeLoading"
          :data="typeList"
          border
          stripe
          highlight-current-row
          :current-row-key="selectedType?.id"
          row-key="id"
          class="dict-layout__type-table"
          @row-click="selectType"
        >
          <el-table-column prop="dictName" label="字典名称" min-width="140" show-overflow-tooltip />
          <el-table-column prop="dictType" label="字典类型" min-width="150" show-overflow-tooltip />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'" disable-transitions>
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button v-if="canEdit" link type="primary" :icon="Edit" @click.stop="openTypeEdit(row)">
                编辑
              </el-button>
              <el-button v-if="canRemove" link type="danger" :icon="Delete" @click.stop="removeType(row)">
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="暂无字典类型" />
          </template>
        </el-table>

        <div class="page__pagination">
          <el-pagination
            v-model:current-page="typeQuery.pageNum"
            v-model:page-size="typeQuery.pageSize"
            :total="typeTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @size-change="searchTypes"
            @current-change="loadTypes"
          />
        </div>
      </el-card>

      <!-- 右侧：字典数据 -->
      <el-card shadow="never" class="page__table-card dict-layout__data">
        <div class="page__toolbar">
          <div class="dict-layout__data-title">
            <span>字典数据</span>
            <el-tag v-if="selectedType" type="info" disable-transitions>
              {{ selectedType.dictName }} / {{ selectedType.dictType }}
            </el-tag>
            <span v-else class="dict-layout__hint">请先在左侧选择字典类型</span>
          </div>
          <el-button
            v-if="canAdd"
            type="primary"
            :icon="Plus"
            :disabled="!selectedType"
            @click="openDataCreate"
          >
            新建数据
          </el-button>
        </div>

        <el-table v-loading="dataLoading" :data="dataList" border stripe>
          <el-table-column prop="dictLabel" label="字典标签" min-width="110" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tag :type="toElTagType(row.tagType)" disable-transitions>
                {{ row.dictLabel }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="dictValue" label="字典键值" min-width="90" show-overflow-tooltip />
          <el-table-column prop="dictSort" label="排序" width="60" />
          <el-table-column label="状态" width="70">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'" disable-transitions>
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button v-if="canEdit" link type="primary" :icon="Edit" @click="openDataEdit(row)">
                编辑
              </el-button>
              <el-button v-if="canRemove" link type="danger" :icon="Delete" @click="removeData(row)">
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="selectedType ? '该字典类型暂无数据' : '请先在左侧选择字典类型'" />
          </template>
        </el-table>
      </el-card>
    </div>

    <!-- 字典类型弹窗 -->
    <el-dialog
      v-model="typeDialogVisible"
      :title="editingTypeId === null ? '新建字典类型' : '编辑字典类型'"
      width="520px"
      destroy-on-close
    >
      <el-form ref="typeFormRef" :model="typeForm" :rules="typeRules" label-width="100px">
        <el-form-item label="字典名称" prop="dictName">
          <el-input v-model="typeForm.dictName" placeholder="例如：用户性别" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="字典类型" prop="dictType">
          <el-input
            v-model="typeForm.dictType"
            placeholder="例如：sys_user_gender"
            maxlength="100"
            :disabled="editingTypeId !== null"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-switch v-model="typeForm.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="typeForm.remark" type="textarea" :rows="3" maxlength="255" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="typeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="typeSubmitting" @click="submitType">保存</el-button>
      </template>
    </el-dialog>

    <!-- 字典数据弹窗 -->
    <el-dialog
      v-model="dataDialogVisible"
      :title="editingDataId === null ? '新建字典数据' : '编辑字典数据'"
      width="520px"
      destroy-on-close
    >
      <el-form ref="dataFormRef" :model="dataForm" :rules="dataRules" label-width="100px">
        <el-form-item label="字典类型">
          <el-input :model-value="dataForm.dictType" disabled />
        </el-form-item>
        <el-form-item label="字典标签" prop="dictLabel">
          <el-input v-model="dataForm.dictLabel" placeholder="展示文本" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="字典键值" prop="dictValue">
          <el-input v-model="dataForm.dictValue" placeholder="提交值" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="排序" prop="dictSort">
          <el-input-number v-model="dataForm.dictSort" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="标签类型" prop="tagType">
          <el-select v-model="dataForm.tagType" placeholder="默认">
            <el-option label="默认" value="" />
            <el-option label="success" value="success" />
            <el-option label="info" value="info" />
            <el-option label="warning" value="warning" />
            <el-option label="danger" value="danger" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-switch v-model="dataForm.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="dataForm.remark" type="textarea" :rows="3" maxlength="255" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dataDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="dataSubmitting" @click="submitData">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.dict-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
  margin-top: 16px;
}

.dict-layout__type-table {
  cursor: pointer;
}

.dict-layout__data-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.dict-layout__hint {
  font-weight: 400;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
