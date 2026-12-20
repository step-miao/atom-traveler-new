<template>
  <div class="route-page">
    <div class="left-panel">
      <router-link to="/academic" class="back">← 返回首页</router-link>

      <h1>路线详情查询</h1>
      <p class="desc">
        输入起点和终点，选择候选地点后，系统将在右侧地图中绘制路线并输出路径长度。
      </p>

      <div class="section">
        <div class="query-heading">
          <h2>起点查询</h2>
          <button type="button" class="query-action" @click="searchStartCandidates">搜索起点</button>
        </div>
        <input v-model="startName" type="text" placeholder="请输入起点，例如：四川师范大学" @keyup.enter="searchStartCandidates" />

        <div v-if="startCandidates.length" class="candidate-picker">
          <label for="route-start-candidate">起点候选</label>
          <select id="route-start-candidate" v-model="startCandidateIndex" @change="selectStart(startCandidates[Number($event.target.value)])">
            <option value="" disabled>请选择起点</option>
            <option v-for="(poi, index) in startCandidates" :key="poi.id || index" :value="index">
              {{ poi.name }}{{ poi.address ? ' · ' + poi.address : '' }}
            </option>
          </select>
        </div>

        <div class="query-heading">
          <h2>终点查询</h2>
          <button type="button" class="query-action" @click="searchEndCandidates">搜索终点</button>
        </div>
        <input v-model="endName" type="text" placeholder="请输入终点，例如：成都东站" @keyup.enter="searchEndCandidates" />

        <div v-if="endCandidates.length" class="candidate-picker">
          <label for="route-end-candidate">终点候选</label>
          <select id="route-end-candidate" v-model="endCandidateIndex" @change="selectEnd(endCandidates[Number($event.target.value)])">
            <option value="" disabled>请选择终点</option>
            <option v-for="(poi, index) in endCandidates" :key="poi.id || index" :value="index">
              {{ poi.name }}{{ poi.address ? ' · ' + poi.address : '' }}
            </option>
          </select>
        </div>

        <div class="query-heading">
          <h2>执行路线查询</h2>
          <button class="main-btn query-action" @click="planRoute">规划路线</button>
        </div>
      </div>

      <div v-if="routeResult" class="result">
        <h3>查询结果</h3>

        <p><strong>起点：</strong>{{ routeResult.start.name }}</p>
        <p>经度：{{ formatLng(routeResult.start.lng) }}</p>
        <p>纬度：{{ formatLat(routeResult.start.lat) }}</p>

        <hr />

        <p><strong>终点：</strong>{{ routeResult.end.name }}</p>
        <p>经度：{{ formatLng(routeResult.end.lng) }}</p>
        <p>纬度：{{ formatLat(routeResult.end.lat) }}</p>

        <hr />

        <p>
          <strong>规划路径长度：</strong>
          {{ routeDistance }} km
        </p>
      </div>

        <div class="section">
        <div class="query-heading batch-heading">
          <h2>批量路线查询</h2>
          <button type="button" class="query-action" @click="batchSearch">批量查询</button>
          <button type="button" class="file-help-button" @click="fileHelpDialog.showModal()">查看输入/输出文件详情</button>
        </div>
        <dialog ref="fileHelpDialog" class="file-help-dialog" aria-labelledby="route-file-help-title">
          <h3 id="route-file-help-title">路线文件详情</h3>
          <h4>输入文件</h4>
          <ul>
            <li>仅支持 UTF-8 编码的 CSV 文件；首行为表头，必须包含且仅包含 <code>start</code>、<code>end</code> 两列（大小写敏感）。</li>
            <li><code>start</code> 填写起点名称或地址，<code>end</code> 填写终点名称或地址；每条数据行都必须同时填写，任一行不符合要求时整份文件会被拒绝。</li>
            <li>批量路线固定按驾车方式规划；同名地点优先采用高德搜索结果中的第一项。</li>
          </ul>
          <h4>输出文件</h4>
          <p>可导出 CSV 或 JSON，包含原始输入、匹配地点、坐标和路线结果：</p>
          <ul>
            <li><code>start_input</code>、<code>end_input</code>：输入的起点和终点</li>
            <li><code>start_name</code>、<code>end_name</code>：高德匹配到的地点名称</li>
            <li><code>start_lng</code>、<code>start_lat</code>、<code>end_lng</code>、<code>end_lat</code>：匹配地点坐标，分别包含 E/W 和 N/S 方向标记</li>
            <li><code>distance_km</code>：驾车路线距离（公里）</li>
          </ul>
          <form method="dialog"><button type="submit" class="file-help-button" autofocus>关闭</button></form>
        </dialog>

        <input type="file" accept=".csv,text/csv" @change="handleFileUpload" />


        <div v-if="fileName" class="file-result">
            已选择文件：{{ fileName }}
        </div>

        <select v-model="exportType" class="export-select">
            <option value="csv">导出 CSV</option>
            <option value="json">导出 JSON</option>
        </select>

        <button @click="exportResult">导出结果</button>
        </div>

        <div v-if="batchMessage" class="notice">
        {{ batchMessage }}
        </div>

        <div v-if="batchRouteResults.length > 0" class="result batch-table">
        <h3>批量路线查询结果</h3>

        <div class="table-header">
            <span>起点</span>
            <span>终点</span>
            <span>距离</span>
        </div>

        <div
            v-for="item in batchRouteResults"
            :key="item.start_input + item.end_input"
            class="table-row"
        >
            <span>{{ item.start_name }}</span>
            <span>{{ item.end_name }}</span>
            <span>{{ item.distance_km }} km</span>
        </div>
    </div>
    </div>

    <div class="right-map">
      <div id="route-map"></div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import {
  searchLocation,
  searchRoute
} from '../api/amap'
import Papa from 'papaparse'

const batchRouteList = ref([])
const fileHelpDialog = ref(null)
const batchRouteResults = ref([])
const batchMessage = ref('')
const exportType = ref('csv')
const startName = ref('')
const endName = ref('')

const startCandidates = ref([])
const endCandidates = ref([])
const startCandidateIndex = ref('')
const endCandidateIndex = ref('')

const selectedStart = ref(null)
const selectedEnd = ref(null)

const routeResult = ref(null)
const routeDistance = ref('')
const fileName = ref('')

let map = null
let startMarker = null
let endMarker = null
let routeLine = null

onMounted(() => {
  map = new AMap.Map('route-map', {
    zoom: 11,
    center: [104.066541, 30.572269]
  })
})

function formatLng(lng) {
  return `${Math.abs(lng)}°${lng >= 0 ? 'E' : 'W'}`
}

function formatLat(lat) {
  return `${Math.abs(lat)}°${lat >= 0 ? 'N' : 'S'}`
}

async function searchStartCandidates() {
  if (!startName.value) {
    alert('请输入起点')
    return
  }

  try {
    const data = await searchLocation(startName.value)

    if (data.pois && data.pois.length > 0) {
      startCandidateIndex.value = ''
      startCandidates.value = data.pois
    } else {
      startCandidates.value = []
      alert('未找到起点')
    }
  } catch (error) {
    console.error(error)
    alert('起点查询失败')
  }
}

async function searchEndCandidates() {
  if (!endName.value) {
    alert('请输入终点')
    return
  }

  try {
    const data = await searchLocation(endName.value)

    if (data.pois && data.pois.length > 0) {
      endCandidateIndex.value = ''
      endCandidates.value = data.pois
    } else {
      endCandidates.value = []
      alert('未找到终点')
    }
  } catch (error) {
    console.error(error)
    alert('终点查询失败')
  }
}

function selectStart(poi) {
  if (!poi) return
  selectedStart.value = parsePoi(poi)
  startName.value = poi.name
  startCandidates.value = []
  showSinglePoint(selectedStart.value.lng, selectedStart.value.lat, '起点')
}

function selectEnd(poi) {
  if (!poi) return
  selectedEnd.value = parsePoi(poi)
  endName.value = poi.name
  endCandidates.value = []
  showSinglePoint(selectedEnd.value.lng, selectedEnd.value.lat, '终点')
}

function parsePoi(poi) {
  const location = poi.location.split(',')

  return {
    name: poi.name,
    address: poi.address,
    lng: Number(location[0]),
    lat: Number(location[1])
  }
}

async function planRoute() {
  if (!selectedStart.value || !selectedEnd.value) {
    alert('请先分别选择起点和终点')
    return
  }

  const start = selectedStart.value
  const end = selectedEnd.value

  routeResult.value = {
    start,
    end
  }

  try {
    const origin = `${start.lng},${start.lat}`
    const destination = `${end.lng},${end.lat}`

    const routeData = await searchRoute(origin, destination, 'driving')
    const pathInfo = routeData.route?.paths?.[0] ?? routeData.data?.paths?.[0] ?? routeData.paths?.[0]
    if (pathInfo) {

      routeDistance.value = (Number(pathInfo.distance) / 1000).toFixed(2)

      showRoutePoints(start.lng, start.lat, end.lng, end.lat)
      drawRouteLine(pathInfo.steps)
    } else {
      alert(routeData.info || routeData.errmsg || '未查询到可用路线，请检查起终点是否可规划。')
    }
  } catch (error) {
    console.error(error)
    alert(error.response?.data?.message || error.message || '路线规划失败，请检查后端服务和高德 Key。')
  }
}

function showSinglePoint(lng, lat, title) {
  const tempMarker = new AMap.Marker({
    position: [lng, lat],
    title
  })

  map.add(tempMarker)
  map.setZoomAndCenter(15, [lng, lat])
}

function showRoutePoints(startLng, startLat, endLng, endLat) {
  if (startMarker) {
    map.remove(startMarker)
  }

  if (endMarker) {
    map.remove(endMarker)
  }

  startMarker = new AMap.Marker({
    position: [startLng, startLat],
    title: '起点',
    label: {
      content: '起点',
      direction: 'top'
    }
  })

  endMarker = new AMap.Marker({
    position: [endLng, endLat],
    title: '终点',
    label: {
      content: '终点',
      direction: 'top'
    }
  })

  map.add([startMarker, endMarker])
}

function drawRouteLine(steps) {
  if (routeLine) {
    map.remove(routeLine)
  }

  const path = []

  steps.forEach(step => {
    const points = step.polyline.split(';')

    points.forEach(point => {
      const [lng, lat] = point.split(',').map(Number)
      path.push([lng, lat])
    })
  })

  routeLine = new AMap.Polyline({
  path,
  strokeColor: '#ff0000',
  strokeWeight: 6,
  strokeOpacity: 0.9,
  lineJoin: 'round',
  lineCap: 'round'
  })

  map.add(routeLine)
  const startCircle = new AMap.CircleMarker({
  center: path[0],
  radius: 8,
  strokeColor: '#ffffff',
  strokeWeight: 3,
  fillColor: '#22c55e',
  fillOpacity: 1,
  zIndex: 200
})

const endCircle = new AMap.CircleMarker({
  center: path[path.length - 1],
  radius: 8,
  strokeColor: '#ffffff',
  strokeWeight: 3,
  fillColor: '#ef4444',
  fillOpacity: 1,
  zIndex: 200
})

map.add([startCircle, endCircle])
  map.setFitView([startMarker, endMarker, routeLine])
}

function handleFileUpload(event) {
  const file = event.target.files[0]

  if (!file) return

  batchRouteList.value = []
  batchRouteResults.value = []
  batchMessage.value = ''
  fileName.value = file.name
  if (!file.name.toLowerCase().endsWith('.csv')) {
    batchMessage.value = '文件格式不符合要求：请上传 CSV 文件。'
    event.target.value = ''
    return
  }

  Papa.parse(file, {
    header: true,
    skipEmptyLines: true,
    complete: (result) => {
      const headers = result.meta.fields ?? []
      if (result.errors.length || headers.length !== 2 || !headers.includes('start') || !headers.includes('end')) {
        batchMessage.value = '文件格式不符合要求：CSV 首行必须且只能包含 start、end 两列。'
        return
      }
      const rows = result.data.map(row => ({ start: String(row.start ?? '').trim(), end: String(row.end ?? '').trim() }))
      const invalidRow = rows.findIndex(row => !row.start || !row.end)
      if (invalidRow !== -1) {
        batchMessage.value = `文件第 ${invalidRow + 2} 行缺少起点或终点；请补齐后重新上传。`
        return
      }
      batchRouteList.value = rows
      const skippedRows = result.data.length - batchRouteList.value.length
      if (batchRouteList.value.length === 0) {
        batchMessage.value = '文件中没有有效路线；请确保每行的 start 和 end 都有内容。'
      } else if (skippedRows > 0) {
        batchMessage.value = `已读取 ${batchRouteList.value.length} 条路线，忽略 ${skippedRows} 行空起点或终点的数据。`
      }
    }
  })
}

async function batchSearch() {
  if (batchRouteList.value.length === 0) {
    alert('请先上传路线文件，文件中需要包含 start 和 end 两列')
    return
  }

  batchRouteResults.value = []
  batchMessage.value = ''

  for (const item of batchRouteList.value) {
    try {
      const startData = await searchLocation(item.start)
      const endData = await searchLocation(item.end)

      if (!startData.pois || startData.pois.length === 0) {
        batchRouteResults.value.push({
          start_input: item.start,
          end_input: item.end,
          start_name: '未找到起点',
          end_name: '',
          start_lng: '',
          start_lat: '',
          end_lng: '',
          end_lat: '',
          distance_km: '',
        })
        continue
      }

      if (!endData.pois || endData.pois.length === 0) {
        batchRouteResults.value.push({
          start_input: item.start,
          end_input: item.end,
          start_name: '',
          end_name: '未找到终点',
          start_lng: '',
          start_lat: '',
          end_lng: '',
          end_lat: '',
          distance_km: '',
        })
        continue
      }

      const startPoi = startData.pois[0]
      const endPoi = endData.pois[0]

      const [startLng, startLat] = startPoi.location.split(',').map(Number)
      const [endLng, endLat] = endPoi.location.split(',').map(Number)

      const routeData = await searchRoute(
        `${startLng},${startLat}`,
        `${endLng},${endLat}`,
        'driving'
      )

      let distanceKm = ''

      const pathInfo = routeData.route?.paths?.[0] ?? routeData.data?.paths?.[0]
      if (pathInfo) {
        distanceKm = (Number(pathInfo.distance) / 1000).toFixed(2)
      }

      batchRouteResults.value.push({
        start_input: item.start,
        end_input: item.end,
        start_name: startPoi.name,
        end_name: endPoi.name,
        start_lng: formatLng(startLng),
        start_lat: formatLat(startLat),
        end_lng: formatLng(endLng),
        end_lat: formatLat(endLat),
        distance_km: distanceKm,
      })
    } catch (error) {
      batchRouteResults.value.push({
        start_input: item.start,
        end_input: item.end,
        start_name: '查询失败',
        end_name: '查询失败',
        start_lng: '',
        start_lat: '',
        end_lng: '',
        end_lat: '',
        distance_km: '',
      })
    }
  }

  batchMessage.value = `批量路线查询完成，共处理 ${batchRouteResults.value.length} 条路线数据。`
}

function exportResult() {
  if (batchRouteResults.value.length === 0) {
    alert('暂无可导出的结果')
    return
  }

  if (exportType.value === 'csv') {
    exportCSV()
  } else {
    exportJSON()
  }

  alert(`导出成功，文件格式为 ${exportType.value.toUpperCase()}，内容包含起终点匹配信息、经纬度和路径长度。`)
}

function exportCSV() {
  const fields = ['start_input', 'end_input', 'start_name', 'end_name', 'start_lng', 'start_lat', 'end_lng', 'end_lat', 'distance_km']
  const csv = Papa.unparse({ fields, data: batchRouteResults.value.map(item => fields.map(field => item[field] ?? '')) })
  downloadFile(csv, 'route_detail_result.csv', 'text/csv;charset=utf-8;')
}

function exportJSON() {
  const fields = ['start_input', 'end_input', 'start_name', 'end_name', 'start_lng', 'start_lat', 'end_lng', 'end_lat', 'distance_km']
  const data = batchRouteResults.value.map(item => Object.fromEntries(fields.map(field => [field, item[field] ?? ''])))
  const json = JSON.stringify(data, null, 2)
  downloadFile(json, 'route_detail_result.json', 'application/json;charset=utf-8;')
}

function downloadFile(content, fileName, type) {
  const blob = new Blob([content], { type })
  const url = URL.createObjectURL(blob)

  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)

  URL.revokeObjectURL(url)
}

</script>

<style scoped>
.route-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 3fr);
  align-content: start;
  gap: 20px;
  min-height: 100vh;
  padding: clamp(16px, 3vw, 28px);
  background-color: #f5f7fb;
}

.left-panel {
  min-width: 0;
}

.right-map {
  display: flex;
  flex-direction: column;
  min-width: 0;
  contain: size;
  padding: clamp(12px, 2vw, 20px);
  background: white;
  border: 1px solid #e5e7eb;
  border-radius: 16px;
}

#route-map {
  width: 100%;
  flex: 1;
  min-height: 0;
  border-radius: 12px;
  overflow: hidden;
}

@media (max-width: 760px) {
  .route-page {
    grid-template-columns: minmax(0, 1fr);
  }

  .right-map {
    contain: none;
  }

  #route-map {
    flex: none;
    height: clamp(320px, 60vh, 640px);
  }
}

.back {
  display: inline-block;
  margin-bottom: 22px;
  color: #2563eb;
  text-decoration: none;
}

h1 {
  color: #1f2937;
  margin-bottom: 12px;
  font-size: 2rem;
  line-height: 1.2;
  font-weight: 700;
}

.desc {
  color: #666;
  margin-bottom: 24px;
  line-height: 1.6;
  font-size: 1rem;
}

.section,
.result {
  background: white;
  padding: 22px;
  border-radius: 12px;
  margin-bottom: 20px;
  box-shadow: 0 2px 10px rgba(0,0,0,0.06);
}

.section h2,
.result h3,
.candidate-list h3 {
  color: #2563eb;
  margin-bottom: 16px;
  font-size: 1.25rem;
  line-height: 1.3;
  font-weight: 700;
}

input {
  width: 100%;
  padding: 12px;
  margin-bottom: 14px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  font-size: 15px;
}

button {
  width: 100%;
  padding: 12px 20px;
  background-color: #2563eb;
  color: white;
  border: none;
  border-radius: 8px;
  cursor: pointer;
  margin-bottom: 14px;
  font: inherit;
  font-size: 0.875rem;
}

.query-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.query-heading h2 {
  flex: 1;
  margin: 0;
  font-size: 1.25rem;
}

button.query-action {
  width: auto;
  flex: 0 0 auto;
  margin: 0;
  padding: 8px 12px;
  white-space: nowrap;
}

.batch-heading {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
}

.batch-heading .file-help-button {
  grid-column: 1 / -1;
  justify-self: start;
}

.query-heading .file-help-button {
  width: auto;
  margin: 0;
  padding: 3px 8px;
  border: 1px solid #a8aeb8;
  border-radius: 4px;
  background: #f3f4f6;
  color: #1f2937;
  font-size: 13px;
}

.query-heading .file-help-button:hover {
  background: #e5e7eb;
}

.file-help-dialog {
  box-sizing: border-box;
  width: min(640px, calc(100% - 32px));
  max-height: min(80vh, 720px);
  overflow-y: auto;
  padding: 28px 30px;
  border: 1px solid #e5e7eb;
  border-radius: 16px;
  background: #fff;
  color: #111827;
  font-size: 16px;
  line-height: 1.6;
  box-shadow: 0 20px 60px rgb(15 23 42 / 18%);
}

.file-help-dialog h3 {
  margin: 0 0 8px;
  color: #111827;
  font-size: 20px;
}

.file-help-dialog h4 {
  margin: 8px 0 2px;
  color: #111827;
  font-size: 17px;
}

.file-help-dialog p {
  margin: 2px 0 4px;
}

.file-help-dialog li {
  padding-left: 2px;
}

.file-help-dialog::backdrop {
  background: rgb(31 41 55 / 45%);
}

.file-help-dialog ul {
  padding-inline-start: 20px;
  margin: 0 0 10px;
}

.file-help-dialog form {
  margin-top: 14px;
}

.file-help-dialog form .file-help-button {
  width: auto;
  margin: 0;
  padding: 4px 10px;
  border: 1px solid #cbd5e1;
  border-radius: 5px;
  background: #f8fafc;
  color: #1f2937;
  font-size: 14px;
}

.file-help-dialog form .file-help-button:hover {
  background: #e2e8f0;
}

button:hover {
  background-color: #1d4ed8;
}

.main-btn {
  margin-top: 6px;
}

.candidate-picker {
  min-width: 0;
  margin-bottom: 16px;
}

.candidate-picker label {
  display: block;
  margin-bottom: 6px;
  font-weight: 600;
  font-size: 0.875rem;
}

.candidate-picker select {
  width: 100%;
  padding: 10px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
  font: inherit;
  font-size: 0.9375rem;
}

.candidate-list {
  background: #f8fbff;
  padding: 14px;
  border-radius: 10px;
  margin-bottom: 18px;
  max-height: 220px;
  overflow-y: auto;
  border: 1px solid #dbeafe;
}

.candidate-item {
  padding: 10px;
  border-radius: 8px;
  margin-bottom: 8px;
  cursor: pointer;
  background-color: white;
  transition: 0.2s;
}

.candidate-item:hover {
  background-color: #eff6ff;
}

.candidate-item strong {
  color: #2563eb;
}

.candidate-item p {
  margin-top: 6px;
  color: #666;
  font-size: 13px;
  line-height: 1.4;
}

.result p {
  margin-bottom: 8px;
  color: #333;
}

hr {
  margin: 16px 0;
  border: none;
  border-top: 1px solid #e5e7eb;
}

.file-result {
  margin-top: 12px;
  color: #555;
}
.export-select {
  width: 100%;
  padding: 12px;
  margin: 14px 0;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
}

.notice {
  background-color: #ecfdf5;
  color: #047857;
  padding: 14px;
  border-radius: 10px;
  margin-bottom: 18px;
  border: 1px solid #a7f3d0;
}

.export-info {
  background-color: #f8fbff;
}

.export-info p {
  margin-bottom: 8px;
  color: #333;
  line-height: 1.5;
}

.batch-table {
  max-height: 360px;
  overflow-y: auto;
}

.table-header,
.table-row {
  display: grid;
  grid-template-columns: 1fr 1fr 0.8fr 0.8fr;
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px solid #e5e7eb;
  font-size: 13px;
}

.table-header {
  font-weight: bold;
  color: #2563eb;
}

.table-row {
  color: #333;
}
</style>
