<template>
  <div class="analysis-page">
    <main class="left-panel">
      <router-link to="/academic" class="back">← 返回首页</router-link>
      <h1>用户路径分析</h1>
      <p class="desc">上传模块五导出的轨迹，补充出行时段的逐小时天气；系统识别停留位置并查询附近地点，再分析可能的活动与出行规律。请仅分析已获授权的轨迹数据。</p>

      <section class="section weather-section">
        <h2>出行天气（逐小时）</h2>
        <p class="hint">时间按北京时间（UTC+8）显示，并从轨迹时间戳换算。选择与轨迹对应的起止小时，每段填写一次天气；系统会应用到覆盖的轨迹小时。</p>
        <p v-if="!weatherHours.length" class="weather-empty">先粘贴或选择轨迹，系统会生成可选时间范围。</p>
        <div v-for="(block, index) in weatherBlocks" :key="block.id" class="weather-block">
          <div class="weather-range">
            <label>从 <input v-model="block.start" type="datetime-local" step="3600" :min="weatherHours[0]?.replace(' ', 'T')" :max="weatherHours.at(-1)?.replace(' ', 'T')" aria-label="天气开始时间（北京时间）" /></label>
            <label>到 <input v-model="block.end" type="datetime-local" step="3600" :min="weatherHours[0]?.replace(' ', 'T')" :max="weatherHours.at(-1)?.replace(' ', 'T')" aria-label="天气结束时间（北京时间）" /></label>
            <button class="remove-weather" :disabled="weatherBlocks.length <= 1" @click="removeWeatherBlock(index)">删除时段</button>
          </div>
          <div class="weather-fields">
            <input v-model="block.condition" type="text" placeholder="天气（必填，如小雨）" aria-label="天气" />
            <input v-model="block.temperature" type="number" placeholder="气温 ℃（可选）" aria-label="气温" />
            <input v-model="block.precipitation" type="text" placeholder="降水（可选）" aria-label="降水" />
          </div>
        </div>
        <button class="add-weather" :disabled="!weatherHours.length" @click="addWeatherBlock">＋ 添加天气时段</button>
      </section>

      <section class="section">
        <div class="section-heading">
          <h2>单条用户路径分析</h2>
          <button :disabled="busy" @click="analyzeSingle">{{ busy && task === 'single' ? '分析中…' : '分析路径' }}</button>
        </div>
        <p class="hint">输入时间戳和经纬度即可。缺失点会先由训练模型补齐；系统再调用高德查询停留点附近的实际地点并分析轨迹。</p>
        <textarea v-model="singleText" rows="8" spellcheck="false" @input="refreshSingleWeatherHours" placeholder="timestamp,longitude,longitude_dir,latitude,latitude_dir&#10;2025-05-01T08:00:00Z,104.066541,E,30.572269,N&#10;2025-05-01T08:00:05Z,104.066580,E,30.572290,N&#10;2025-05-01T08:00:10Z,104.066620,E,30.572320,N&#10;2025-05-01T08:00:15Z,,,,&#10;2025-05-01T08:00:20Z,,,,&#10;2025-05-01T08:00:25Z,,,,&#10;2025-05-01T08:00:30Z,104.066900,E,30.572500,N&#10;2025-05-01T08:00:35Z,104.066950,E,30.572550,N&#10;2025-05-01T08:00:40Z,104.067000,E,30.572600,N"></textarea>
        <p v-if="singleError" class="message error">{{ singleError }}</p>
        <AnalysisResult v-if="singleResult" :result="singleResult" />
      </section>

      <section class="section">
        <div class="section-heading">
          <h2>多条用户路径分析</h2>
          <button :disabled="busy || !batchTracks.length" @click="analyzeBatch">{{ busy && task === 'batch' ? '分析中…' : '批量分析' }}</button>
        </div>
        <button class="file-help-button" @click="fileHelpDialog?.showModal()">查看输入/输出文件详情</button>
        <dialog ref="fileHelpDialog" class="file-help-dialog">
          <h3>输入/输出文件详情</h3>
          <h4>输入文件</h4>
          <p>模块五与模块六之间不自动推送。请在“残缺路径补全”导出 CSV 或 JSON，再到本模块手动选择文件上传。模块五导出的完整坐标会直接进入分析，不会重复补点；也支持直接上传残缺轨迹，系统会尝试先补点。</p>
          <p>支持模块五导出的 UTF-8 CSV/JSON。字段为 <code>track_id</code>、<code>timestamp</code>、<code>longitude</code>、<code>latitude</code>、<code>filled</code>；单条 JSON 或按 <code>track_id</code> 分组的批量记录均可。方向列可选。系统按文件中的时间戳整理出行日期和逐小时天气输入。</p>
          <p>补点轨迹须按时间升序、间隔严格为 5 秒；每个缺口为 1–5 个点，缺口两侧各需 3–10 个已知点，且每段轨迹最多 10,000 个采样点。JSON 支持点数组；批量可用 <code>[{ "track_id": "A", "points": [...] }]</code>。</p>
          <p>每个文件最多 100 条轨迹；分析服务每 10 条分组处理。轨迹需至少包含 2 个按时间递增的有效点。缺失坐标会先尝试模型补全；完整的模块五导出数据不会重复补点。</p>
          <h4>分析依据与隐私</h4>
          <p>系统从轨迹中识别代表性停留点，由后端调用高德逆地理编码查询附近 POI，再将停留时段、天气、运动统计和地点摘要发送给 DeepSeek；不把完整坐标序列发送给 DeepSeek。分析仅代表可能性，不代表用户真实意图。单次轨迹不作为长期爱好或职业的可靠证据。</p>
          <h4>输出文件</h4>
          <p>可导出 CSV 或 JSON，结果包含四项：可能职业及可行度、行为概括、行为偏好、数据来源（日期、天气、区域）。</p>
          <form method="dialog"><button class="file-help-button">关闭</button></form>
        </dialog>
        <p class="hint">上传模块五导出的补全文件，手动开始分析。支持 CSV/JSON，每个文件最多 100 条轨迹；结果可导出为 CSV 或 JSON。</p>
        <input class="file-input" type="file" accept=".csv,.json,text/csv,application/json" @change="handleBatchFile" />
        <p v-if="fileName" class="file-name">已选择：{{ fileName }}（{{ batchTracks.length }} 条轨迹）</p>
        <p v-if="batchMessage" class="message" :class="{ error: batchError }">{{ batchMessage }}</p>
        <template v-if="batchResults.length">
          <div class="batch-results">
            <AnalysisResult v-for="result in batchResults" :key="result.track_id" :result="result" />
          </div>
          <div class="export-row">
            <select v-model="exportType" aria-label="导出格式"><option value="csv">导出 CSV</option><option value="json">导出 JSON</option></select>
            <button class="export-button" @click="exportBatch">导出分析结果</button>
          </div>
        </template>
      </section>
    </main>

    <aside class="map-panel">
      <h2>用户路径地图</h2>
      <div id="user-path-map"></div>
      <div class="map-legend"><span><i class="route-swatch"></i>移动轨迹</span><span><i class="place-swatch"></i>分析采样地点</span></div>
      <p class="map-note">地图仅展示当前选中的第一条路径；批量分析结果按文件顺序展示。</p>
    </aside>
  </div>
</template>

<script setup>
import { defineComponent, h, onMounted, ref } from 'vue'
import Papa from 'papaparse'

const singleText = ref('')
const singleResult = ref(null)
const singleError = ref('')
const batchTracks = ref([])
const batchResults = ref([])
const batchMessage = ref('')
const batchError = ref(false)
const fileName = ref('')
const exportType = ref('csv')
const fileHelpDialog = ref(null)
const weatherBlocks = ref([])
const weatherHours = ref([])
let weatherBlockId = 0
const busy = ref(false)
const task = ref('')
let map
let overlays = []

const AnalysisResult = defineComponent({
  props: { result: { type: Object, required: true } },
  setup(props) {
    return () => h('article', { class: 'analysis-result' }, [
      h('div', { class: 'result-title' }, [
        h('h3', props.result.track_id ? `轨迹 ${props.result.track_id}` : '分析结果'),
        ...(props.result.analysis_mode ? [h('span', { class: 'analysis-mode' }, props.result.analysis_mode)] : []),
      ]),
      h('ol', { class: 'concise-result' }, [
        h('li', [h('strong', '可能职业：'), `${props.result.possible_occupation || '无法可靠判断具体职业'}（可行度 ${props.result.occupation_feasibility ?? 20}%）`]),
        h('li', [h('strong', '行为概括：'), props.result.behavior_summary || '轨迹信息不足，暂无法概括。']),
        h('li', [h('strong', '行为偏好：'), props.result.behavior_preferences || '当前轨迹不足以判断。']),
        h('li', [h('strong', '数据来源：'), `日期 ${props.result.data_source?.date || '未知'}；天气 ${props.result.data_source?.weather || '未提供'}；区域 ${props.result.data_source?.region || '未识别'}`]),
      ]),
    ])
  },
})

onMounted(() => {
  map = new AMap.Map('user-path-map', { zoom: 12, center: [104.066541, 30.572269] })
})

function formatHourKey(timestamp) {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', hourCycle: 'h23',
  }).formatToParts(new Date(timestamp))
  const values = Object.fromEntries(parts.map(part => [part.type, part.value]))
  return `${values.year}-${values.month}-${values.day} ${values.hour}:00`
}

function requiredHours(tracks) {
  const hours = new Set()
  tracks.forEach(track => {
    const start = Math.floor(track.points[0].timestamp / 3600000) * 3600000
    const end = Math.floor(track.points.at(-1).timestamp / 3600000) * 3600000
    for (let hour = start; hour <= end; hour += 3600000) hours.add(formatHourKey(hour))
  })
  return [...hours].sort()
}

function createWeatherBlock(start, end = start, values = {}) {
  return { id: ++weatherBlockId, start, end, condition: '', temperature: '', precipitation: '', ...values }
}

function refreshWeatherHours(tracks) {
  weatherHours.value = requiredHours(tracks)
  if (!weatherHours.value.length) {
    weatherBlocks.value = []
    return
  }
  if (!weatherBlocks.value.length) {
    const byDate = new Map()
    weatherHours.value.forEach(hour => {
      const date = hour.slice(0, 10)
      const range = byDate.get(date) ?? []
      range.push(hour)
      byDate.set(date, range)
    })
    weatherBlocks.value = [...byDate.values()].map(hours => createWeatherBlock(hours[0].replace(' ', 'T'), hours.at(-1).replace(' ', 'T')))
  } else {
    weatherBlocks.value = weatherBlocks.value.map(block => ({
      ...block,
      start: weatherHours.value.includes(block.start.replace('T', ' ')) ? block.start : weatherHours.value[0].replace(' ', 'T'),
      end: weatherHours.value.includes(block.end.replace('T', ' ')) ? block.end : weatherHours.value.at(-1).replace(' ', 'T'),
    }))
  }
}

function addWeatherBlock() {
  const uncovered = weatherHours.value.find(hour => !weatherBlocks.value.some(block => hour >= block.start && hour <= block.end))
  const start = (uncovered ?? weatherHours.value[0]).replace(' ', 'T')
  weatherBlocks.value.push(createWeatherBlock(start, start))
}

function removeWeatherBlock(index) {
  if (weatherBlocks.value.length > 1) weatherBlocks.value.splice(index, 1)
}

function refreshSingleWeatherHours() {
  try { refreshWeatherHours(parseTracks(singleText.value)) } catch { /* 等待用户输入完整轨迹 */ }
}

function weatherForTrack(track) {
  const required = requiredHours([track])
  const byHour = new Map(required.map(hour => {
    const localHour = hour.replace(' ', 'T')
    return [hour, [...weatherBlocks.value].reverse().find(block => localHour >= block.start && localHour <= block.end)]
  }))
  const missing = required.filter(hour => !byHour.get(hour)?.condition?.trim())
  if (missing.length) throw new Error(`请补充以下时段的天气：${missing.join('、')}`)
  return required.map(hour => {
    const row = byHour.get(hour)
    return {
      hour,
      condition: row.condition.trim().slice(0, 80),
      temperature_c: row.temperature === '' ? null : Number.isFinite(Number(row.temperature)) ? Number(row.temperature) : null,
      precipitation: row.precipitation.trim().slice(0, 80),
    }
  })
}

function formatTimeLabel(value) {
  const date = new Date(value)
  if (!Number.isFinite(date.getTime())) return String(value ?? '')
  return new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).format(date)
}

function directionValue(value, direction, positive, negative, label) {
  if (value === '' || value === null || value === undefined) return ''
  const number = Number(value)
  if (!Number.isFinite(number)) throw new Error(`${label}必须是有效数字。`)
  const dir = String(direction ?? '').trim().toUpperCase()
  if (!dir) return number
  if (![positive, negative].includes(dir)) throw new Error(`${label}方向只能填写 ${positive} 或 ${negative}。`)
  return dir === negative ? -Math.abs(number) : Math.abs(number)
}

function normalizePoint(row) {
  const lng = directionValue(row.longitude ?? row.lng, row.longitude_dir ?? row.lng_dir ?? row.lon_dir, 'E', 'W', '经度')
  const lat = directionValue(row.latitude ?? row.lat, row.latitude_dir ?? row.lat_dir, 'N', 'S', '纬度')
  const timestamp = row.timestamp ?? row.time ?? row.datetime
  const parsedTime = typeof timestamp === 'number' ? timestamp : Date.parse(timestamp)
  if (!Number.isFinite(parsedTime)) throw new Error('轨迹时间无效，请填写完整日期时间。')
  if ((lng === '') !== (lat === '')) throw new Error('缺失采样点的经度和纬度必须同时留空。')
  if (lng !== '' && (lng < -180 || lng > 180 || lat < -90 || lat > 90)) throw new Error('经纬度超出有效范围。')
  return { timestamp: parsedTime, longitude: lng, latitude: lat }
}

function parseTracks(text, batch = false) {
  const content = text.trim()
  if (!content) throw new Error('请输入轨迹数据或选择文件。')
  let tracks
  if (content.startsWith('{') || content.startsWith('[')) {
    const data = JSON.parse(content)
    if (Array.isArray(data) && data.every(item => Array.isArray(item.points))) {
      tracks = data.map((item, index) => ({ track_id: String(item.track_id ?? index + 1), points: item.points.map(normalizePoint) }))
    } else if (Array.isArray(data) && data.every(item => item && typeof item === 'object' && ('timestamp' in item || 'time' in item))) {
      const hasTrackId = data.some(item => String(item.track_id ?? '').trim())
      if (!hasTrackId) tracks = [{ track_id: '单条路径', points: data.map(normalizePoint) }]
      else {
        const grouped = new Map()
        data.forEach((row, index) => {
          const id = String(row.track_id ?? '').trim()
          if (!id) throw new Error(`JSON 第 ${index + 1} 条记录缺少 track_id。`)
          if (!grouped.has(id)) grouped.set(id, [])
          grouped.get(id).push(normalizePoint(row))
        })
        tracks = [...grouped].map(([track_id, points]) => ({ track_id, points }))
      }
    } else if (Array.isArray(data)) {
      tracks = [{ track_id: '单条路径', points: data.map(normalizePoint) }]
    } else if (Array.isArray(data.points)) {
      tracks = [{ track_id: String(data.track_id ?? '单条路径'), points: data.points.map(normalizePoint) }]
    } else throw new Error('JSON 须为轨迹点数组，或包含 track_id 和 points 的路径数组。')
  } else {
    const parsed = Papa.parse(content, { header: true, skipEmptyLines: true, transformHeader: value => value.trim().toLowerCase() })
    if (parsed.errors.length) throw new Error(`CSV 解析失败：${parsed.errors[0].message}`)
    const grouped = new Map()
    const hasTrackId = parsed.data.some(row => String(row.track_id ?? '').trim())
    parsed.data.forEach((row, index) => {
      const id = hasTrackId ? String(row.track_id ?? '').trim() : '单条路径'
      if (!id) throw new Error(`CSV 第 ${index + 2} 行缺少 track_id。`)
      if (!grouped.has(id)) grouped.set(id, [])
      grouped.get(id).push(normalizePoint(row))
    })
    tracks = [...grouped].map(([track_id, points]) => ({ track_id, points }))
  }
  if (!tracks.length || tracks.length > 100) throw new Error('每个文件需要提供 1–100 条轨迹。')
  for (const track of tracks) {
    if (track.points.length < 2 || track.points.length > 10000) throw new Error(`轨迹 ${track.track_id} 需要 2–10,000 个点。`)
    for (let index = 1; index < track.points.length; index += 1) {
      if (track.points[index].timestamp <= track.points[index - 1].timestamp) throw new Error(`轨迹 ${track.track_id} 的时间必须严格递增。`)
    }
  }
  if (!batch && tracks.length !== 1) throw new Error('单条分析输入只能包含一条路径。')
  return tracks
}

function haversineKm(a, b) {
  const rad = value => value * Math.PI / 180
  const dLat = rad(b.latitude - a.latitude)
  const dLng = rad(b.longitude - a.longitude)
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.latitude)) * Math.cos(rad(b.latitude)) * Math.sin(dLng / 2) ** 2
  return 6371.0088 * 2 * Math.asin(Math.sqrt(Math.min(1, h)))
}

function movementSummary(track) {
  const { points } = track
  let distance = 0
  for (let index = 1; index < points.length; index += 1) distance += haversineKm(points[index - 1], points[index])
  const elapsedMinutes = (points.at(-1).timestamp - points[0].timestamp) / 60000
  const netDistance = haversineKm(points[0], points.at(-1))
  return {
    duration_minutes: Number(elapsedMinutes.toFixed(1)),
    path_distance_km: Number(distance.toFixed(3)),
    net_distance_km: Number(netDistance.toFixed(3)),
    detour_ratio: Number((distance / Math.max(netDistance, 0.001)).toFixed(2)),
    average_speed_kmh: Number((distance / Math.max(elapsedMinutes / 60, 1 / 60)).toFixed(2)),
    start_time: new Date(points[0].timestamp).toISOString(),
    end_time: new Date(points.at(-1).timestamp).toISOString(),
    start_time_local: formatTimeLabel(points[0].timestamp),
    end_time_local: formatTimeLabel(points.at(-1).timestamp),
    trip_date: formatHourKey(points[0].timestamp).slice(0, 10),
  }
}

function samplePoints(track, max = 4) {
  const points = track.points
  const count = Math.min(max, points.length)
  const indexes = Array.from({ length: count }, (_, index) => count === 1 ? 0 : Math.round(index * (points.length - 1) / (count - 1)))
  return indexes.map(index => ({ ...points[index], time: new Date(points[index].timestamp).toISOString() }))
}

function amapLocations(points) {
  if (!window.AMap?.convertFrom) return Promise.resolve(points.map(point => [point.longitude, point.latitude]))
  const chunks = []
  for (let index = 0; index < points.length; index += 40) chunks.push(points.slice(index, index + 40))
  return Promise.all(chunks.map(chunk => new Promise(resolve => {
    AMap.convertFrom(chunk.map(point => [point.longitude, point.latitude]), 'gps', (status, result) => {
      resolve(status === 'complete' && result?.locations ? result.locations.map(location => [location.lng, location.lat]) : chunk.map(point => [point.longitude, point.latitude]))
    })
  }))).then(results => results.flat())
}

function detectStayPoints(track) {
  const points = track.points
  const stops = []
  const radiusKm = 0.08
  const minimumStayMs = 3 * 60 * 1000
  let start = 0
  for (let index = 1; index <= points.length; index += 1) {
    const left = points[start]
    const current = points[index]
    const remainsNearby = current && left.longitude !== '' && current.longitude !== '' && haversineKm(left, current) <= radiusKm
    if (remainsNearby) continue
    const last = points[index - 1]
    const duration = last.timestamp - left.timestamp
    if (duration >= minimumStayMs && left.longitude !== '' && last.longitude !== '') {
      const cluster = points.slice(start, index).filter(point => point.longitude !== '' && point.latitude !== '')
      const longitude = cluster.reduce((sum, point) => sum + point.longitude, 0) / cluster.length
      const latitude = cluster.reduce((sum, point) => sum + point.latitude, 0) / cluster.length
      stops.push({
        longitude, latitude,
        time: new Date(left.timestamp).toISOString(),
        end_time: new Date(last.timestamp).toISOString(),
        duration_minutes: Number((duration / 60000).toFixed(1)),
        source: '停留识别',
      })
    }
    start = index
  }
  if (stops.length) return stops.sort((a, b) => b.duration_minutes - a.duration_minutes).slice(0, 8).sort((a, b) => Date.parse(a.time) - Date.parse(b.time))
  return samplePoints(track).map(point => ({
    longitude: point.longitude,
    latitude: point.latitude,
    time: point.time,
    end_time: point.time,
    duration_minutes: 0,
    source: '途经采样点（未识别到明显停留）',
  }))
}

async function enrichPlaces(track) {
  const stays = detectStayPoints(track)
    .filter(stop => stop.source === '停留识别')
    .sort((a, b) => b.duration_minutes - a.duration_minutes)
    .slice(0, 4)
  const routeSamples = samplePoints(track, 8).map(point => ({
    longitude: point.longitude,
    latitude: point.latitude,
    time: point.time,
    end_time: point.time,
    duration_minutes: 0,
    source: '沿线采样（非停留点）',
  }))
  const placesByTime = new Map(routeSamples.map(point => [point.time, point]))
  stays.forEach(stop => placesByTime.set(stop.time, stop))
  const places = [...placesByTime.values()].sort((a, b) => Date.parse(a.time) - Date.parse(b.time))
  const locations = await amapLocations(places)
  return places.map((stop, index) => ({
    ...stop,
    time_local: formatTimeLabel(stop.time),
    end_time_local: formatTimeLabel(stop.end_time),
    longitude: Number(locations[index][0].toFixed(6)),
    latitude: Number(locations[index][1].toFixed(6)),
  }))
}

async function callAnalysis(tracks) {
  const summaries = await Promise.all(tracks.map(async track => ({
    track_id: track.track_id,
    movement: movementSummary(track),
    weather: weatherForTrack(track),
    places: await enrichPlaces(track),
  })))
  const fallbackResults = tracks.map((track, index) => buildRuleFallback(track, summaries[index]))
  const compact = (result, fallback) => ({
    track_id: String(result.track_id ?? fallback.track_id),
    possible_occupation: result.possible_occupation || fallback.possible_occupation,
    occupation_feasibility: Number.isFinite(Number(result.occupation_feasibility)) ? Number(result.occupation_feasibility) : fallback.occupation_feasibility,
    behavior_summary: result.behavior_summary || fallback.behavior_summary,
    behavior_preferences: result.behavior_preferences || fallback.behavior_preferences,
    data_source: result.data_source || fallback.data_source,
    analysis_mode: result.analysis_mode || fallback.analysis_mode,
  })
  try {
    const response = await fetch('/api/trajectory-analysis', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ tracks: summaries }),
    })
    const data = await response.json().catch(() => ({}))
    if (!response.ok || !Array.isArray(data.results)) return { results: fallbackResults.map(result => compact(result, result)), fallbackUsed: true }
    const byId = new Map(data.results.map(result => [String(result.track_id), result]))
    const results = tracks.map((track, index) => {
      const result = byId.get(String(track.track_id)) ?? data.results[index]
      if (!result || typeof result !== 'object') return compact(fallbackResults[index], fallbackResults[index])
      return compact({ ...fallbackResults[index], ...result, analysis_mode: result.analysis_mode || 'AI 辅助分析' }, fallbackResults[index])
    })
    return { results, fallbackUsed: Boolean(data.fallback_used) || results.some(result => result.analysis_mode === '规则兜底') }
  } catch {
    return { results: fallbackResults.map(result => compact(result, result)), fallbackUsed: true }
  }
}

function completionFailureResult(trackId, reason) {
  return {
    track_id: String(trackId),
    purpose: '无法判断',
    confidence: '低',
    summary: `这条轨迹暂时无法完成分析：${reason}。请检查缺失点两侧的有效坐标，或稍后重新运行补全。`,
    places: [],
    limitations: '缺失点未能补齐，距离、速度和沿途地点分析可能不完整，因此不推断出行目的。',
    analysis_mode: '补全未完成',
  }
}

function classifyPlace(place) {
  const text = `${place?.address ?? ''} ${(place?.nearby ?? []).join(' ')} ${(place?.pois ?? []).map(poi => `${poi.name} ${poi.type} ${poi.business_area ?? ''}`).join(' ')} ${(place?.areas ?? []).map(area => `${area.name} ${area.type}`).join(' ')}`
  const categories = [
    { purpose: '购物或商业活动', intent: '轨迹周边有购物或商业设施线索', words: ['商场', '购物中心', '购物广场', '购物服务', '购物', '商业综合体', '商业街', '商业', '百货', '零售', '服装鞋帽', '专卖店', '市场', '超市'] },
    { purpose: '餐饮消费', intent: '可能为餐饮或短暂停留', words: ['餐厅', '饭店', '美食', '咖啡', '茶馆', '小吃', '酒楼'] },
    { purpose: '休闲游览', intent: '可能为休闲游览或户外活动', words: ['公园', '景区', '风景区', '博物馆', '展览馆', '游乐园'] },
    { purpose: '办公或工作相关活动', intent: '可能与办公或工作相关', words: ['办公区', '写字楼', '科技园', '公司', '办公大厦'] },
    { purpose: '交通接驳', intent: '可能为交通接驳或换乘', words: ['地铁站', '火车站', '高铁站', '汽车站', '机场', '客运站'] },
    { purpose: '校园或学习相关活动', intent: '可能为校园访问或学习相关活动', words: ['大学', '学院', '学校', '校园', '图书馆'] },
  ]
  const match = categories.find(category => category.words.some(word => text.includes(word)))
  return { text, match }
}

function buildRuleFallback(track, summary) {
  const classified = summary.places.map(classifyPlace)
  const commercialPlaces = summary.places.filter((place, index) => classified[index]?.match?.purpose === '购物或商业活动')
  const commercialSampleCount = commercialPlaces.length
  const commercialNames = [...new Set(commercialPlaces.flatMap(place => [
    ...(place.nearby ?? []),
    ...(place.pois ?? []).flatMap(poi => [poi.name, poi.business_area]),
    ...(place.areas ?? []).map(area => area.name),
  ]).filter(name => /商场|购物|百货|SKP|零售|商业/.test(name)))].slice(0, 3)
  const hasCommercialContext = commercialSampleCount >= 2
    || commercialNames.some(name => /商场|购物中心|购物广场|百货|SKP/.test(name))
    || summary.places.some(place => (place.areas ?? []).some(area => /商场|购物中心|购物广场|百货|商业综合体/.test(`${area.name} ${area.type}`)))
  const commercialDwellMinutes = commercialPlaces.reduce((sum, place) => sum + (Number(place.duration_minutes) || 0), 0)
  const counts = new Map()
  classified.forEach((item, index) => {
    const dwellMinutes = Number(summary.places[index].duration_minutes) || 0
    if (item.match && dwellMinutes > 0) counts.set(item.match.purpose, (counts.get(item.match.purpose) ?? 0) + dwellMinutes)
  })
  const ranked = [...counts].sort((a, b) => b[1] - a[1])
  const topPurpose = ranked[0]?.[0]
  const tied = ranked.length > 1 && ranked[0][1] === ranked[1][1]
  const purpose = topPurpose && !tied ? `可能与${topPurpose}有关` : '日常出行，具体目的无法判断'
  const distance = Number(summary.movement.path_distance_km).toFixed(2)
  const duration = Number(summary.movement.duration_minutes).toFixed(1)
  const speed = Number(summary.movement.average_speed_kmh).toFixed(1)
  const placeNames = summary.places.flatMap(place => place.nearby?.length ? place.nearby : [place.address]).filter(Boolean)
  const summaryText = hasCommercialContext
    ? `轨迹经过商业设施较集中的区域；${commercialSampleCount} 个采样位置附近的高德 POI 显示商场或零售线索${commercialNames.length ? `（如${commercialNames.join('、')}）` : ''}。${commercialDwellMinutes > 0 ? `相关地点附近识别到约 ${commercialDwellMinutes.toFixed(1)} 分钟停留，可能与购物或消费活动有关。` : '未识别到明显停留，不能据此确认进入商场或发生购物。'}`
    : topPurpose && !tied
    ? `轨迹约 ${duration} 分钟、移动 ${distance} 公里，平均速度约 ${speed} 公里/小时；采样地点名称与“${topPurpose}”相关。该结论仅由地点名称和轨迹统计推测，不能确认真实出行目的。`
    : `轨迹约 ${duration} 分钟、移动 ${distance} 公里，平均速度约 ${speed} 公里/小时；${placeNames.length ? '当前采样地点不足以形成明确的目的指向' : '没有获取到可用的附近地点信息'}，因此无法可靠判断具体出行目的。`
  const weather = [...new Set(summary.weather.map(item => item.condition).filter(Boolean))].join('、')
  return {
    track_id: String(track.track_id),
    purpose: hasCommercialContext ? '轨迹周边存在商业活动线索，无法仅凭周边 POI 确认实际购物' : purpose,
    confidence: hasCommercialContext ? (commercialDwellMinutes > 0 ? '中' : '低') : (topPurpose && !tied && ranked[0][1] >= 2 ? '中' : '低'),
    summary: summaryText,
    occupation_estimate: '单次轨迹无法可靠推断具体职业；需要跨日期、重复出现的作息与地点模式。',
    occupation_evidence: '本次输入仅包含一段出行轨迹及附近地点，证据不足。',
    preference_estimates: topPurpose && !tied && ranked[0][1] >= 15
      ? [`本次行程可能包含${topPurpose}活动；这不代表长期爱好。`]
      : ['当前地点和停留时长证据不足以判断本次活动偏好，更不能据此判断长期爱好。'],
    possible_occupation: '无法根据单日轨迹可靠判断具体职业',
    occupation_feasibility: 20,
    behavior_summary: hasCommercialContext
      ? (commercialDwellMinutes > 0 ? `轨迹经过商场或零售设施密集区域，并识别到约 ${commercialDwellMinutes.toFixed(1)} 分钟停留。` : '轨迹经过商场或零售设施密集区域，但没有明显停留记录。')
      : topPurpose && !tied
      ? `本次活动可能与${topPurpose}有关。`
      : `轨迹约 ${duration} 分钟、移动 ${distance} 公里，具体活动无法确认。`,
    behavior_preferences: hasCommercialContext
      ? (commercialDwellMinutes > 0 ? '本次轨迹可能包含购物或商业活动线索；单次记录不足以推断长期偏好。' : '周边商业 POI 只能说明路线经过商圈，缺少停留证据，不能判断实际购物或稳定偏好。')
      : topPurpose && !tied && ranked[0][1] >= 15
      ? `本次行程存在${topPurpose}线索；单次记录不足以判断长期偏好。`
      : '当前轨迹不足以判断稳定偏好。',
    data_source: {
      date: summary.movement.trip_date || '未知',
      weather: weather || '未提供',
      region: summary.places.find(place => place.region)?.region || '未识别',
    },
    places: summary.places.map((place, index) => ({
      time: place.time,
      duration_minutes: place.duration_minutes,
      place: place.nearby?.[0] || place.address || '地点未识别',
      possible_intent: place.duration_minutes > 0 && classified[index]?.match?.intent || '途经或停留证据不足，无法判断活动意图',
      evidence: place.duration_minutes > 0 && classified[index]?.match
        ? `识别停留约 ${place.duration_minutes} 分钟，附近地名包含与“${classified[index].match.purpose}”相关的关键词；仅作为弱线索。`
        : '未获得足以判断活动意图的地点关键词。',
    })),
    limitations: '这是本地规则生成的兜底分析，不是 AI 判断；附近地名可能不准确，地点名称不能证明实际活动或出行目的。',
    analysis_mode: '规则兜底',
  }
}

async function completeMissingTracks(tracks) {
  const needingCompletion = tracks.filter(track => track.points.some(point => point.longitude === '' || point.latitude === ''))
  if (!needingCompletion.length) return tracks
  let completedById
  try {
    const response = await fetch('/api/path-completion', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ paths: needingCompletion.map(track => ({
        track_id: track.track_id,
        points: track.points.map(point => ({
          timestamp: new Date(point.timestamp).toISOString(),
          longitude: point.longitude,
          latitude: point.latitude,
        })),
      })) }),
    })
    const data = await response.json().catch(() => ({}))
    if (!response.ok) throw new Error(data.message || '残缺轨迹补点请求失败。')
    completedById = new Map((data.results ?? []).map(result => [String(result.track_id), result]))
  } catch (error) {
    const reason = error instanceof Error ? error.message : '残缺轨迹补点请求失败。'
    return tracks.map(track => track.points.some(point => point.longitude === '' || point.latitude === '')
      ? { ...track, completion_error: reason }
      : track)
  }
  return tracks.map(track => {
    const needsCompletion = track.points.some(point => point.longitude === '' || point.latitude === '')
    const completion = completedById.get(String(track.track_id))
    if (!completion) return needsCompletion ? { ...track, completion_error: '补全服务未返回该轨迹结果' } : track
    if (completion.error) return { ...track, completion_error: completion.error }
    if (!Array.isArray(completion.points) || completion.points.length !== track.points.length) {
      return { ...track, completion_error: '补全服务返回的轨迹点数量不匹配' }
    }
    return {
      ...track,
      points: completion.points.map((point, index) => ({
        timestamp: Date.parse(point.timestamp),
        longitude: point.longitude,
        latitude: point.latitude,
        filled: point.filled,
      })),
    }
  })
}

async function analyzeSingle() {
  let inputTrack
  try {
    busy.value = true
    task.value = 'single'
    singleError.value = ''
    singleResult.value = null
    ;[inputTrack] = parseTracks(singleText.value)
    const [track] = await completeMissingTracks([inputTrack])
    if (track.completion_error) {
      clearMap()
      singleResult.value = completionFailureResult(track.track_id, track.completion_error)
      return
    }
    await drawTrack(track)
    const { results } = await callAnalysis([track])
    const [result] = results
    singleResult.value = result
  } catch (error) {
    singleError.value = error instanceof Error ? error.message : '路径分析失败。'
  } finally {
    busy.value = false
    task.value = ''
  }
}

async function handleBatchFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  fileName.value = file.name
  batchResults.value = []
  try {
    batchTracks.value = parseTracks(await file.text(), true)
    refreshWeatherHours(batchTracks.value)
    batchMessage.value = `已读取 ${batchTracks.value.length} 条路径，可以开始分析。`
    batchError.value = false
  } catch (error) {
    batchTracks.value = []
    batchMessage.value = error instanceof Error ? error.message : '文件解析失败。'
    batchError.value = true
  }
}

async function analyzeBatch() {
  try {
    busy.value = true
    task.value = 'batch'
    batchResults.value = []
    const completedTracks = await completeMissingTracks(batchTracks.value)
    const readyTracks = completedTracks.filter(track => !track.completion_error)
    const failedById = new Map(completedTracks.filter(track => track.completion_error).map(track => [String(track.track_id), track.completion_error]))
    if (readyTracks[0]) await drawTrack(readyTracks[0])
    const analyzedResults = []
    let fallbackUsed = false
    for (let offset = 0; offset < readyTracks.length; offset += 10) {
      const analysis = await callAnalysis(readyTracks.slice(offset, offset + 10))
      analyzedResults.push(...analysis.results)
      fallbackUsed ||= analysis.fallbackUsed
    }
    const resultsById = new Map(analyzedResults.map(result => [String(result.track_id), result]))
    batchResults.value = completedTracks.map(track => failedById.has(String(track.track_id))
      ? completionFailureResult(track.track_id, failedById.get(String(track.track_id)))
      : resultsById.get(String(track.track_id)))
    const fallbackCount = batchResults.value.filter(result => result.analysis_mode === '规则兜底').length
    const failedCount = batchResults.value.filter(result => result.analysis_mode === '补全未完成').length
    batchMessage.value = `已生成 ${batchResults.value.length} 条路径结论。${fallbackUsed || fallbackCount ? `其中 ${fallbackCount} 条由规则兜底；` : ''}${failedCount ? `${failedCount} 条因补点未完成而无法判断。` : ''}`
    batchError.value = false
  } catch (error) {
    batchMessage.value = error instanceof Error ? error.message : '批量分析失败。'
    batchError.value = true
  } finally {
    busy.value = false
    task.value = ''
  }
}

function exportBatch() {
  if (!batchResults.value.length) return
  const rows = batchResults.value.map(result => ({
    track_id: result.track_id,
    possible_occupation: result.possible_occupation,
    occupation_feasibility: result.occupation_feasibility,
    behavior_summary: result.behavior_summary,
    behavior_preferences: result.behavior_preferences,
    date: result.data_source?.date ?? '',
    weather: result.data_source?.weather ?? '',
    region: result.data_source?.region ?? '',
  }))
  const format = exportType.value === 'json' ? 'json' : 'csv'
  const content = format === 'json' ? JSON.stringify(batchResults.value, null, 2) : `\uFEFF${Papa.unparse(rows)}`
  const mime = format === 'json' ? 'application/json;charset=utf-8' : 'text/csv;charset=utf-8'
  const url = URL.createObjectURL(new Blob([content], { type: mime }))
  const link = document.createElement('a')
  link.href = url
  link.download = `user_path_analysis.${format}`
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1500)
}

function clearMap() {
  if (overlays.length) map.remove(overlays)
  overlays = []
}

async function drawTrack(track) {
  if (!map || !window.AMap) return
  clearMap()
  const points = track.points
  const path = await amapLocations(points)
  const line = new AMap.Polyline({ path, strokeColor: '#2f8064', strokeWeight: 5, strokeOpacity: 0.9 })
  const indices = samplePoints(track).map(sample => points.indexOf(points.find(point => point.timestamp === sample.timestamp)))
  const markers = [...new Set(indices)].map(index => new AMap.CircleMarker({
    center: path[index], radius: 6, strokeColor: '#fff', strokeWeight: 2,
    fillColor: '#8b1e2d', fillOpacity: 1, zIndex: 120,
  }))
  overlays = [line, ...markers]
  map.add(overlays)
  map.setFitView(overlays, false, [36, 36, 36, 36])
}
</script>

<style scoped>
.analysis-page { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,3fr); align-items:start; align-content:start; gap:20px; min-height:100vh; padding:clamp(16px,3vw,28px); background:#f5f7fb; }
.left-panel { min-width:0; }
.back { display:inline-block; margin:0 0 22px; color:#2563eb; text-decoration:none; }
h1 { margin:0 0 12px; color:#1f2937; font-size:30px; }
.desc { margin:0 0 24px; color:#667085; line-height:1.65; }
.section { margin-bottom:20px; padding:22px; border-radius:14px; background:#fff; box-shadow:0 2px 10px rgb(0 0 0 / 6%); }
.weather-section h2 { margin-bottom:8px; }
.weather-block { margin-top:10px; padding:12px; border:1px solid #e4ebe7; border-radius:10px; background:#fbfdfc; }
.weather-range { display:flex; flex-wrap:wrap; align-items:center; gap:8px; margin-bottom:9px; }
.weather-range label { display:flex; align-items:center; gap:6px; color:#52615a; font-size:13px; }
.weather-range input { min-width:190px; max-width:100%; padding:7px 8px; border:1px solid #d1d5db; border-radius:7px; background:white; color:#34433b; font:inherit; }
.weather-fields { display:grid; grid-template-columns:minmax(0,1.2fr) minmax(90px,.7fr) minmax(0,1fr); gap:8px; }
.weather-fields input { box-sizing:border-box; width:100%; min-width:0; padding:9px; border:1px solid #d1d5db; border-radius:7px; }
.add-weather,.remove-weather { padding:6px 10px; border:1px solid #c9ded2; border-radius:7px; background:#eef6f1; color:#35644e; font-size:13px; }
.add-weather { margin-top:10px; }
.remove-weather:disabled { opacity:.45; cursor:not-allowed; }
.weather-empty { margin:0; color:#7b8794; font-size:13px; }
.export-row select { box-sizing:border-box; width:100%; min-width:0; padding:10px; border:1px solid #d1d5db; border-radius:8px; background:#fff; }
.hint { margin:0 0 12px; color:#68756e; font-size:13px; line-height:1.55; }
.section-heading { display:grid; grid-template-columns:minmax(0,1fr) auto; align-items:center; gap:8px; margin-bottom:12px; }
h2 { margin:0; color:#2563eb; font-size:21px; line-height:1.3; }
button { border:0; border-radius:8px; padding:10px 15px; background:#2563eb; color:white; font-size:14px; cursor:pointer; }
button:hover:not(:disabled) { background:#1d4ed8; }
button:disabled { opacity:.58; cursor:wait; }
textarea { box-sizing:border-box; display:block; width:100%; min-height:160px; padding:12px; resize:vertical; border:1px solid #d1d5db; border-radius:9px; color:#273444; background:#fbfdff; font:12px/1.55 Consolas,'Courier New',monospace; }
.file-help-button { width:auto; padding:4px 9px; border:1px solid #a8aeb8; border-radius:4px; background:#f3f4f6; color:#1f2937; font-size:13px; }
.file-help-button:hover { background:#e5e7eb; }
.file-help-dialog { box-sizing:border-box; width:min(680px,calc(100% - 32px)); max-height:82vh; margin:auto; overflow-y:auto; padding:24px; border:1px solid #d1d5db; border-radius:14px; color:#263238; line-height:1.6; }
.file-help-dialog::backdrop { background:rgb(15 23 42 / 48%); }
.file-help-dialog h3 { margin-top:0; }
.file-input { box-sizing:border-box; width:100%; padding:12px; border:1px solid #d1d5db; border-radius:8px; }
.file-name { margin:10px 0; color:#52615a; font-size:13px; overflow-wrap:anywhere; }
.message { margin:12px 0 0; padding:12px; border:1px solid #a7f3d0; border-radius:9px; background:#ecfdf5; color:#047857; font-size:14px; }
.message.error { border-color:#fecaca; background:#fff7f7; color:#b42318; }
.analysis-result { margin-top:14px; padding:15px; border:1px solid #e4ebe7; border-radius:11px; background:#fbfdfc; color:#34433b; line-height:1.55; }
.result-title { display:flex; flex-direction:column; align-items:flex-start; gap:2px; }
.concise-result { display:grid; gap:2px; margin:5px 0 0; padding-left:20px; line-height:1.6; }
.concise-result strong { color:#2f5543; }
.result-badges { display:flex; align-items:center; flex-wrap:wrap; justify-content:flex-end; gap:6px; }
.result-title h3 { margin:0; color:#2f8064; font-size:17px; }
.confidence { padding:3px 8px; border-radius:20px; background:#e9f3ed; color:#2f8064; font-size:12px; white-space:nowrap; }
.analysis-mode { padding:0; color:#52615a; font-size:16px; line-height:1.35; white-space:nowrap; }
.purpose { margin:12px 0 6px; font-size:15px; }
.summary { margin:0 0 10px; }
.inference-grid { display:grid; grid-template-columns:1fr 1fr; gap:8px; margin:10px 0; }
.inference-grid section { padding:10px; border-radius:8px; background:#f3f6f8; }
.inference-grid strong { color:#425466; font-size:13px; }
.inference-grid p { margin:4px 0; }
.inference-grid small { color:#758179; font-size:12px; }
.analysis-result h4 { margin:12px 0 7px; color:#2f8064; }
.place-list { display:grid; gap:8px; }
.place-item { padding:10px; border-radius:8px; background:#f1f6f3; }
.place-heading { display:flex; flex-wrap:wrap; align-items:baseline; justify-content:space-between; gap:3px 12px; }
.place-item strong { color:#273b31; }
.place-time { color:#718078; font-size:12px; white-space:nowrap; }
.user-place-label { margin:4px 0; color:#52615a; font-size:12px; }
.stay-duration { margin:3px 0; color:#65746c; font-size:12px; }
.place-item p { margin:4px 0; }
.place-item small,.limitations { color:#758179; font-size:12px; }
.limitations { margin:12px 0 0; }
.batch-results { max-height:650px; overflow:auto; }
.export-row { display:grid; grid-template-columns:minmax(0,1fr) auto; gap:8px; margin-top:12px; }
.export-button { background:#2f8064; white-space:nowrap; }
.export-button:hover { background:#276d55; }
.map-panel { box-sizing:border-box; display:flex; min-width:0; flex-direction:column; align-self:stretch; contain:size; padding:clamp(12px,2vw,20px); border:1px solid #e5e7eb; border-radius:16px; background:#fff; }
.map-panel h2 { margin-bottom:12px; color:#1f2937; }
#user-path-map { width:100%; min-height:0; flex:1; overflow:hidden; border-radius:12px; }
.map-legend { display:flex; gap:18px; padding:12px 4px 0; color:#52615a; font-size:13px; }
.map-legend span { display:flex; align-items:center; gap:7px; }
.route-swatch { width:24px; height:4px; border-radius:3px; background:#2f8064; }
.place-swatch { width:11px; height:11px; border:1px solid #fff; border-radius:50%; background:#8b1e2d; box-shadow:0 0 0 1px #6f1522; }
.map-note { margin:8px 0 0; color:#7b8794; font-size:12px; }
@media(max-width:760px) { .analysis-page { grid-template-columns:minmax(0,1fr); } .map-panel { min-height:420px; contain:none; } .weather-fields { grid-template-columns:minmax(0,1fr); } .weather-range input { min-width:0; max-width:42vw; } .inference-grid { grid-template-columns:1fr; } }
</style>
