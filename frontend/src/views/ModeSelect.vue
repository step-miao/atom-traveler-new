<template>
  <div class="mode-page">
    <div class="account-bar">
      <span>{{ user?.role === 'admin' ? '管理员' : '用户' }}：{{ user?.username }}</span>
      <span class="account-state">{{ user?.status === 'ACTIVE' ? '账号正常' : '账号已停用' }}</span>
      <span class="academic-state">学术模式：{{ academicSummary }}</span>
      <span class="system-state" :class="{ closed: !systemEnabled }">系统{{ systemEnabled ? '开放中' : '已关闭' }}</span>
      <button v-if="canAdmin" class="admin-button" @click="goAdmin">账号管理</button>
      <button v-if="user?.role === 'admin'" class="system-toggle" :disabled="busy" @click="toggleSystem">
        {{ systemEnabled ? '关闭系统' : '开放系统' }}
      </button>
      <button class="logout-button" :disabled="busy" @click="logout">退出登录</button>
    </div>
    <h1>请选择使用模式</h1>
    <p>根据不同应用场景进入对应系统模块</p>

    <div class="mode-container">
      <div v-if="canAcademic" class="mode-card" @click="goAcademic">
        <h2>学术模式</h2>
        <p>进入出行轨迹分析，支持地点查询、路线详情、移动轨迹生成、时空轨迹重建和残缺路径补全。</p>
        <button>进入学术模式</button>
      </div>

      <div class="mode-card travel-mode-card" @click="goTravelMode">
        <h2>旅游模式</h2>
        <p>
          面向旅游出行推荐、景点路线规划、景点分析与 AI 智能旅行助手。
        </p>
        <button class="travel-mode-btn">进入旅游模式</button>
      </div>
    </div>
    <p v-if="!canAcademic" class="mode-hint">
      当前账号未开通学术模式访问权限，如需使用请联系管理员。
    </p>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { authState, clearAuth, refreshAuth } from '../utils/auth'

const router = useRouter()
const user = computed(() => authState.user)
const systemEnabled = computed(() => authState.systemEnabled)
const busy = ref(false)
const canAcademic = computed(() => Boolean(user.value?.permissions?.includes('mode:academic:access')))
const canAdmin = computed(() => user.value?.role === 'admin'
  && Boolean(user.value?.permissions?.includes('user:list')))
const academicSummary = computed(() => {
  if (!user.value) return '未登录'
  if (user.value.role === 'admin') return '管理员始终可用'
  if (user.value.academicAccess) {
    return user.value.academicAccessExpiresAt
      ? `有效至 ${formatDateTime(user.value.academicAccessExpiresAt)}`
      : '永久'
  }
  if (user.value.academicAccessExpiresAt) {
    return `已过期（${formatDateTime(user.value.academicAccessExpiresAt)}）`
  }
  return '未开通'
})

function formatDateTime(value) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false })
}

onMounted(async () => {
  const result = await refreshAuth()
  if (!result.ok) {
    router.replace({ path: '/', query: { reason: result.code } })
  }
})

async function toggleSystem() {
  busy.value = true
  try {
    const response = await fetch('/api/admin/system-status', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ enabled: !systemEnabled.value }),
    })
    const result = await response.json().catch(() => ({}))
    if (!response.ok) throw new Error(result.message || '系统状态更新失败。')
    authState.systemEnabled = result.enabled
  } catch (error) {
    alert(error instanceof Error ? error.message : '系统状态更新失败。')
  } finally {
    busy.value = false
  }
}

async function logout() {
  try {
    const response = await fetch('/api/auth/logout', { method: 'POST' })
    if (!response.ok) {
      const result = await response.json().catch(() => ({}))
      throw new Error(result.message || '退出登录失败，请稍后重试。')
    }
    clearAuth()
    router.replace('/')
  } catch (error) {
    alert(error instanceof Error ? error.message : '退出登录失败，请稍后重试。')
  }
}

function goAcademic() {
  router.push('/academic')
}
function goTravelMode() {
  router.push('/travel')
}
function goAdmin() {
  router.push('/admin/users')
}
</script>

<style scoped>
.mode-page {
  min-height: 100vh;

  background-image: url('../assets/mode-bg.jpg');

  background-size: cover;
  background-position: center;
  background-repeat: no-repeat;

  padding: 70px;
  text-align: center;
}

.account-bar { position: absolute; top: 18px; right: 22px; display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 10px; padding: 9px 12px; border-radius: 12px; background: rgb(255 255 255 / 88%); box-shadow: 0 3px 14px rgb(31 41 55 / 10%); color: #46594e; font-size: 13px; max-width: calc(100% - 44px); }
.system-state { color: #26734f; font-weight: 700; }
.system-state.closed { color: #a3483b; }
.account-state { color: #4b5b52; }
.academic-state { color: #6b5a2e; font-weight: 600; }
.admin-button { padding: 7px 11px; border: 0; border-radius: 7px; background: #345c99; color: #fff; cursor: pointer; }
.system-toggle,.logout-button { padding: 7px 11px; border: 0; border-radius: 7px; background: #2f6b53; color: #fff; cursor: pointer; }
.mode-hint { display: inline-block; margin-top: 26px; padding: 10px 18px; border-radius: 999px; background: rgb(255 255 255 / 78%); color: #5b6b60; font-size: 14px; }
.logout-button { background: #e8eee9; color: #365747; }
.system-toggle:disabled,.logout-button:disabled { opacity: .65; cursor: wait; }

h1 {
  font-size: 40px;
  color: #1f2937;
  margin-bottom: 16px;
}

.mode-page > p {
  color: #666;
  margin-bottom: 50px;
}

.mode-container {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 30px;
  max-width: 980px;
  margin: 0 auto;
}

.mode-card {
  background: white;
  padding: 45px;
  border-radius: 18px;
  box-shadow: 0 6px 22px rgba(0, 0, 0, 0.08);
  cursor: pointer;
  transition: 0.2s;
}

.mode-card:hover {
  transform: translateY(-5px);
}

.mode-card h2 {
  color: #2563eb;
  font-size: 28px;
  margin-bottom: 18px;
}

.mode-card p {
  color: #666;
  line-height: 1.7;
  margin-bottom: 30px;
}

button {
  padding: 12px 28px;
  background: #2563eb;
  color: white;
  border: none;
  border-radius: 10px;
  cursor: pointer;
}

.disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.disabled:hover {
  transform: none;
}

.disabled button {
  background: #9ca3af;
  cursor: not-allowed;
}
.travel-mode-card {
  background: linear-gradient(135deg, #eef7ff, #fff4e8);
  position: relative;
  overflow: hidden;
}

.travel-mode-card::after {
  content: "✈️";
  position: absolute;
  right: 35px;
  top: 28px;
  font-size: 58px;
  opacity: 0.18;
}

.travel-mode-card h2 {
  color: #4a8cff;
}

.travel-mode-btn {
  background: linear-gradient(135deg, #56ccf2, #2f80ed);
  box-shadow: 0 10px 24px rgba(47, 128, 237, 0.25);
}

.travel-mode-btn:hover {
  transform: translateY(-2px);
}
</style>
