import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  changePassword as changePasswordApi,
  login as loginApi,
  me as meApi,
  type ChangePasswordPayload,
  type LoginPayload,
} from '@/api/auth'
import type { UserInfo } from '@/types/api'
import { getToken, removeToken, setToken } from '@/utils/auth'
import { hasPerm } from '@/utils/permissions'

/** 用户状态：token / 用户信息 / 权限 / 登录登出 */
export const useUserStore = defineStore('user', () => {
  const token = ref<string>(getToken() ?? '')
  const userInfo = ref<UserInfo | null>(null)

  const isLoggedIn = computed(() => Boolean(token.value))
  // 顶栏展示名：优先昵称，其次用户名
  const displayName = computed(
    () => userInfo.value?.nickname || userInfo.value?.username || '未登录',
  )
  /** 权限码集合（菜单与按钮级权限判断依据） */
  const permissions = computed<string[]>(() => userInfo.value?.permissions ?? [])
  /** 角色编码集合，如 ["ADMIN"] */
  const roles = computed<string[]>(() => userInfo.value?.roles ?? [])
  const isAdmin = computed(() => roles.value.includes('ADMIN'))

  /** 是否拥有指定权限码 */
  function can(perm: string): boolean {
    return hasPerm(permissions.value, perm)
  }

  /** 登录：成功后持久化 token 并缓存用户信息 */
  async function login(payload: LoginPayload): Promise<UserInfo> {
    const result = await loginApi(payload)
    token.value = result.token
    userInfo.value = result.userInfo
    setToken(result.token)
    return result.userInfo
  }

  /** 拉取当前用户信息（刷新页面后恢复用户态，登录后首次进入也走这里） */
  async function fetchMe(): Promise<UserInfo> {
    const info = await meApi()
    userInfo.value = info
    return info
  }

  /** 修改当前用户密码（成功后应由调用方引导重新登录） */
  async function changePassword(payload: ChangePasswordPayload): Promise<void> {
    await changePasswordApi(payload)
  }

  /** 退出登录：清空内存与本地存储 */
  function logout(): void {
    token.value = ''
    userInfo.value = null
    removeToken()
  }

  return {
    token,
    userInfo,
    isLoggedIn,
    displayName,
    permissions,
    roles,
    isAdmin,
    can,
    login,
    fetchMe,
    changePassword,
    logout,
  }
})
