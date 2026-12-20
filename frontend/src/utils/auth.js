import { reactive } from 'vue'

export const authState = reactive({
  user: null,
  systemEnabled: true
})

let pollTimer = null

export function hasPermission(permission) {
  return Boolean(authState.user?.permissions?.includes(permission))
}

export function isAdmin() {
  return authState.user?.role === 'admin'
}

export function setAuthUser(user, systemEnabled = true) {
  authState.user = user
  authState.systemEnabled = systemEnabled !== false
  startAuthPolling()
}

export function clearAuth() {
  authState.user = null
  stopAuthPolling()
}

export async function refreshAuth() {
  try {
    const response = await fetch('/api/auth/me')
    if (response.ok) {
      const data = await response.json()
      setAuthUser(data.user, data.systemEnabled)
      return { ok: true }
    }
    const data = await response.json().catch(() => ({}))
    if (response.status === 401 || data.error === 'ACCOUNT_DISABLED') {
      authState.user = null
      stopAuthPolling()
      return {
        ok: false,
        status: response.status,
        code: data.error || 'SESSION_INVALID',
        message: data.message || '登录状态已失效，请重新登录'
      }
    }
    return {
      ok: false,
      status: response.status,
      code: data.error || 'AUTH_UNAVAILABLE',
      message: data.message || '登录状态校验暂不可用，请稍后重试'
    }
  } catch {
    return {
      ok: false,
      status: 0,
      code: 'NETWORK_ERROR',
      message: '暂时无法连接服务，请稍后重试'
    }
  }
}

async function pollAuth() {
  if (!authState.user) {
    return
  }
  const result = await refreshAuth()
  if (!result.ok && (result.status === 401 || result.code === 'ACCOUNT_DISABLED')) {
    window.dispatchEvent(new CustomEvent('atom-auth-expired', {
      detail: { code: result.code, message: result.message }
    }))
  }
}

export function startAuthPolling() {
  if (pollTimer) {
    return
  }
  // 每 1 分钟检查一次登录状态，停用/撤销后自动回到登录页
  pollTimer = window.setInterval(pollAuth, 60_000)
}

export function stopAuthPolling() {
  if (pollTimer) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
}
