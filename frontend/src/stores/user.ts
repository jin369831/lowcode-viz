import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  getMe,
  login as loginApi,
  type LoginPayload,
  type UserInfo,
} from '@/api/auth'
import { getToken, removeToken, setToken } from '@/utils/auth'

/** 用户状态：token / 用户信息 / 登录登出 */
export const useUserStore = defineStore('user', () => {
  const token = ref<string>(getToken() ?? '')
  const userInfo = ref<UserInfo | null>(null)

  const isLoggedIn = computed(() => Boolean(token.value))
  // 顶栏展示名：优先昵称，其次用户名
  const displayName = computed(
    () => userInfo.value?.nickname || userInfo.value?.username || '未登录',
  )

  /** 登录：成功后持久化 token 并缓存用户信息 */
  async function login(payload: LoginPayload): Promise<UserInfo> {
    const result = await loginApi(payload)
    token.value = result.token
    userInfo.value = result.userInfo
    setToken(result.token)
    return result.userInfo
  }

  /** 拉取当前用户信息（刷新页面后恢复用户态） */
  async function fetchMe(): Promise<UserInfo> {
    const info = await getMe()
    userInfo.value = info
    return info
  }

  /** 退出登录：清空内存与本地存储 */
  function logout(): void {
    token.value = ''
    userInfo.value = null
    removeToken()
  }

  return { token, userInfo, isLoggedIn, displayName, login, fetchMe, logout }
})
