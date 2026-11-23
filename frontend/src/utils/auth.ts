/** 本地存储中 token 的键名 */
const TOKEN_KEY = 'lowcode_token'

/** 读取 token */
export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

/** 写入 token */
export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

/** 清除 token */
export function removeToken(): void {
  localStorage.removeItem(TOKEN_KEY)
}
