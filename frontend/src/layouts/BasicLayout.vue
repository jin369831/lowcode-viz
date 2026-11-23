<script setup lang="ts">
import { computed, ref, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowDown,
  Collection,
  DataBoard,
  EditPen,
  Files,
  Setting,
  Shop,
} from '@element-plus/icons-vue'
import { menuConfig } from '@/config/menu'
import { filterMenus } from '@/utils/permissions'
import { useUserStore } from '@/stores/user'
import ChangePasswordDialog from '@/components/ChangePasswordDialog.vue'

/** 菜单图标名 → 组件映射（菜单配置保持纯数据，便于单测） */
const iconMap: Record<string, Component> = {
  DataBoard,
  Collection,
  Files,
  EditPen,
  Shop,
  Setting,
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 按当前用户权限过滤后的侧边菜单 */
const menus = computed(() => filterMenus(menuConfig, userStore.permissions))
const activeMenu = computed(() => route.path)
const pageTitle = computed(() => route.meta.title ?? '')
const username = computed(() => userStore.displayName)

const passwordDialogVisible = ref(false)

function resolveIcon(name?: string): Component | undefined {
  return name ? iconMap[name] : undefined
}

async function handleCommand(command: string): Promise<void> {
  if (command === 'password') {
    passwordDialogVisible.value = true
    return
  }
  if (command === 'logout') {
    userStore.logout()
    ElMessage.success('已退出登录')
    await router.push('/login')
  }
}

/** 修改密码成功后清登录态，强制使用新密码重新登录 */
async function handlePasswordChanged(): Promise<void> {
  userStore.logout()
  await router.push('/login')
}
</script>

<template>
  <el-container class="basic-layout">
    <el-aside class="basic-layout__aside">
      <div class="basic-layout__logo">低代码平台</div>
      <el-menu :default-active="activeMenu" class="basic-layout__menu" router>
        <template v-for="item in menus" :key="item.path">
          <el-sub-menu
            v-if="item.children && item.children.length > 0"
            :index="item.path"
          >
            <template #title>
              <el-icon v-if="item.icon">
                <component :is="resolveIcon(item.icon)" />
              </el-icon>
              <span>{{ item.title }}</span>
            </template>
            <el-menu-item
              v-for="child in item.children"
              :key="child.path"
              :index="child.path"
            >
              <span>{{ child.title }}</span>
            </el-menu-item>
          </el-sub-menu>

          <el-menu-item v-else :index="item.path">
            <el-icon v-if="item.icon">
              <component :is="resolveIcon(item.icon)" />
            </el-icon>
            <span>{{ item.title }}</span>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container class="basic-layout__body">
      <el-header class="basic-layout__header">
        <span class="basic-layout__title">{{ pageTitle }}</span>

        <el-dropdown trigger="click" @command="handleCommand">
          <span class="basic-layout__user">
            <el-avatar :size="28" class="basic-layout__avatar">
              {{ username.slice(0, 1) }}
            </el-avatar>
            <span class="basic-layout__username">{{ username }}</span>
            <el-icon class="basic-layout__arrow"><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="password">修改密码</el-dropdown-item>
              <el-dropdown-item command="logout" divided>
                退出登录
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="basic-layout__main">
        <router-view />
      </el-main>
    </el-container>

    <ChangePasswordDialog
      v-model="passwordDialogVisible"
      @success="handlePasswordChanged"
    />
  </el-container>
</template>

<style scoped>
.basic-layout {
  height: 100%;
}

.basic-layout__aside {
  width: var(--app-aside-width);
  background-color: var(--app-aside-bg);
  border-right: 1px solid var(--app-border);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.basic-layout__logo {
  height: var(--app-header-height);
  line-height: var(--app-header-height);
  padding: 0 20px;
  font-size: 18px;
  font-weight: 600;
  color: var(--app-primary);
  border-bottom: 1px solid var(--app-border);
  white-space: nowrap;
}

.basic-layout__menu {
  flex: 1;
  border-right: none;
}

.basic-layout__body {
  min-width: 0;
}

.basic-layout__header {
  height: var(--app-header-height);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
  background-color: #ffffff;
  border-bottom: 1px solid var(--app-border);
}

.basic-layout__title {
  font-size: 16px;
  font-weight: 500;
}

.basic-layout__user {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}

.basic-layout__avatar {
  background-color: var(--app-primary);
  color: #ffffff;
  font-size: 13px;
}

.basic-layout__username {
  color: var(--app-text);
}

.basic-layout__arrow {
  color: var(--app-text-secondary);
}

.basic-layout__main {
  padding: var(--app-content-padding);
  background-color: var(--app-bg);
  overflow: auto;
}
</style>
