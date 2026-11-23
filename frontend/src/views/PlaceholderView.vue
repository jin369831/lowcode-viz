<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

// 标题来自路由 meta.title
const title = computed(() => route.meta.title ?? '功能')
</script>

<template>
  <el-card shadow="never" class="placeholder">
    <template #header>
      <span class="placeholder__title">{{ title }}</span>
    </template>
    <el-empty :description="`${title}模块开发中，敬请期待`" />
  </el-card>
</template>

<style scoped>
.placeholder__title {
  font-weight: 500;
}
</style>
