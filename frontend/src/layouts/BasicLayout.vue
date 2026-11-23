<script setup lang="ts">
import { computed, markRaw, onMounted, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Collection,
  DataBoard,
  EditPen,
  Files,
  Shop,
  User,
} from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'

interface MenuItem {
  path: string
  title: string
  icon: Component
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

// 侧边菜单配置（与 router/index.ts 中的子路由一一对应）
const menus: MenuItem[] = [
  { path: '/workbench', title: '工作台', icon: markRaw(DataBoard) },
  { path: '/datasource', title: '数据源', icon: markRaw(Collection) },
  { path: '/dataset', title: '数据集', icon: markRaw(Files) },
  { path: '/designer', title: '页面设计', icon: markRaw(EditPen) },
  { path: '/template', title: '模板市场', icon: markRaw(Shop) },
  { path: '/system/user', title: '系统用户', icon: markRaw(User) },
]

const activeMenu = computed(() => route.path)
const pageTitle = computed(() => route.meta.title ?? '')
const username = computed(() => userStore.displayName)

async function handleCommand(command: string): Promise<void> {
  if (command === 'logout') {
    userStore.logout()
    ElMessage.success('已退出登录')
    await router.push('/login')
  }
}

onMounted(() => {
  // 刷新页面后用户信息仅存在内存中，需要重新拉取
  if (!userStore.userInfo) {
    userStore.fetchMe().catch(() => {
      // 拉取失败（如 token 失效）由 request 拦截器统一处理，此处不阻塞页面
    })
  }
})
</script>

<template>
  <el-container class="basic-layout">
    <el-aside class="basic-layout__aside">
      <div class="basic-layout__logo">低代码平台</div>
      <el-menu
        :default-active="activeMenu"
        class="basic-layout__menu"
        router
      >
        <el-menu-item v-for="item in menus" :key="item.path" :index="item.path">
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.title }}</span>
        </el-menu-item>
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
            <el-icon class="basic-layout__arrow"><arrow-down /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="basic-layout__main">
        <router-view />
      </el-main>
    </el-container>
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
