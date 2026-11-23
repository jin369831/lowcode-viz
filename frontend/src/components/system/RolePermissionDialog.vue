<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, type TreeInstance, type TreeOptionProps, type TreeNodeData } from 'element-plus'
import { menuTree, roleMenuIds, updateRoleMenus } from '@/api/menu'
import { collectMenuIdsFromTree, menuNodeLabel, mergeMenuIds } from '@/utils/system'
import type { MenuNodeVO, RoleVO } from '@/types/api'

/**
 * 角色分配权限弹窗（P0 五期）：
 * - el-tree show-checkbox、node-key=id，加载后默认展开全部；
 * - 回显时只勾选叶子节点，父节点由 el-tree 自动半选，避免把整棵子树误勾选；
 * - 保存时合并 getCheckedKeys 与 getHalfCheckedKeys，后端再自动补齐父菜单。
 */

const props = defineProps<{
  modelValue: boolean
  role: RoleVO | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'saved'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const loading = ref(false)
const submitting = ref(false)
const treeRef = ref<TreeInstance>()
const menus = ref<MenuNodeVO[]>([])
const keyword = ref('')

const title = computed(() =>
  props.role ? `分配权限 · ${props.role.name}` : '分配权限',
)

const treeProps: TreeOptionProps = {
  label: (data: TreeNodeData) => menuNodeLabel(data as MenuNodeVO),
  children: 'children',
}

/** 递归收集树中所有节点 id */
function flattenIds(nodes: MenuNodeVO[], result: number[] = []): number[] {
  nodes.forEach((node) => {
    result.push(node.id)
    if (node.children?.length) flattenIds(node.children, result)
  })
  return result
}

/** 仅保留叶子节点 id，父节点交给 el-tree 自动半选 */
function leafIdsOfAuthorized(nodes: MenuNodeVO[], authorized: number[]): number[] {
  const all = new Set(flattenIds(nodes))
  const keep = authorized.filter((id) => all.has(id))
  const selected: number[] = []
  const walk = (node: MenuNodeVO, ancestorsAuthorized: boolean): void => {
    const selfAuthorized = keep.includes(node.id)
    if (!node.children?.length) {
      // 叶子节点：自身被授权，或祖先被授权但后代无授权时，勾选以保留权限
      if (selfAuthorized) selected.push(node.id)
      return
    }
    const childAuthorized = node.children.some((child) => isAuthorizedSubtree(child))
    node.children.forEach((child) => walk(child, ancestorsAuthorized || selfAuthorized))
    if (selfAuthorized && !childAuthorized) {
      // 父节点被授权但子树均未授权：勾选父节点（子节点将随父节点一起被勾选）
      selected.push(node.id)
    }
  }
  const isAuthorizedSubtree = (node: MenuNodeVO): boolean => {
    if (keep.includes(node.id)) return true
    return (node.children ?? []).some((child) => isAuthorizedSubtree(child))
  }
  nodes.forEach((node) => walk(node, false))
  return selected
}

async function load(): Promise<void> {
  const role = props.role
  if (!role) return
  loading.value = true
  try {
    const [tree, ids] = await Promise.all([menuTree(), roleMenuIds(role.id)])
    menus.value = tree
    // 设置勾选前等待树渲染完成
    await Promise.resolve()
    treeRef.value?.setCheckedKeys(leafIdsOfAuthorized(tree, ids))
  } catch {
    menus.value = []
  } finally {
    loading.value = false
  }
}

function filterNode(value: string, raw: TreeNodeData): boolean {
  const data = raw as MenuNodeVO
  const text = value.trim().toLowerCase()
  if (!text) return true
  if (menuNodeLabel(data).toLowerCase().includes(text)) return true
  return (data.path ?? '').toLowerCase().includes(text)
}

function handleFilter(): void {
  treeRef.value?.filter(keyword.value)
}

async function handleSubmit(): Promise<void> {
  const role = props.role
  if (!role || submitting.value) return
  // 完全选中 + 半选父节点合并去重，后端会再次补齐祖先
  const checked = (treeRef.value?.getCheckedKeys(false) ?? []) as number[]
  const half = (treeRef.value?.getHalfCheckedKeys() ?? []) as number[]
  const menuIds = mergeMenuIds(checked, half)
  // 兜底：确保树中所有被勾选节点的祖先都在提交列表中
  const complete = collectMenuIdsFromTree(menus.value, menuIds)
  submitting.value = true
  try {
    await updateRoleMenus(role.id, complete)
    ElMessage.success('权限分配成功')
    visible.value = false
    emit('saved')
  } catch {
    // 错误提示由 request 拦截器统一处理（如内置管理员角色不可修改）
  } finally {
    submitting.value = false
  }
}

watch(
  () => [props.modelValue, props.role?.id] as const,
  ([open]) => {
    if (!open) return
    keyword.value = ''
    void load()
  },
  { immediate: true },
)

defineExpose({ load })
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="title"
    width="620px"
    :close-on-click-modal="false"
    destroy-on-close
  >
    <div class="perm-toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索菜单名称 / 权限码 / 路径"
        clearable
        class="perm-toolbar__search"
        @input="handleFilter"
      />
      <span class="perm-toolbar__hint">
        勾选父节点会同时授予其下所有菜单；保存后角色立即生效。
      </span>
    </div>

    <div v-loading="loading" class="perm-tree">
      <el-tree
        ref="treeRef"
        :data="menus"
        :props="treeProps"
        node-key="id"
        show-checkbox
        default-expand-all
        :filter-node-method="filterNode"
        :expand-on-click-node="false"
        empty-text="暂无可分配的菜单"
      />
    </div>

    <template #footer>
      <el-button @click="visible = false">取 消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保 存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.perm-toolbar {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.perm-toolbar__search {
  max-width: 320px;
}

.perm-toolbar__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.perm-tree {
  max-height: 420px;
  overflow: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 8px;
}
</style>
