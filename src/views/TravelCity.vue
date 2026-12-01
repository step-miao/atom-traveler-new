<template>
  <div class="travel-city">
    <div class="top-bar">
      <div>
        <h1>城市旅游</h1>
        <p>输入城市，查看热门景点、地图分布与路线推荐。</p>
      </div>

      <button @click="goBack">← 返回旅游模式</button>
    </div>

    <TravelTimeBanner class="city-time-banner" />

    <div class="content">
      <div class="city-search-panel">
        <h2>城市景点查询</h2>

        <form class="city-search-bar" @submit.prevent="searchCity">
          <input
            v-model="cityName"
            aria-label="城市名称"
            placeholder="请输入城市，例如：成都"
          />
          <button class="main-btn" type="submit">查询城市景点</button>
        </form>
      </div>

      <section class="city-results" aria-labelledby="city-results-title">
        <h2 id="city-results-title">搜索结果</h2>
        <div v-if="spots.length" class="spot-list" aria-label="城市景点">
          <button
            v-for="spot in spots"
            :key="spot.name"
            type="button"
            :class="[
              'spot-item',
              isSpotSelected(spot) ? 'spot-selected' : ''
            ]"
            @click="handleSpotClick(spot)"
          >
            <span>📍</span>
            <span class="spot-name">{{ spot.name }}</span>
          </button>
        </div>
        <p v-else class="route-help">查询城市后，景点会显示在这里。</p>
      </section>

      <div class="route-box">
        <h2>多景点路线规划</h2>
        <p class="route-help">{{ routeSelectMode ? '点击列表或地图标记添加景点，再点一次可移除。' : '开启选点后，可按游览顺序添加景点。' }} 已选 {{ selectedRouteSpots.length }} 个。</p>
        <div class="route-picker">
          <button class="main-btn" type="button" @click="toggleRouteMode">
            {{ routeSelectMode ? '结束选择景点' : '开始选择景点' }}
          </button>
          <div v-if="routeSelectMode" class="route-preselect">
            <input v-model="routeKeyword" aria-label="筛选城市景点" placeholder="筛选备选景点" />
            <div class="route-candidates" aria-label="备选景点">
              <button v-for="spot in matchingRouteSpots" :key="spot.name" type="button" :aria-pressed="isSpotSelected(spot)" @click="addToRoute(spot)">{{ isSpotSelected(spot) ? '✓ ' : '+ ' }}{{ spot.name }}</button>
              <p v-if="!matchingRouteSpots.length">{{ spots.length ? '没有匹配的景点。' : '请先查询城市景点。' }}</p>
            </div>
          </div>
        </div>
        <div class="route-endpoints">
          <section v-for="endpoint in endpoints" :key="endpoint.label">
            <h3>{{ endpoint.label }}：{{ endpoint.place?.name || '未设置' }}</h3>
            <label v-if="endpoint.label === '起点'">到下一站：
              <select v-model="startMode" @change="resetRouteResult">
                <option v-for="mode in travelModes" :key="mode.id" :value="mode.id" :disabled="mode.disabled">{{ mode.label }}</option>
              </select>
            </label>
            <form class="city-search-bar" @submit.prevent="searchEndpoint(endpoint)">
              <input v-model="endpoint.keyword" :aria-label="`搜索${endpoint.label}`" placeholder="输入酒店、车站、景点或地址" />
              <button class="main-btn" type="submit" :disabled="endpoint.loading || !endpoint.keyword.trim()">{{ endpoint.loading ? '搜索中…' : '搜索地点' }}</button>
            </form>
            <p v-if="endpoint.notice" role="status">{{ endpoint.notice }}</p>
            <div v-if="endpoint.results.length" class="route-candidates">
              <button v-for="place in endpoint.results" :key="place.id" type="button" @click="setEndpoint(endpoint, place)">{{ place.name }} · {{ place.address }}</button>
            </div>
          </section>
        </div>
        <ol class="route-stops">
          <li v-for="(spot, index) in selectedRouteSpots" :key="spot.name">
            <span><strong>途经点 {{ index + 1 }}</strong> · {{ spot.name }}</span>
            <div class="route-actions">
              <select :aria-label="`从${spot.name}出发的方式`" :value="stopModes[spot.id || spot.name] || 'driving'" @change="setStopMode(spot, $event.target.value)">
                <option v-for="mode in travelModes" :key="mode.id" :value="mode.id" :disabled="mode.disabled">{{ mode.label }}</option>
              </select>
              <button type="button" :aria-label="`上移${spot.name}`" :disabled="index === 0" @click="moveStop(index, -1)">↑</button>
              <button type="button" :aria-label="`下移${spot.name}`" :disabled="index === selectedRouteSpots.length - 1" @click="moveStop(index, 1)">↓</button>
              <button type="button" @click="addToRoute(spot)">移除</button>
            </div>
          </li>
        </ol>
        <p class="route-help">每个选项适用于从该地点到下一站。打车仅估算路线，不含等车时间。</p>
        <p v-if="!canPlanRoute" class="route-help">请设置起点和终点；若起终点相同，请至少添加一个途经景点。</p>
      </div>

      <div class="map-panel">
        <h2>景点地图标记区</h2>

        <div class="map-wrap">
          <div v-if="mapLoading" class="map-loading">
            <div class="map-cartoon">🗺️</div>
            <div>地图正在加载中...</div>
            <p>请稍等，旅行地图马上出现</p>
          </div>

          <div id="amap-container" class="fake-map"></div>
        </div>
      </div>

      <section class="route-box city-route-result">
        <h2>路线方案</h2>
        <div class="route-actions">
          <button class="main-btn" type="button" :disabled="routeBusy || !canPlanRoute" @click="planRoute">{{ routeBusy ? '正在生成…' : '生成路线方案' }}</button>
          <button v-if="routeReady" class="main-btn" type="button" @click="toggleRouteDetails">{{ showRouteDetails ? '收起分段详情' : '查看分段详情' }}</button>
          <button v-if="routeReady" class="main-btn" type="button" @click="copyRoute">复制方案</button>
        </div>
        <p class="route-result-card" role="status">{{ routeResult || '设置起点和终点后，点击「生成路线方案」。' }}</p>
        <p v-if="copyNotice" role="status">{{ copyNotice }}</p>
        <div v-if="showRouteDetails" class="route-details" aria-label="分段驾车估算">
          <p>各段独立算路，仅供参考，合计可能与整条路线不同。</p>
          <ol><li v-for="leg in routeLegs" :key="leg.label">{{ leg.label }}：{{ leg.summary }}</li></ol>
        </div>
      </section>
    </div>

  </div>
</template>
<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import AMapLoader from '@amap/amap-jsapi-loader'
import TravelTimeBanner from '../components/TravelTimeBanner.vue'
import { searchTravelLeg } from '../api/amap'

const router = useRouter()

const cityName = ref('')
const routeInput = ref('')
const routeResult = ref('')

const spots = ref([])
const selectedRouteSpots = ref([])
const startMode = ref('driving')
const stopModes = ref({})
const travelModes = [
  { id: 'driving', label: '自驾' },
  { id: 'taxi', label: '打车（驾车估算）' },
  { id: 'transit', label: '公交地铁' },
  { id: 'cycling', label: '骑行' },
  { id: 'walking', label: '步行' },
  { id: 'electric', label: '新能源（纯电）' }
]

function setStopMode(spot, mode) {
  stopModes.value[spot.id || spot.name] = mode
  resetRouteResult()
}
const endpoints = ref(['起点', '终点'].map(label => ({ label, keyword: '', place: null, results: [], loading: false, notice: '' })))
function sameLocation(first, second) {
  return first && second && first.location.lng === second.location.lng && first.location.lat === second.location.lat
}

const canPlanRoute = computed(() => {
  const [start, end] = endpoints.value.map(endpoint => endpoint.place)
  return Boolean(start && end && (!sameLocation(start, end) || routeStops.value.length > 2))
})
const routeStops = computed(() => {
  const [start, end] = endpoints.value.map(endpoint => endpoint.place)
  return [start, ...selectedRouteSpots.value.filter(spot => !sameLocation(spot, start) && !sameLocation(spot, end)), end]
})
const routeSelectMode = ref(false)
const routeKeyword = ref('')
const routeBusy = ref(false)
const routeReady = ref(false)
const showRouteDetails = ref(false)
const routeLegs = ref([])
const copyNotice = ref('')
const matchingRouteSpots = computed(() => {
  const query = routeKeyword.value.trim().toLowerCase()
  return spots.value.filter(spot => spot.location && `${spot.name} ${spot.address}`.toLowerCase().includes(query))
})
let routeVersion = 0
const mapLoading = ref(true)

let map = null
let AMap = null
let markers = []
let routeLines = []
let spotInfoWindow = null
function goBack() {
  router.push('/travel')
}

async function initMap() {
  if (map) return

  window._AMapSecurityConfig = {
    securityJsCode: 'b9f72ffa6d6a2e1dfba0a35de1edc125'
  }

  if (window.AMap) {
    AMap = window.AMap
  } else {
    AMap = await AMapLoader.load({
      key: 'f76f4d91a765947f68632614ef2aa6ac',
      version: '2.0',
      plugins: [
        'AMap.PlaceSearch'
      ]
    })
  }

  map = new AMap.Map('amap-container', {
    zoom: 11,
    center: [104.0668, 30.5728]
  })

  map.on('complete', () => {
    mapLoading.value = false
  })
}

async function searchCity() {
  if (!cityName.value.trim()) {
    alert('请输入城市')
    return
  }

  await initMap()
  await new Promise(resolve => {
  AMap.plugin('AMap.PlaceSearch', resolve)
  })
  const placeSearch = new AMap.PlaceSearch({
    city: cityName.value,
    citylimit: true,
    pageSize: 20,
    pageIndex: 1,
    extensions: 'all'
  })

  placeSearch.search('风景名胜', (status, result) => {
    console.log('高德景点查询结果：', status, result)
    selectedRouteSpots.value = []
    routeKeyword.value = ''
    resetRouteResult()

    if (
      status === 'complete' &&
      result.poiList &&
      result.poiList.pois &&
      result.poiList.pois.length > 0
    ) {
    spots.value = result.poiList.pois
      .map(item => {
        return {
          name: item.name,
          location: item.location,
          address: item.address || '暂无地址',
          type: item.type || '旅游景点',

          // 评分
          rating: Number(item.biz_ext?.rating || 0),

          image:
            item.photos && item.photos.length > 0
              ? item.photos[0].url
              : '',

          desc:
            item.name +
            '是' +
            cityName.value +
            '热门旅游景点之一。'
        }
      })
      .sort((a, b) => b.rating - a.rating)

      renderMarkers()
    } else {
      spots.value = []
      alert('没有查询到该城市的景点数据')
    }
  })
}
function handleSpotClick(spot) {
  if (routeSelectMode.value) {
    addToRoute(spot)
  } else {
    selectSpot(spot)
  }
}
function addToRoute(spot) {
  if (!spot.location) return
  if (endpoints.value.some(endpoint => sameLocation(spot, endpoint.place))) return
  const index = selectedRouteSpots.value.findIndex(
    item => item.name === spot.name
  )

  if (index >= 0) selectedRouteSpots.value.splice(index, 1)
  else selectedRouteSpots.value.push(spot)
  resetRouteResult()
}

function resetRouteResult() {
  routeVersion++
  routeBusy.value = false
  routeReady.value = false
  showRouteDetails.value = false
  routeLegs.value = []
  copyNotice.value = ''
  routeResult.value = ''
  if (routeLines.length) map?.remove(routeLines)
  routeLines = []
}

function moveStop(index, offset) {
  const target = index + offset
  if (target < 0 || target >= selectedRouteSpots.value.length) return
  const [spot] = selectedRouteSpots.value.splice(index, 1)
  selectedRouteSpots.value.splice(target, 0, spot)
  resetRouteResult()
}
function isSpotSelected(spot) {
  return selectedRouteSpots.value.some(
    item => item.name === spot.name
  )
}
function renderMarkers() {
  if (!map) return

  spotInfoWindow?.close()
  map.clearMap()

  markers = []

  spots.value.forEach(spot => {
    if (!spot.location) return

    const marker = new AMap.Marker({
      position: [
        spot.location.lng,
        spot.location.lat
      ],
      title: spot.name,
      map
    })

    marker.on('click', () => {
      handleSpotClick(spot)
    })

    markers.push(marker)
  })

  if (markers.length > 0) {
    map.setFitView(markers)
  }
}

function selectSpot(spot) {
  if (!map || !spot.location) return

  const content = document.createElement('article')
  content.className = 'city-spot-bubble'
  const title = document.createElement('h3')
  title.textContent = spot.name
  content.append(title)

  if (/^https?:\/\//i.test(spot.image || '')) {
    const image = document.createElement('img')
    image.src = spot.image
    image.alt = spot.name
    image.addEventListener('error', () => image.remove(), { once: true })
    content.append(image)
  }

  for (const text of [spot.desc, `景点类型：${spot.type}`, `地址：${spot.address}`]) {
    const paragraph = document.createElement('p')
    paragraph.textContent = text
    content.append(paragraph)
  }

  if (!spotInfoWindow) {
    spotInfoWindow = new AMap.InfoWindow({ autoMove: true, offset: new AMap.Pixel(0, -24) })
  }
  spotInfoWindow.setContent(content)
  spotInfoWindow.open(map, [spot.location.lng, spot.location.lat])
}

async function searchEndpoint(endpoint) {
  const keyword = endpoint.keyword.trim()
  if (!keyword || endpoint.loading) return
  endpoint.loading = true
  endpoint.notice = ''
  endpoint.results = []
  try {
    await initMap()
    await new Promise(resolve => AMap.plugin('AMap.PlaceSearch', resolve))
    const service = new AMap.PlaceSearch({ city: cityName.value.trim() || '全国', citylimit: Boolean(cityName.value.trim()), pageSize: 6 })
    endpoint.results = await new Promise(resolve => {
      service.search(keyword, (status, result) => resolve(status === 'complete' ? (result.poiList?.pois ?? []).filter(place => place.location) : []))
    })
    if (!endpoint.results.length) endpoint.notice = '未找到地点，请换个名称或补充详细地址。'
  } catch {
    endpoint.notice = '地点搜索暂不可用，请稍后重试。'
  } finally {
    endpoint.loading = false
  }
}

function setEndpoint(endpoint, place) {
  endpoint.place = place
  endpoint.keyword = place.name
  endpoint.results = []
  selectedRouteSpots.value = selectedRouteSpots.value.filter(spot => !sameLocation(spot, place))
  resetRouteResult()
}

function toggleRouteMode() {
  routeSelectMode.value = !routeSelectMode.value
}
async function planRoute() {
  if (!canPlanRoute.value) {
    routeResult.value = '请设置起点和终点；若起终点相同，请至少添加一个途经景点。'
    return
  }

  resetRouteResult()
  routeBusy.value = true
  routeResult.value = '正在生成路线，请稍等...'
  const version = routeVersion
  try {
    await drawRoute(routeStops.value, version)
  } catch (error) {
    if (version === routeVersion) {
      routeBusy.value = false
      routeResult.value = error.message || '路线规划失败，请稍后重试。'
    }
  }
}
async function drawRoute(stops, version) {
  if (!AMap || !map) throw new Error('地图尚未加载。')
  const legs = []
  const lines = []
  let distance = 0
  let duration = 0

  for (const [index, start] of stops.slice(0, -1).entries()) {
    const end = stops[index + 1]
    const id = index === 0 ? startMode.value : (stopModes.value[start.id || start.name] || 'driving')
    const mode = travelModes.find(item => item.id === id)
    const label = `${start.name} → ${end.name}（${mode.label}）`
    let route
    try {
      route = await searchTravelLeg(start, end, id, cityName.value.trim())
    } catch (error) {
      throw new Error(`${label}：${error.message}`)
    }
    if (version !== routeVersion) return
    distance += route.distance
    duration += route.duration
    legs.push({ label, summary: `${(route.distance / 1000).toFixed(1)} km，约 ${Math.ceil(route.duration / 60)} 分钟${route.lines ? '；' + route.lines : ''}` })
    for (const path of route.paths) {
      lines.push(new AMap.Polyline({ path, strokeColor: ['#2563eb', '#16805d', '#a85720'][index % 3], strokeWeight: 6 }))
    }
  }

  routeLines = lines
  map.add(lines)
  map.setFitView(lines)
  routeLegs.value = legs
  routeResult.value = `推荐${sameLocation(stops[0], stops.at(-1)) ? '环线' : '路线'}：${stops.map(spot => spot.name).join(' → ')}。总距离约 ${(distance / 1000).toFixed(1)} km，预计出行时间约 ${Math.ceil(duration / 60)} 分钟。`
  routeReady.value = true
  routeBusy.value = false
}

function toggleRouteDetails() {
  showRouteDetails.value = !showRouteDetails.value
}

async function copyRoute() {
  try {
    const lines = routeLegs.value.map(leg => `${leg.label}：${leg.summary}`)
    await navigator.clipboard.writeText([routeResult.value, ...lines].join('\n'))
    copyNotice.value = '已复制路线方案。'
  } catch {
    copyNotice.value = '无法自动复制，请选中路线文字手动复制。'
  }
}
</script>
.spot-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

  .spot-detail {
    margin-top: 30px;
    display: flex;
    gap: 28px;
    align-items: flex-start;
    background: rgba(255,255,255,0.92);
    border-radius: 30px;
    padding: 28px;
    box-shadow: 0 10px 30px rgba(0,0,0,0.08);
  }

.spot-photo {
  width: 320px;
  height: 220px;
  object-fit: cover;
  border-radius: 22px;
  flex-shrink: 0;
}

.no-photo {
  height: 190px;
  border-radius: 22px;
  background: linear-gradient(135deg, #bfdbfe, #fde68a);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #374151;
  font-weight: 700;
}

.feature-text {
  line-height: 1.8;
  color: #374151;
  margin-bottom: 12px;
}

<style scoped>
.travel-city {
  min-height: 100vh;
  padding: 50px;
  background: linear-gradient(180deg, #edf5ef, #faf4e8);
}

.top-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 36px;
}

.top-bar h1 {
  font-size: 48px;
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
  background: #d9e9de;
  color: #355847;
  font-weight: 700;
  cursor: pointer;
}

.content {
  display: grid;
  grid-template-columns: minmax(200px, 1fr) minmax(0, 3fr);
  grid-template-areas: 'search search' 'results map' 'route route' 'summary summary';
  gap: 18px;
}

.city-search-panel { grid-area: search; }
.city-results { grid-area: results; }
.map-panel { grid-area: map; }
.content > .route-box { grid-area: route; margin-top: 0; }
.content > .city-route-result { grid-area: summary; }

.city-results {
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.city-results .spot-list {
  display: grid;
  grid-auto-rows: max-content;
  max-height: clamp(320px, 60vh, 640px);
  margin-top: 0;
}

.city-results .spot-item {
  display: flex;
  gap: 8px;
  min-width: 0;
  text-align: left;
}

@media (max-width: 720px) {
  .content {
    grid-template-columns: minmax(0, 1fr);
    grid-template-areas: 'search' 'results' 'map' 'route' 'summary';
  }

  .city-results .spot-list { max-height: 200px; }
}

.city-time-banner {
  margin-bottom: 24px;
  border-radius: 20px;
}

.city-search-panel h2,
.city-results h2,
.map-panel h2,
.route-box h2 {
  margin-bottom: 16px;
  color: #496e5b;
}

.city-search-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.city-search-bar input {
  flex: 1 1 240px;
  min-width: 0;
  margin: 0;
  background: #f3f8f4;
}

.city-results,
.map-panel,
.route-box {
  background: rgba(255,255,255,0.9);
  border-radius: 28px;
  padding: 30px;
  box-shadow: 0 10px 30px rgba(0,0,0,0.08);
}

input,
textarea {
  width: 100%;
  padding: 16px 18px;
  border: none;
  border-radius: 18px;
  background: #f7fbff;
  margin-bottom: 16px;
  font-size: 15px;
}

textarea {
  min-height: 100px;
}

.spot-list {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 18px;
  max-height: 144px;
  overflow-y: auto;
  padding: 4px;
}

.spot-item {
  padding: 12px;
  border-radius: 16px;
  border: 0;
  background: #e7f1e9;
  color: #355847;
  cursor: pointer;
  font-size: 14px;
  font-weight: 600;
}

.fake-map {
  width: 100%;
  height: clamp(320px, 60vh, 640px);

  border-radius: 24px;
  overflow: hidden;

  background: linear-gradient(135deg, #dff6ff, #fff2d9);

  display: flex;
  align-items: center;
  justify-content: center;

  color: #2563eb;
  font-weight: 700;
}

.route-box {
  margin-top: 28px;
}

.route-help {
  margin-bottom: 12px;
  color: #607468;
}

.route-picker {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 12px;
}

.route-endpoints {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 320px), 1fr));
  gap: 12px;
  margin-top: 16px;
}

.route-endpoints section {
  min-width: 0;
  padding: 12px;
  border-radius: 12px;
  background: #f3f8f4;
}

.route-endpoints h3 {
  margin-bottom: 8px;
  color: #355847;
}

.route-preselect {
  flex: 1 1 280px;
  min-width: 0;
}

.route-preselect input {
  max-width: 260px;
  margin-bottom: 8px;
  padding: 8px 12px;
}

.route-candidates {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.route-candidates button {
  padding: 5px 10px;
  border: 1px solid #d8e5dc;
  border-radius: 999px;
  background: #f3f8f4;
  color: #355847;
  font-size: 13px;
  cursor: pointer;
}

.route-candidates button[aria-pressed='true'] {
  background: #d9e9de;
  border-color: #9db9a8;
}

.route-stops,
.route-details {
  margin-top: 16px;
}

.route-stops {
  list-style: none;
  display: grid;
  gap: 8px;
}

.route-stops li {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 14px;
  border-radius: 12px;
  background: #f3f8f4;
  color: #355847;
}

.route-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.route-stops button {
  border: 0;
  border-radius: 8px;
  padding: 6px 10px;
  background: #d9e9de;
  color: #355847;
  cursor: pointer;
}

.route-details ol {
  padding-left: 24px;
  line-height: 1.8;
}

.route-box button:disabled {
  opacity: .55;
  cursor: not-allowed;
}

.route-result-card {
  margin-top: 20px;
  padding: 18px;
  border-radius: 18px;
  background: #e7f1e9;
  color: #355847;
  font-weight: 700;
}
.map-panel {
  display: flex;
  flex-direction: column;
}
.map-wrap {
  position: relative;

  flex: 1;

  height: 100%;
}

.map-loading {
  position: absolute;
  inset: 0;
  z-index: 10;
  border-radius: 24px;
  background: linear-gradient(135deg, #dff6ff, #fff2d9);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: #2563eb;
  font-size: 20px;
  font-weight: 800;
}

.map-loading p {
  margin: 0;
  font-size: 14px;
  color: #64748b;
  font-weight: 600;
}

.map-cartoon {
  font-size: 54px;
  animation: mapFloat 1.6s ease-in-out infinite;
}
.spot-info {
  flex: 1;

  display: flex;

  flex-direction: column;

  justify-content: flex-start;
}

.spot-info h2 {
  font-size: 36px;

  margin-bottom: 18px;

  color: #1f2937;
}

.feature-text {
  font-size: 17px;

  line-height: 1.9;

  color: #4b5563;

  margin-bottom: 18px;
}

.spot-info p {
  margin-bottom: 10px;

  font-size: 16px;

  color: #374151;
}
.spot-info {
  flex: 1;
}

.spot-info h2 {
  font-size: 34px;
  margin-bottom: 16px;
  color: #1f2937;
}

.spot-info p {
  margin-bottom: 10px;
  font-size: 16px;
  color: #374151;
}

.feature-text {
  line-height: 1.9;
  color: #4b5563;
}
@keyframes mapFloat {
  0% {
    transform: translateY(0);
  }

  50% {
    transform: translateY(-8px);
  }

  100% {
    transform: translateY(0);
  }
}
.spot-detail {
  margin: 0 !important;
  display: flex !important;
  flex-direction: row !important;
  gap: 28px !important;
  align-items: flex-start !important;
  background: rgba(255,255,255,0.92) !important;
  border-radius: 30px !important;
  padding: 28px !important;
}

.spot-detail > .spot-photo {
  width: 320px !important;
  height: 220px !important;
  object-fit: cover !important;
  border-radius: 22px !important;
  flex-shrink: 0 !important;
}

.spot-detail > .spot-info {
  flex: 1 !important;
}

.spot-detail > .spot-info h2 {
  font-size: 34px !important;
  margin-bottom: 16px !important;
}

.spot-detail > .spot-info p {
  font-size: 16px !important;
  line-height: 1.9 !important;
  margin-bottom: 10px !important;
}
.selected-route-list {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin: 20px 0;
}

.map-wrap :deep(.city-spot-bubble) {
  width: min(220px, 48vw);
  padding: 4px 12px 4px 4px;
  color: #355847;
  font-size: 13px;
  overflow-wrap: anywhere;
}

.map-wrap :deep(.city-spot-bubble h3) {
  margin: 0 0 8px;
  font-size: 16px;
}

.map-wrap :deep(.city-spot-bubble img) {
  display: block;
  width: 100%;
  height: 84px;
  object-fit: cover;
  border-radius: 8px;
}

.map-wrap :deep(.city-spot-bubble p) {
  margin: 6px 0 0;
  line-height: 1.4;
}

.route-tag {
  padding: 10px 18px;
  border-radius: 999px;
  background: #496e5b;
  color: white;
  font-weight: 600;
}
.spot-selected {
  background: #496e5b !important;
  color: white !important;
  transform: scale(1.03);
  box-shadow: 0 4px 12px #214e3d26;
}
</style>
