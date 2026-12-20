<template>
  <router-view />
</template>

<script setup>
import { onBeforeUnmount, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authState, clearAuth } from './utils/auth'

const route = useRoute()
const router = useRouter()

const ACADEMIC_PATHS = new Set([
  '/academic',
  '/location-query',
  '/route-detail',
  '/route-plan',
  '/path-recover',
  '/path-complete',
  '/user-path-analysis'
])
const TOURISM_PATHS = new Set(['/travel', '/travel-city', '/travel-spot', '/travel-ai'])

function handleAuthExpired(event) {
  clearAuth()
  const code = event?.detail?.code || 'SESSION_INVALID'
  if (route.path !== '/') {
    router.replace({ path: '/', query: { reason: code } })
  }
}

// 权限刷新（每分钟轮询或登录状态更新）后，若当前受保护页面已无权限则立即离开
watch(
  () => [authState.user?.permissions?.join(','), authState.user?.role, authState.systemEnabled, route.path],
  () => {
    const user = authState.user
    if (!user) return
    const permissions = user.permissions || []
    if (authState.systemEnabled === false && user.role !== 'admin' && route.path !== '/') {
      router.replace({ path: '/', query: { closed: '1' } })
      return
    }
    if (ACADEMIC_PATHS.has(route.path) && !permissions.includes('mode:academic:access')) {
      router.replace({ path: '/travel', query: { denied: 'academic' } })
    } else if (route.path === '/admin/users' && user.role !== 'admin') {
      router.replace({ path: '/travel', query: { denied: 'admin' } })
    } else if (TOURISM_PATHS.has(route.path) && !permissions.includes('mode:tourism:access')) {
      router.replace({ path: '/', query: { reason: 'FORBIDDEN' } })
    }
  }
)

onMounted(() => window.addEventListener('atom-auth-expired', handleAuthExpired))
onBeforeUnmount(() => window.removeEventListener('atom-auth-expired', handleAuthExpired))
</script>