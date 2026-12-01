<template>
  <div class="travel-spot">
    <div class="top-bar">
      <div>
        <h1>景点分析</h1>
        <p>搜索景点，生成景区地图、游览攻略与花销估计。</p>
      </div>

      <button @click="goBack">← 返回旅游模式</button>
    </div>

    <TravelTimeBanner class="spot-time-banner" />

    <div class="spot-layout">
      <div class="search-card" @keydown.esc="candidates = []">
        <h2>搜索景点</h2>

        <form class="spot-search-bar" @submit.prevent="searchSpot">
          <input
            v-model="keyword"
            aria-label="景点名称"
            placeholder="请输入景点，例如：武侯祠、乐山大佛"
          />
          <button class="main-btn" type="submit">搜索景点</button>
        </form>

        <div v-if="candidates.length" class="candidate-list">
          <button
            v-for="spot in candidates"
            :key="spot.name"
            class="candidate-item"
            type="button"
            @click="selectSpot(spot)"
          >
            <span aria-hidden="true">📍</span>
            <span>
              <strong>{{ spot.name }}</strong>
              <small>{{ spot.address }}</small>
            </span>
          </button>
        </div>
      </div>

    </div>

    <div v-if="selectedSpot" class="analysis-result">
      <div class="spot-hero">
        <img
          v-if="selectedSpot.image"
          :src="selectedSpot.image"
          :alt="selectedSpot.name"
        />

        <div v-else class="hero-no-photo">
          暂无景点图片
        </div>

        <div class="spot-map-frame">
          <div id="spot-map-container" class="spot-map" role="region" aria-label="景点地图"></div>
          <p v-if="!selectedSpot.location" class="boundary-notice" role="status">暂无地图坐标</p>
        </div>

        <div class="spot-hero-text">
          <h2>{{ selectedSpot.name }}</h2>
          <p>{{ selectedSpot.desc }}</p>

          <div class="spot-meta">
            <span>📍 {{ selectedSpot.address }}</span>
            <span>🏷️ {{ selectedSpot.type }}</span>
            <span>⭐ 推荐游玩</span>
          </div>
        </div>
      </div>

      <p class="tag">景点分析结果</p>
      <h2>{{ selectedSpot.name }}</h2>
      <p v-if="!analysis && !analysisError" role="status">正在生成景点攻略和预算…</p>
      <div v-if="analysisError" role="status">
        暂时无法生成攻略，不影响查看景点信息。
        <button class="main-btn" type="button" @click="loadAnalysis(selectedSpot)">重新生成</button>
      </div>
      <template v-if="analysis">
      <p>原子旅行家生成 · 路线仅供参考；费用按一位成人单次游玩估算，不含住宿和跨城交通。门票请以景区官方公布为准。</p>

      <div class="info-grid">
        <div class="info-card">
          <h3>推荐游览路线</h3>
          <p>{{ analysis.route }}</p>
        </div>

        <div class="info-card">
          <h3>预计游玩时间</h3>
          <p>{{ analysis.time }}</p>
        </div>

        <div class="info-card">
          <h3>路线攻略</h3>
          <p>{{ analysis.strategy }}</p>
        </div>

        <div class="info-card">
          <h3>适合人群</h3>
          <p>{{ analysis.people }}</p>
        </div>
      </div>

      <div class="cost-section">
        <h2>预计花销明细</h2>

        <div class="cost-grid">
          <div class="cost-item">
            <span>🎫 门票费用</span>
            <strong>{{ analysis.ticket }}</strong>
          </div>

          <div class="cost-item">
            <span>🚗 交通费用</span>
            <strong>{{ analysis.transport }}</strong>
          </div>

          <div class="cost-item">
            <span>🍜 餐饮费用</span>
            <strong>{{ analysis.food }}</strong>
          </div>

          <div class="cost-item">
            <span>🎧 讲解导览</span>
            <strong>{{ analysis.guide }}</strong>
          </div>

          <div class="cost-item">
            <span>🛍️ 文创购物</span>
            <strong>{{ analysis.shopping }}</strong>
          </div>

          <div class="cost-item total">
            <span>💰 预计总花销</span>
            <strong>{{ analysis.total }}</strong>
          </div>
        </div>
      </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, nextTick, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import AMapLoader from '@amap/amap-jsapi-loader'
import TravelTimeBanner from '../components/TravelTimeBanner.vue'

const router = useRouter()

const keyword = ref('')
const candidates = ref([])
const selectedSpot = ref(null)
const analysis = ref(null)
const analysisError = ref(false)
let analysisRequest
onBeforeUnmount(() => analysisRequest?.abort())

let spotMap = null
let AMap
let spotMarker = null
let spotPolygon = null
function goBack() {
  router.push('/travel')
}
async function loadSpotMapApi() {
  if (AMap) return
  window._AMapSecurityConfig = {
    securityJsCode: 'b9f72ffa6d6a2e1dfba0a35de1edc125'
  }

  if (window.AMap) {
    AMap = window.AMap
  } else {
    AMap = await AMapLoader.load({
      key: 'f76f4d91a765947f68632614ef2aa6ac',
      version: '2.0'
    })
  }

}

async function initSpotMap() {
  await loadSpotMapApi()
  if (spotMap) return

  spotMap = new AMap.Map('spot-map-container', {
    zoom: 15,
    center: [104.0668, 30.5728]
  })
}
async function searchSpot() {
  if (!keyword.value.trim()) {
    alert('请输入景点名称')
    return
  }



  await loadSpotMapApi()
  await new Promise(resolve => {
    AMap.plugin('AMap.PlaceSearch', resolve)
  })

  const placeSearch = new AMap.PlaceSearch({
    pageSize: 10,
    pageIndex: 1,
    extensions: 'all'
  })

  placeSearch.search(keyword.value, (status, result) => {
    if (
      status === 'complete' &&
      result.poiList &&
      result.poiList.pois &&
      result.poiList.pois.length > 0
    ) {
      candidates.value = result.poiList.pois.map(item => {
        const image =
          item.photos && item.photos.length > 0
            ? item.photos[0].url
            : ''

        return {
          name: item.name,
          address: item.address || '暂无地址',
          type: item.type || '旅游景点',
          location: item.location,
          image: image,
          desc:
            item.name +
            '位于' +
            (item.address || '该区域') +
            '附近，属于' +
            (item.type || '旅游景点') +
            '类型，适合结合游玩时间、交通方式和个人兴趣进行安排。'
        }
      })
    } else {
      candidates.value = []
      alert('没有查询到相关景点')
    }
  })
}

async function selectSpot(spot) {
  candidates.value = []
  selectedSpot.value = spot
  loadAnalysis(spot)

  await nextTick()

  if (!spot.location) {
    spotMap?.clearMap()
    return
  }

  await initSpotMap()
  if (selectedSpot.value !== spot) return

  const lng = spot.location.lng
  const lat = spot.location.lat

  spotMap.setZoomAndCenter(15, [lng, lat])

  spotMap.clearMap()

  new AMap.Marker({
    position: [lng, lat],
    title: spot.name,
    map: spotMap
  })

}

async function loadAnalysis(spot) {
  analysisRequest?.abort()
  const controller = new AbortController()
  analysisRequest = controller
  analysis.value = null
  analysisError.value = false

  try {
    const response = await fetch('/api/spot-analysis', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: spot.name, address: spot.address, type: spot.type }),
      signal: controller.signal
    })
    if (!response.ok) throw new Error('Analysis unavailable')
    const result = await response.json()
    if (!controller.signal.aborted) analysis.value = result
  } catch {
    if (!controller.signal.aborted) analysisError.value = true
  }
}
</script>

<style scoped>
.travel-spot {
  min-height: 100vh;
  padding: 50px;
  background: linear-gradient(180deg, #edf5ef 0%, #faf4e8 100%);
}

.top-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 36px;
}

.top-bar h1 {
  font-size: 52px;
  color: #496e5b;
}

.top-bar p {
  margin-top: 10px;
  color: #607468;
  font-size: 18px;
}

.top-bar button,
.main-btn {
  padding: 14px 28px;
  border: none;
  border-radius: 999px;
  background: linear-gradient(135deg, #356b53, #214e3d);
  color: white;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 10px 22px rgba(33,78,61,0.25);
}

.spot-time-banner {
  margin-bottom: 24px;
  border-radius: 20px;
}

.search-card h2 {
  color: #496e5b;
}

.top-bar button,
.spot-search-bar .main-btn {
  background: #d9e9de;
  color: #355847;
  box-shadow: 0 5px 14px #214e3d14;
}

.top-bar button:hover,
.spot-search-bar .main-btn:hover {
  background: #cde2d3;
}

.spot-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 28px;
}

.spot-search-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.spot-search-bar input {
  flex: 1 1 260px;
  min-width: 0;
  margin: 0;
}

.spot-search-bar .main-btn {
  flex: none;
}

.inside-map-card {
  display: flex;
  flex-direction: column;

  height: 860px;   /* 整个右侧区域高度 */

  background: white;
  border-radius: 30px;
  padding: 28px;
}

.map-fill-box {
  flex: 1;

  width: 100%;
  height: 100%;

  position: relative;

  border-radius: 26px;
  overflow: hidden;

  background: linear-gradient(135deg, #e1eee5, #f6ecd6);
}

.inside-map-card .map-fill-box,
.inside-map-card .inside-map {
  flex: 1 !important;
  width: 100% !important;
  height: auto !important;
  min-height: 680px !important;
}

.search-card h2,
.inside-map-card h2 {
  margin-bottom: 20px;
}

input {
  width: 100%;
  padding: 16px 18px;
  border: none;
  border-radius: 18px;
  background: #f3f8f4;
  margin-bottom: 18px;
  font-size: 15px;
}

.candidate-list {
  margin-top: 20px;
  display: grid;
  gap: 12px;
}

.candidate-item {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 14px;
  border-radius: 18px;
  background: linear-gradient(135deg, #f3f8f4, #e7f1e9);
  cursor: pointer;
  transition: 0.2s;
}

.candidate-item:hover {
  transform: translateY(-2px);
  background: linear-gradient(135deg, #e0eee4, #eff5ed);
}

.candidate-item p {
  margin-top: 4px;
  color: #52655b;
  font-size: 13px;
}

.inside-map {
  height: 280px;
  position: relative;
  border-radius: 26px;
  overflow: hidden;
  background:
    radial-gradient(circle at 20% 20%, #d8eadd 0, transparent 26%),
    radial-gradient(circle at 80% 70%, #eeddb5 0, transparent 28%),
    linear-gradient(135deg, #e1eee5, #f6ecd6);
}

.map-placeholder {
  position: absolute !important;
  inset: 0 !important;
  z-index: 1 !important;

  display: flex !important;
  align-items: center !important;
  justify-content: center !important;

  color: #214e3d !important;
  font-size: 22px !important;
  font-weight: 800 !important;
  pointer-events: none !important;
}

.map-road {
  position: absolute;
  height: 12px;
  background: rgba(33,78,61,0.25);
  border-radius: 999px;
}

.road-one {
  width: 70%;
  left: 12%;
  top: 42%;
  transform: rotate(12deg);
}

.road-two {
  width: 58%;
  left: 22%;
  top: 62%;
  transform: rotate(-18deg);
}

.map-point {
  position: absolute;
  padding: 10px 16px;
  border-radius: 999px;
  background: white;
  color: #214e3d;
  font-weight: 700;
  box-shadow: 0 8px 18px rgba(33,78,61,0.18);
}

.point-one {
  left: 10%;
  top: 35%;
}

.point-two {
  left: 34%;
  top: 26%;
}

.point-three {
  left: 55%;
  top: 45%;
}

.point-four {
  left: 68%;
  top: 65%;
}

.point-five {
  left: 82%;
  top: 42%;
}

.analysis-result {
  margin-top: 20px;
}

.spot-title-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 26px;
}

.tag {
  color: #214e3d;
  font-weight: 700;
}

.spot-title-card h2 {
  font-size: 38px;
  margin: 8px 0;
}

.weather-badge {
  padding: 14px 22px;
  border-radius: 999px;
  background: linear-gradient(135deg, #eeddb5, #d8eadd);
  font-weight: 800;
  color: #20372c;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 18px;
}

.info-card {
  background: #f3f8f4;
  border-radius: 22px;
  padding: 20px;
}

.info-card h3 {
  margin-bottom: 12px;
  color: #214e3d;
}

.info-card p {
  color: #384c41;
  line-height: 1.8;
}

.cost-section {
  margin-top: 30px;
}

.cost-section h2 {
  margin-bottom: 18px;
}

.cost-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
}

.cost-item {
  padding: 18px;
  border-radius: 20px;
  background: linear-gradient(135deg, #f3f8f4, #e7f1e9);
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.cost-item strong {
  color: #214e3d;
}

.cost-item.total {
  background: linear-gradient(135deg, #356b53, #214e3d);
  color: white;
}

.cost-item.total strong {
  color: white;
}


.map-placeholder {
  position: absolute;
  inset: 0;
  z-index: 5;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: #214e3d;
  font-size: 22px;
  font-weight: 800;
  text-align: center;
}

.map-placeholder p {
  margin: 0;
  font-size: 14px;
  color: #52655b;
  font-weight: 600;
}

.placeholder-icon {
  width: 82px;
  height: 82px;
  border-radius: 50%;
  background: linear-gradient(135deg, #356b53, #eeddb5);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 42px;
  box-shadow: 0 12px 28px rgba(33,78,61,0.18);
}

.search-card {
  position: relative;
  z-index: 1;
}

.search-card .candidate-list {
  position: absolute;
  inset: calc(100% + 8px) auto auto 0;
  width: min(100%, 480px);
  max-height: min(300px, 45vh);
  margin: 0;
  padding: 6px;
  gap: 2px;
  overflow-y: auto;
  overscroll-behavior: contain;
  background: white;
  border: 1px solid #d8e5dc;
  border-radius: 16px;
  box-shadow: 0 12px 28px #214e3d26;
}

.search-card .candidate-item {
  width: 100%;
  padding: 10px 12px;
  border: 0;
  border-radius: 10px;
  background: white;
  color: inherit;
  font: inherit;
  text-align: left;
}

.search-card .candidate-item:hover,
.search-card .candidate-item:focus-visible {
  transform: none;
  background: #e2efe6;
}

.candidate-item small {
  display: block;
  margin-top: 4px;
  color: #52655b;
  font-size: 13px;
}
.spot-hero {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 28px;
  align-items: center;
  margin-bottom: 30px;
  padding: 24px;
  border-radius: 26px;
  background: linear-gradient(135deg, #f3f8f4, #f8f0df);
}

.spot-hero img {
  width: 100%;
  object-fit: cover;
  border-radius: 22px;
}

.spot-hero-text {
  grid-column: 1 / -1;
}

.spot-hero-text h2 {
  font-size: 38px;
  margin-bottom: 14px;
  color: #20372c;
}

.spot-hero-text p {
  line-height: 1.9;
  color: #384c41;
  font-size: 16px;
}

.spot-meta {
  margin-top: 18px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.spot-meta span {
  padding: 8px 14px;
  border-radius: 999px;
  background: white;
  color: #214e3d;
  font-weight: 700;
  font-size: 14px;
}
.hero-no-photo {
  width: 100%;
  border-radius: 22px;
  background: linear-gradient(135deg, #d8eadd, #eeddb5);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #214e3d;
  font-weight: 800;
}




.map-placeholder {
  position: absolute;
  inset: 0;
  z-index: 3;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #214e3d;
  font-size: 22px;
  font-weight: 800;
}

:deep(.spot-label) {
  padding: 8px 14px;
  border-radius: 999px;
  background: white;
  color: #214e3d;
  font-weight: 800;
  white-space: nowrap;
  box-shadow: 0 6px 14px rgba(33,78,61,0.25);
}
.map-fill-box {
  position: relative !important;
  flex: 1 !important;
  width: 100% !important;
  height: 100% !important;
  border-radius: 26px !important;
  overflow: hidden !important;
  background: linear-gradient(135deg, #e1eee5, #f6ecd6) !important;
}

.spot-map-frame {
  position: relative;
  min-width: 0;
}

.boundary-notice {
  position: absolute;
  z-index: 2;
  top: 10px;
  left: 10px;
  right: auto;
  max-width: calc(100% - 20px);
  margin: 0;
  padding: 6px 10px;
  background: #fffffff2;
  color: #334155;
  border-radius: 8px;
  font-size: 12px;
  pointer-events: none;
}

.spot-map {
  width: 100%;
  display: grid;
  place-items: center;
  overflow: hidden;
  background: #e7f1e9;
  border-radius: 22px;
}

.spot-hero img,
.hero-no-photo,
.spot-map {
  height: clamp(210px, 29vw, 320px);
}

@media (max-width: 680px) {
  .spot-hero {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
