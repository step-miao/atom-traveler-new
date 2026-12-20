<template>
  <div class="mode-page">
    <div class="account-bar">
      <span>{{ user?.role === 'admin' ? '管理员' : '用户' }}：{{ user?.username }}</span>
      <span class="system-state" :class="{ closed: !systemEnabled }">系统{{ systemEnabled ? '开放中' : '已关闭' }}</span>
      <button v-if="user?.role === 'admin'" class="system-toggle" :disabled="busy" @click="toggleSystem">
        {{ systemEnabled ? '关闭系统' : '开放系统' }}
      </button>
      <button class="logout-button" :disabled="busy" @click="logout">退出登录</button>
    </div>
    <h1>请选择使用模式</h1>
    <p>根据不同应用场景进入对应系统模块</p>

    <div class="mode-container">
      <div class="mode-card" @click="goAcademic">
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
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const user = ref(null)
const systemEnabled = ref(true)
const busy = ref(false)

onMounted(async () => {
  const response = await fetch('/api/auth/me')
  if (!response.ok) return router.replace('/')
  const data = await response.json()
  user.value = data.user
  systemEnabled.value = data.systemEnabled !== false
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
    systemEnabled.value = result.enabled
  } catch (error) {
    alert(error instanceof Error ? error.message : '系统状态更新失败。')
  } finally {
    busy.value = false
  }
}

async function logout() {
  await fetch('/api/auth/logout', { method: 'POST' })
  router.replace('/')
}

function goAcademic() {
  router.push('/academic')
}
function goTravelMode() {
  router.push('/travel')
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

.account-bar { position: absolute; top: 18px; right: 22px; display: flex; align-items: center; gap: 10px; padding: 9px 12px; border-radius: 12px; background: rgb(255 255 255 / 88%); box-shadow: 0 3px 14px rgb(31 41 55 / 10%); color: #46594e; font-size: 13px; }
.system-state { color: #26734f; font-weight: 700; }
.system-state.closed { color: #a3483b; }
.system-toggle,.logout-button { padding: 7px 11px; border: 0; border-radius: 7px; background: #2f6b53; color: #fff; cursor: pointer; }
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
