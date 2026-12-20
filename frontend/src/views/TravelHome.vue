<template>
  <div class="travel-home">

    <!-- 顶部 -->
    <div class="travel-header">
      <div>
        <h1>旅游模式</h1>
        <p>轻松一点，出发远一点。</p>
      </div>

      <button class="back-btn" @click="goBack">
        返回模式选择
      </button>
    </div>

    <p v-if="deniedMessage" class="denied-banner">{{ deniedMessage }}</p>

    <!-- 功能模块 -->
    <div class="module-grid">

      <!-- 城市旅游 -->
      <div class="module-card city-card">
        <div class="icon">🏙️</div>

        <h2>城市旅游</h2>

        <p>
          输入城市，查看热门景点、地图分布、
          路线推荐以及景点特色介绍。
        </p>

        <button @click="goCityTravel">
          进入城市旅游
        </button>
      </div>

      <!-- 景点分析 -->
      <div class="module-card spot-card">
        <div class="icon">📍</div>

        <h2>景点分析</h2>

        <p>
          查看景点内部地图、推荐游览路线、
          预计游玩时间与旅游花销。
        </p>

        <button @click="goSpotAnalysis">
          进入景点分析
        </button>
      </div>

      <!-- AI旅行家 -->
      <div class="module-card ai-card">
        <div class="icon">🤖</div>

        <h2>原子旅行家</h2>

        <p>
          与 AI 旅行助手对话，
          自动生成个性化旅游方案。
        </p>

        <button @click="goAITravel">
          开始 AI 对话
        </button>
      </div>

    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const router = useRouter()
const route = useRoute()
const deniedMessage = computed(() => {
  if (route.query.denied === 'academic') return '没有学术模式访问权限，请联系管理员开通。'
  if (route.query.denied === 'admin') return '没有账号管理权限。'
  return ''
})

function goBack() {
  router.push('/mode-select')
}

function goCityTravel() {
  router.push('/travel-city')
}

function goSpotAnalysis() {
  router.push('/travel-spot')
}

function goAITravel() {
  router.push('/travel-ai')
}
</script>

<style scoped>
.travel-home {
  min-height: 100vh;
  position: relative;
  isolation: isolate;
  padding: 60px;
}

.denied-banner {
  margin: -24px 0 28px;
  padding: 12px 18px;
  border-radius: 12px;
  background: #fff4e5;
  border: 1px solid #f0d2a8;
  color: #8a5a1f;
  font-weight: 600;
}

.travel-home::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background: url('../assets/travel.jpg') center / cover no-repeat fixed;
  filter: saturate(0.9);
}

/* 顶部 */

.travel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 50px;
}

.travel-header h1 {
  font-size: 52px;
  color: #355847;
  margin-bottom: 12px;
}

.travel-header p {
  color: #355847;
  font-size: 18px;
}

.back-btn,
.module-card button {
  padding: 12px 24px;
  border: none;
  border-radius: 999px;
  background: #d9e9de;
  color: #355847;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 14px rgba(0,0,0,0.08);
}

.back-btn:hover,
.module-card button:hover {
  background: #cde2d3;
}

/* 三个功能模块 */

.module-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 28px;
}

.module-card {
  display: flex;
  flex-direction: column;
  background: linear-gradient(160deg, #edf5ef, #f8faf6 55%, #faf4e8);
  border-radius: 24px;
  padding: 38px;
  box-shadow: 0 10px 28px rgba(0,0,0,0.08);
}

.module-card button {
  align-self: flex-start;
  margin-top: auto;
}

.icon {
  font-size: 56px;
  margin-bottom: 20px;
}

.module-card h2 {
  font-size: 28px;
  margin-bottom: 18px;
  color: #496e5b;
}

.module-card p {
  color: #52655b;
  line-height: 1.8;
  margin-bottom: 28px;
}

</style>
