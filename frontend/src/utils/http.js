import axios from 'axios'

export function getCookie(name) {
  const prefix = `${name}=`
  for (const part of document.cookie.split(';')) {
    const item = part.trim()
    if (item.startsWith(prefix)) {
      return decodeURIComponent(item.slice(prefix.length))
    }
  }
  return ''
}

/**
 * 为所有同源 /api 写请求自动附加 CSRF 双提交请求头。
 * 后端要求 X-CSRF-Token 与 atom_csrf Cookie 一致（登录接口除外）。
 */
export function installCsrf() {
  if (typeof window === 'undefined' || window.__atomCsrfInstalled) {
    return
  }
  window.__atomCsrfInstalled = true

  const nativeFetch = window.fetch.bind(window)
  window.fetch = (input, init = {}) => {
    const url = typeof input === 'string' ? input : input?.url
    const inputMethod = typeof Request !== 'undefined' && input instanceof Request ? input.method : 'GET'
    const method = String(init.method || inputMethod || 'GET').toUpperCase()
    if (typeof url === 'string' && url.startsWith('/api/') && !['GET', 'HEAD', 'OPTIONS'].includes(method)) {
      const token = getCookie('atom_csrf')
      const headers = new Headers(init.headers || (
        typeof Request !== 'undefined' && input instanceof Request ? input.headers : undefined
      ))
      if (token) {
        headers.set('X-CSRF-Token', token)
      }
      init = { ...init, headers }
    }
    return nativeFetch(input, init)
  }

  axios.interceptors.request.use(config => {
    const method = String(config.method || 'get').toLowerCase()
    if (typeof config.url === 'string' && config.url.startsWith('/api/') && method !== 'get') {
      const token = getCookie('atom_csrf')
      if (token) {
        config.headers['X-CSRF-Token'] = token
      }
    }
    return config
  })
}
