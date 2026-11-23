<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref<FormInstance>()
const loading = ref(false)

// 演示账号：admin / 123456
const form = reactive({
  username: 'admin',
  password: '123456',
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  // 登录只校验非空，密码策略由后端与用户创建流程保证
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

/** 登录成功后回跳：仅允许站内路径，避免开放重定向 */
function resolveRedirect(): string {
  const raw = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  if (raw.startsWith('/') && !raw.startsWith('//')) {
    return raw
  }
  return '/workbench'
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value || loading.value) {
    return
  }

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  loading.value = true
  try {
    await userStore.login({ username: form.username, password: form.password })
    ElMessage.success('登录成功')
    await router.replace(resolveRedirect())
  } catch {
    // 错误提示已由 request 拦截器统一处理，这里只负责恢复按钮状态
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <div class="login-card__header">
        <h1 class="login-card__title">低代码平台</h1>
        <p class="login-card__subtitle">可视化搭建，让页面开发更简单</p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @keyup.enter="handleSubmit"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            maxlength="64"
            placeholder="请输入用户名"
            :prefix-icon="User"
            clearable
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            maxlength="64"
            placeholder="请输入密码"
            :prefix-icon="Lock"
            show-password
          />
        </el-form-item>

        <el-form-item>
          <el-button
            type="primary"
            class="login-card__submit"
            :loading="loading"
            @click="handleSubmit"
          >
            登 录
          </el-button>
        </el-form-item>
      </el-form>

      <p class="login-card__tip">演示账号：admin / 123456</p>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  background: linear-gradient(135deg, #e8f0fe 0%, #f5f7fa 55%, #e6fffb 100%);
}

.login-card {
  width: 380px;
  border-radius: 8px;
}

.login-card__header {
  margin-bottom: 20px;
  text-align: center;
}

.login-card__title {
  font-size: 22px;
  color: var(--app-text);
}

.login-card__subtitle {
  margin-top: 8px;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.login-card__submit {
  width: 100%;
}

.login-card__tip {
  font-size: 12px;
  color: var(--app-text-secondary);
  text-align: center;
}
</style>
