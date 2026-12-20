<template>
  <div class="plan-page">
    <div class="left-panel">
      <router-link to="/academic" class="back">← 返回首页</router-link>

      <h1>移动轨迹生成</h1>
      <p class="desc">
        输入起点和终点的经纬度坐标并选择出行方式，系统将生成移动路线并在右侧地图展示。
      </p>

      <div class="section">
        <div class="query-heading">
          <h2>单条移动轨迹生成</h2>
        </div>
        <label class="travel-mode-label" for="route-travel-mode">出行方式</label>
        <select id="route-travel-mode" v-model="travelMode" class="travel-mode-select">
          <option value="driving">驾车</option>
          <option value="walking">步行</option>
          <option value="cycling">骑自行车</option>
        </select>
        <button class="coordinate-plan-button" @click="planRoute">生成轨迹</button>

        <div class="coord-grid">
          <div class="coord-heading">起点经纬度输入</div>
          <div class="coord-cell">
            <label for="startLng">起点经度</label>
            <input id="startLng" v-model="startLng" type="number" placeholder="104.066541" />
            <select v-model="startLngDir" aria-label="起点经度方向">
              <option value="E">东经 E</option>
              <option value="W">西经 W</option>
            </select>
          </div>

          <div class="coord-cell">
            <label for="startLat">起点纬度</label>
            <input id="startLat" v-model="startLat" type="number" placeholder="30.572269" />
            <select v-model="startLatDir" aria-label="起点纬度方向">
              <option value="N">北纬 N</option>
              <option value="S">南纬 S</option>
            </select>
          </div>

          <div class="coord-heading">终点经纬度输入</div>
          <div class="coord-cell">
            <label for="endLng">终点经度</label>
            <input id="endLng" v-model="endLng" type="number" placeholder="104.141000" />
            <select v-model="endLngDir" aria-label="终点经度方向">
              <option value="E">东经 E</option>
              <option value="W">西经 W</option>
            </select>
          </div>

          <div class="coord-cell">
            <label for="endLat">终点纬度</label>
            <input id="endLat" v-model="endLat" type="number" placeholder="30.631000" />
            <select v-model="endLatDir" aria-label="终点纬度方向">
              <option value="N">北纬 N</option>
              <option value="S">南纬 S</option>
            </select>
          </div>

        </div>
      </div>

      <div v-if="planResult" class="result">
        <h3>轨迹生成结果</h3>

        <p><strong>起点经度：</strong>{{ formatLng(planResult.start.lng) }}</p>
        <p><strong>起点纬度：</strong>{{ formatLat(planResult.start.lat) }}</p>

        <hr />

        <p><strong>终点经度：</strong>{{ formatLng(planResult.end.lng) }}</p>
        <p><strong>终点纬度：</strong>{{ formatLat(planResult.end.lat) }}</p>

        <hr />

        <p><strong>路径长度：</strong>{{ planResult.distance }} km</p>
        <p><strong>预计耗时：</strong>{{ planResult.duration }} 分钟</p>
      </div>
    <div v-if="minutePoints.length > 0" class="result minute-table">
    <h3>每分钟路径点</h3>

    <div class="table-header">
        <span>时间</span>
        <span>经度</span>
        <span>纬度</span>
    </div>

    <div
        v-for="point in minutePoints"
        :key="point.minute"
        class="table-row"
    >
        <span>第 {{ point.minute }} 分钟</span>
        <span>{{ formatLng(point.lng) }}</span>
        <span>{{ formatLat(point.lat) }}</span>
    </div>
    </div>

      <div class="section">
        <div class="query-heading batch-heading">
          <h2>批量移动轨迹生成</h2>
          <button type="button" class="query-action" @click="batchPlan">批量生成</button>
          <button type="button" class="file-help-button" @click="fileHelpDialog.showModal()">查看输入/输出文件详情</button>
        </div>

        <dialog ref="fileHelpDialog" class="file-help-dialog" aria-labelledby="route-plan-file-title">
          <h3 id="route-plan-file-title">输入/输出文件详情</h3>
          <h4>输入文件</h4>
          <p>上传 UTF-8 编码的 <code>.csv</code> 文件。首行必须是字段名，之后每行表示一条路线；字段名需完全匹配且不可留空。坐标填写十进制度数，不要在数值中附加方向字母。</p>
          <p>字段顺序不限，必需包含以下 8 列：</p>
          <ul>
            <li><code>start_lng</code>：起点经度绝对值，范围 0–180；<code>start_lng_dir</code>：方向，填写 <code>E</code>（东经）或 <code>W</code>（西经）。</li>
            <li><code>start_lat</code>：起点纬度绝对值，范围 0–90；<code>start_lat_dir</code>：方向，填写 <code>N</code>（北纬）或 <code>S</code>（南纬）。</li>
            <li><code>end_lng</code>：终点经度绝对值，范围 0–180；<code>end_lng_dir</code>：填写 <code>E</code> 或 <code>W</code>。</li>
            <li><code>end_lat</code>：终点纬度绝对值，范围 0–90；<code>end_lat_dir</code>：填写 <code>N</code> 或 <code>S</code>。</li>
          </ul>
          <p>示例表头：<code>start_lng,start_lng_dir,start_lat,start_lat_dir,end_lng,end_lng_dir,end_lat,end_lat_dir</code></p>
          <p>示例数据：<code>104.066541,E,30.572269,N,104.141000,E,30.631000,N</code>。一行一条路线，空行会忽略；缺少必需字段的行不会进入批量计算。</p>
          <h4>输出文件</h4>
          <p>选择 CSV 时，每行代表路线中的一个逐分钟轨迹点，列定义如下：</p>
          <ul>
            <li><code>track_id</code>：路线序号，对应上传文件中的有效路线顺序。</li>
            <li><code>time</code>：轨迹点对应的经过时间，格式为 <code>HH:mm</code>；这是路线内时间，不是实际出发时刻。</li>
            <li><code>longitude</code>、<code>latitude</code>：该轨迹点经纬度，包含方向字母，例如 <code>104.06°E</code>、<code>30.57°N</code>。</li>
            <li><code>minute</code>：从路线开始计算的分钟数，从 0 开始。</li>
          </ul>
          <p>普通和批量路线均使用页面选择的出行方式（驾车、步行或骑自行车）。选择 JSON 时，每个数组元素代表一条路线：<code>id</code> 为路线序号，<code>start_longitude</code>、<code>start_latitude</code>、<code>end_longitude</code>、<code>end_latitude</code> 为带方向的起终点坐标，<code>distance_km</code> 为路线距离（公里），<code>duration_min</code> 为预计时间（分钟），<code>minute_path</code> 为逐分钟轨迹点数组（包含 <code>minute</code>、<code>lng</code>、<code>lat</code>）。规划失败的路线保留在 JSON 中，距离和时间为空，轨迹数组为空。</p>
          <p>CSV 文件只展开逐分钟轨迹点，不包含路线汇总距离和预计时间；如需完整路线汇总，请导出 JSON。</p>
          <form method="dialog"><button type="submit" class="file-help-button" autofocus>关闭</button></form>
        </dialog>

        <label class="travel-mode-label" for="batch-route-travel-mode">批量路线出行方式</label>
        <select id="batch-route-travel-mode" v-model="travelMode" class="travel-mode-select">
          <option value="driving">驾车</option>
          <option value="walking">步行</option>
          <option value="cycling">骑自行车</option>
        </select>

        <input type="file" accept=".csv" @change="handleFileUpload" />

        <div v-if="fileName" class="file-result">
          已选择文件：{{ fileName }}
        </div>
        <select v-model="exportType" class="export-select">
          <option value="csv">导出 CSV</option>
          <option value="json">导出 JSON</option>
        </select>

        <button @click="exportResult">导出结果</button>
      </div>
    </div>

    <div class="right-map">
      <div id="plan-map"></div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import Papa from 'papaparse'
import { searchRoute } from '../api/amap'

const minutePoints = ref([])

const startLng = ref('')
const startLat = ref('')
const endLng = ref('')
const endLat = ref('')

const startLngDir = ref('E')
const startLatDir = ref('N')
const endLngDir = ref('E')
const endLatDir = ref('N')
const travelMode = ref('driving')
const travelModeNames = { driving: '驾车', walking: '步行', cycling: '骑自行车' }

const planResult = ref(null)
const fileName = ref('')
const batchPlanList = ref([])
const batchPlanResults = ref([])
const batchMessage = ref('')
const exportType = ref('csv')
const fileHelpDialog = ref(null)

let map = null
let startMarker = null
let endMarker = null
let routeLine = null
let startCircle = null
let endCircle = null

onMounted(() => {
  map = new AMap.Map('plan-map', {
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

function convertCoordinate(value, direction) {
  const number = Math.abs(Number(value))

  if (direction === 'W' || direction === 'S') {
    return -number
  }

  return number
}

async function planRoute() {
  const coordinateFields = [
    { label: '起点经度', value: startLng.value, max: 180 },
    { label: '起点纬度', value: startLat.value, max: 90 },
    { label: '终点经度', value: endLng.value, max: 180 },
    { label: '终点纬度', value: endLat.value, max: 90 },
  ]
  for (const field of coordinateFields) {
    const rawValue = String(field.value ?? '').trim()
    if (!rawValue) {
      alert(`${field.label}不能为空，请输入 0–${field.max} 之间的数值。`)
      return
    }
    const magnitude = Number(rawValue)
    if (!Number.isFinite(magnitude) || magnitude < 0 || magnitude > field.max) {
      alert(`${field.label}不合法：请输入 0–${field.max} 之间的数值，并通过方向下拉框选择东西经或南北纬。`)
      return
    }
  }

  const sLng = convertCoordinate(startLng.value, startLngDir.value)
  const sLat = convertCoordinate(startLat.value, startLatDir.value)
  const eLng = convertCoordinate(endLng.value, endLngDir.value)
  const eLat = convertCoordinate(endLat.value, endLatDir.value)

  try {
    const origin = `${sLng},${sLat}`
    const destination = `${eLng},${eLat}`

    const routeData = await searchRoute(origin, destination, travelMode.value)

    const pathInfo = routeData.route?.paths?.[0] ?? routeData.data?.paths?.[0] ?? routeData.paths?.[0]
    if (pathInfo) {

      planResult.value = {
        start: {
          lng: sLng,
          lat: sLat
        },
        end: {
          lng: eLng,
          lat: eLat
        },
        distance: (Number(pathInfo.distance) / 1000).toFixed(2),
        duration: Math.ceil(Number(pathInfo.duration) / 60)
      }

      showRoutePoints(sLng, sLat, eLng, eLat)
      drawRouteLine(pathInfo.steps)
    } else {
      alert('未查询到可用路线')
    }
  } catch (error) {
    const message = error.response?.data?.message || error.message || '未知错误'
    batchMessage.value = `路线规划失败：${message}`
    alert(`路线规划失败：${message}`)
  }
}

function showRoutePoints(sLng, sLat, eLng, eLat) {
  if (startMarker) map.remove(startMarker)
  if (endMarker) map.remove(endMarker)

  startMarker = new AMap.Marker({
    position: [sLng, sLat],
    title: '起点',
    label: {
      content: '起点',
      direction: 'top'
    }
  })

  endMarker = new AMap.Marker({
    position: [eLng, eLat],
    title: '终点',
    label: {
      content: '终点',
      direction: 'top'
    }
  })

  map.add([startMarker, endMarker])
}

function drawRouteLine(steps) {
  if (routeLine) map.remove(routeLine)
  if (startCircle) map.remove(startCircle)
  if (endCircle) map.remove(endCircle)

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

  startCircle = new AMap.CircleMarker({
    center: path[0],
    radius: 8,
    strokeColor: '#ffffff',
    strokeWeight: 3,
    fillColor: '#22c55e',
    fillOpacity: 1,
    zIndex: 200
  })

  endCircle = new AMap.CircleMarker({
    center: path[path.length - 1],
    radius: 8,
    strokeColor: '#ffffff',
    strokeWeight: 3,
    fillColor: '#ef4444',
    fillOpacity: 1,
    zIndex: 200
  })
  const durationMinutes = Number(planResult.value.duration)
  minutePoints.value = generateMinutePoints(path, durationMinutes)
  map.add([routeLine, startCircle, endCircle])
  map.setFitView([routeLine, startMarker, endMarker])
}



function handleFileUpload(event) {
  const file = event.target.files[0]

  if (!file) return

  fileName.value = file.name

  Papa.parse(file, {
    header: true,
    skipEmptyLines: true,
    complete: (result) => {
      batchPlanList.value = result.data
        .filter(row =>
          row.start_lng &&
          row.start_lng_dir &&
          row.start_lat &&
          row.start_lat_dir &&
          row.end_lng &&
          row.end_lng_dir &&
          row.end_lat &&
          row.end_lat_dir
        )
        .map(row => ({
          start_lng: row.start_lng,
          start_lng_dir: row.start_lng_dir,
          start_lat: row.start_lat,
          start_lat_dir: row.start_lat_dir,
          end_lng: row.end_lng,
          end_lng_dir: row.end_lng_dir,
          end_lat: row.end_lat,
          end_lat_dir: row.end_lat_dir
        }))
    }
  })
}

async function batchPlan() {
  if (batchPlanList.value.length === 0) {
    alert('请先上传路线规划 CSV 文件')
    return
  }

  batchPlanResults.value = []
  batchMessage.value = ''

  for (let i = 0; i < batchPlanList.value.length; i++) {
    const item = batchPlanList.value[i]

    try {
      const sLng = convertCoordinate(item.start_lng, item.start_lng_dir)
      const sLat = convertCoordinate(item.start_lat, item.start_lat_dir)
      const eLng = convertCoordinate(item.end_lng, item.end_lng_dir)
      const eLat = convertCoordinate(item.end_lat, item.end_lat_dir)

      const origin = `${sLng},${sLat}`
      const destination = `${eLng},${eLat}`

      const routeData = await searchRoute(origin, destination, travelMode.value)
      const pathInfo = routeData.route?.paths?.[0] ?? routeData.data?.paths?.[0] ?? routeData.paths?.[0]
      if (pathInfo) {
        const path = getRoutePath(pathInfo.steps ?? [])
        const durationSeconds = Number(pathInfo.duration ?? pathInfo.cost?.duration)
        const durationMin = Number.isFinite(durationSeconds) ? Math.ceil(durationSeconds / 60) : 0
        const minutePath = generateMinutePoints(path, durationMin)

        batchPlanResults.value.push({
          id: i + 1,
          start_longitude: formatLng(sLng),
          start_latitude: formatLat(sLat),
          end_longitude: formatLng(eLng),
          end_latitude: formatLat(eLat),
          distance_km: (Number(pathInfo.distance) / 1000).toFixed(2),
          duration_min: durationMin || '',
          minute_path: minutePath,
          error: minutePath.length ? '' : '高德已返回路线，但未提供可用轨迹点'
        })
      } else {
        batchPlanResults.value.push({
          id: i + 1,
          start_longitude: formatLng(sLng),
          start_latitude: formatLat(sLat),
          end_longitude: formatLng(eLng),
          end_latitude: formatLat(eLat),
          distance_km: '',
          duration_min: '',
          minute_path: [],
          error: routeData.info || routeData.errmsg || '高德没有返回路线方案'
        })
      }
    } catch (error) {
      batchPlanResults.value.push({
        id: i + 1,
        start_longitude: formatLng(convertCoordinate(item.start_lng, item.start_lng_dir)),
        start_latitude: formatLat(convertCoordinate(item.start_lat, item.start_lat_dir)),
        end_longitude: formatLng(convertCoordinate(item.end_lng, item.end_lng_dir)),
        end_latitude: formatLat(convertCoordinate(item.end_lat, item.end_lat_dir)),
        distance_km: '',
        duration_min: '',
        minute_path: [],
        error: error.response?.data?.message || error.message || '路线规划失败'
      })
    }
  }

  batchMessage.value = `批量路线规划完成，共处理 ${batchPlanResults.value.length} 条路线数据。`
  alert(`批量路线规划完成，共处理 ${batchPlanResults.value.length} 条路线数据。`)
}

function getRoutePath(steps) {
  const path = []

  steps.forEach(step => {
    const points = step.polyline.split(';')

    points.forEach(point => {
      const [lng, lat] = point.split(',').map(Number)
      path.push([lng, lat])
    })
  })

  return path
}

function generateMinutePoints(path, durationMinutes) {
  const result = []

  if (path.length < 2 || durationMinutes <= 0) {
    return result
  }

  const totalDistance = calculatePathDistance(path)

  for (let minute = 0; minute <= durationMinutes; minute++) {
    const targetDistance = totalDistance * (minute / durationMinutes)
    const point = getPointByDistance(path, targetDistance)

    result.push({
      minute,
      lng: point[0],
      lat: point[1]
    })
  }

  return result
}

function calculatePathDistance(path) {
  let total = 0

  for (let i = 0; i < path.length - 1; i++) {
    total += AMap.GeometryUtil.distance(path[i], path[i + 1])
  }

  return total
}

function getPointByDistance(path, targetDistance) {
  let currentDistance = 0

  for (let i = 0; i < path.length - 1; i++) {
    const start = path[i]
    const end = path[i + 1]

    const segmentDistance = AMap.GeometryUtil.distance(start, end)

    if (currentDistance + segmentDistance >= targetDistance) {
      const ratio = (targetDistance - currentDistance) / segmentDistance

      const lng = start[0] + (end[0] - start[0]) * ratio
      const lat = start[1] + (end[1] - start[1]) * ratio

      return [
        Number(lng.toFixed(6)),
        Number(lat.toFixed(6))
      ]
    }

    currentDistance += segmentDistance
  }

  return path[path.length - 1]
}

function exportResult() {
  if (batchPlanResults.value.length === 0) {
    alert('暂无可导出的结果')
    return
  }

  if (exportType.value === 'csv') {
    exportCSV()
  } else {
    exportJSON()
  }

  alert(`导出成功，文件格式为 ${exportType.value.toUpperCase()}，内容包含起终点经纬度、路径长度、预计耗时和每分钟路径点。`)
}

function getExportData() {
  const rows = []

  batchPlanResults.value.forEach(item => {
    const points = item.minute_path ?? []
    if (points.length === 0) {
      rows.push({
        track_id: item.id,
        time: '',
        longitude: '',
        latitude: '',
        minute: ''
      })
      return
    }

    points.forEach(point => {
      rows.push({
        track_id: item.id,
        time: formatMinuteTime(point.minute),
        longitude: formatLng(point.lng),
        latitude: formatLat(point.lat),
        minute: point.minute
      })
    })
  })

  return rows
}

function formatMinuteTime(minute) {
  const hour = Math.floor(minute / 60)
  const min = minute % 60

  return `${String(hour).padStart(2, '0')}:${String(min).padStart(2, '0')}`
}

function exportCSV() {
  const csv = Papa.unparse(getExportData())
  downloadFile(csv, `route_plan_${travelModeNames[travelMode.value]}_result.csv`, 'text/csv;charset=utf-8;')
}

function exportJSON() {
  const json = JSON.stringify(batchPlanResults.value, null, 2)
  downloadFile(json, `route_plan_${travelModeNames[travelMode.value]}_result.json`, 'application/json;charset=utf-8;')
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
.plan-page {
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

.coord-grid,
.coord-cell {
  display: grid;
  gap: 10px;
}

.coord-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin-bottom: 14px;
}

.coord-heading {
  grid-column: 1 / -1;
  font-weight: 600;
}

.travel-mode-label {
  display: block;
  margin: 0 0 6px;
  color: #2563eb;
  font-weight: 600;
}

.travel-mode-select {
  box-sizing: border-box;
  width: 100%;
  margin-bottom: 14px;
  padding: 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
  font: inherit;
}

.coord-cell {
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 4px;
}

.coord-cell label {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
}

.coord-cell input {
  margin-bottom: 0;
  padding-inline: 6px;
}

.coord-cell input,
.coord-cell select {
  box-sizing: border-box;
  min-width: 0;
  width: 100%;
}

.coord-cell select {
  padding: 8px 2px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  font-size: 14px;
  background-color: white;
}

.minute-table {
  max-height: 360px;
  overflow-y: auto;
}

.table-header,
.table-row {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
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

#plan-map {
  width: 100%;
  flex: 1;
  min-height: 0;
  border-radius: 12px;
  overflow: hidden;
}

@media (max-width: 760px) {
  .plan-page {
    grid-template-columns: minmax(0, 1fr);
  }

  .right-map {
    contain: none;
  }

  #plan-map {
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
}

.desc {
  color: #666;
  margin-bottom: 24px;
  line-height: 1.6;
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
.result h3 {
  color: #2563eb;
  margin-bottom: 16px;
  font-size: 1.25rem;
  line-height: 1.3;
  font-weight: 700;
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
  margin: 0 0 0 auto;
  padding: 8px 12px;
  white-space: nowrap;
}

.query-heading + .coord-grid {
  margin-top: 8px;
}

.query-heading + .coord-grid + button {
  margin-top: 4px;
}

.batch-heading {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
}

.batch-heading .file-help-button {
  grid-column: 1 / -1;
  justify-self: start;
}

.file-help-button {
  width: auto;
  padding: 3px 8px;
  border: 1px solid #a8aeb8;
  border-radius: 4px;
  background: #f3f4f6;
  color: #1f2937;
  font-size: 13px;
}

.file-help-button:hover {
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
  background: white;
  color: #111827;
  font-size: 16px;
  line-height: 1.6;
}

.file-help-dialog::backdrop {
  background: rgb(31 41 55 / 45%);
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
}

button:hover {
  background-color: #1d4ed8;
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

.format-info,
.export-info {
  background-color: #f8fbff;
}

.format-info p,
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
  grid-template-columns: 1.4fr 1.4fr 0.8fr 0.8fr;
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
