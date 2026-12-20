<template>
  <div class="completion-page">
    <main class="left-panel">
      <router-link to="/academic" class="back">← 返回首页</router-link>
      <h1>残缺路径补全</h1>
      <p class="desc">上传或粘贴 GPS 轨迹点，使用训练好的可变长度 BiGRU 模型补全连续缺失位置，并在地图上查看结果。</p>

      <section class="section">
        <div class="query-heading">
          <h2>单条残缺路径补全</h2>
          <button class="query-action" :disabled="busy" @click="completeSingle">{{ busy && activeTask === 'single' ? '补全中…' : '补全路径' }}</button>
        </div>
        <p class="section-hint">粘贴 CSV 或 JSON 轨迹。经纬度同时留空表示该采样点缺失。</p>
        <textarea v-model="singleText" class="trajectory-input" rows="8" spellcheck="false" placeholder="timestamp,longitude,longitude_dir,latitude,latitude_dir&#10;2025-05-01T08:00:00Z,104.066541,E,30.572269,N&#10;2025-05-01T08:00:05Z,104.066580,E,30.572290,N&#10;2025-05-01T08:00:10Z,104.066620,E,30.572320,N&#10;2025-05-01T08:00:15Z,,,,&#10;2025-05-01T08:00:20Z,,,,&#10;2025-05-01T08:00:25Z,,,,&#10;2025-05-01T08:00:30Z,104.066900,E,30.572500,N&#10;2025-05-01T08:00:35Z,104.066950,E,30.572550,N&#10;2025-05-01T08:00:40Z,104.067000,E,30.572600,N"></textarea>
        <div v-if="singleResult" class="result-summary">
          <strong>补全完成</strong><span>本次补入 {{ singleResult.filledCount }} 个采样点 · {{ singleResult.model }}</span>
        </div>
        <div v-if="singleResult" class="result-preview">
          <div class="preview-header"><span>时间</span><span>经度</span><span>纬度</span><span>来源</span></div>
          <div v-for="point in singleResult.points.slice(0, 30)" :key="point.timestamp" class="preview-row">
            <span>{{ point.timestamp }}</span><span>{{ point.longitude }}</span><span>{{ point.latitude }}</span><span>{{ point.filled ? '模型补全' : '原始点' }}</span>
          </div>
          <small v-if="singleResult.points.length > 30">仅显示前 30 个点，导出文件包含完整结果。</small>
        </div>
        <div class="export-row" v-if="singleResult">
          <select v-model="singleExportType" aria-label="单条导出格式"><option value="csv">CSV</option><option value="json">JSON</option></select>
          <button class="secondary-action" @click="downloadSingle">导出单条结果</button>
        </div>
      </section>

      <section class="section">
        <div class="query-heading batch-heading">
          <h2>多条残缺路径补全</h2>
          <button class="query-action" :disabled="busy || !batchPaths.length" @click="completeBatch">{{ busy && activeTask === 'batch' ? '补全中…' : '批量补全' }}</button>
          <button class="file-help-button" @click="fileHelpDialog?.showModal()">查看输入/输出文件详情</button>
        </div>
        <dialog ref="fileHelpDialog" class="file-help-dialog">
          <h3>输入/输出文件详情</h3>
          <h4>模型适用范围</h4>
          <ul>
            <li>使用 Agent 3 可变长度双向 GRU 模型，输入坐标应为 GPS/WGS84 经纬度。</li>
            <li>按时间升序排列，轨迹采样间隔严格为 5 秒；缺失位置用空经纬度表示。</li>
            <li>每个连续缺口为 1–12 个采样点；缺口前后上下文各可有 0–15 个有效点，模型输入窗口最多 42 点。</li>
            <li>缺口可以在轨迹起始或末尾，但前后至少一侧必须有有效坐标；两侧都没有已知坐标时无法推断。</li>
          </ul>
          <h4>输入文件</h4>
          <p>支持 UTF-8 CSV 或 JSON。CSV 必须包含 <code>timestamp</code>（也可用 <code>time</code>）、<code>longitude</code>、<code>latitude</code>；方向列可填 <code>longitude_dir</code>（E 东经 / W 西经）和 <code>latitude_dir</code>（N 北纬 / S 南纬）。方向列可省略，直接用正负号表示方向。批量 CSV 另加 <code>track_id</code>，每条轨迹按编号分组。时间使用完整日期时间，例如 <code>2025-05-01T08:00:00Z</code>。</p>
          <p>JSON 可为轨迹点数组；批量也可使用 <code>[{ "track_id": "A", "points": [...] }]</code> 结构。每个点含 timestamp、longitude、latitude，可选 longitude_dir（E/W）和 latitude_dir（N/S）。</p>
          <h4>输出文件</h4>
          <p>导出 CSV 或 JSON，包含 <code>track_id</code>、<code>timestamp</code>、<code>longitude</code>、<code>latitude</code>、<code>filled</code>。原始点保留，模型补出的点将 <code>filled</code> 标为 true。无法处理的轨迹会显示原因，不写入成功结果文件。</p>
          <form method="dialog"><button class="file-help-button">关闭</button></form>
        </dialog>
        <p class="section-hint">批量文件以 track_id 区分轨迹；每条轨迹中的缺失点都必须满足模型采样条件。</p>
        <input class="file-input" type="file" accept=".csv,.json,application/json,text/csv" @change="handleBatchFile" />
        <div v-if="batchFileName" class="file-name">已选择文件：{{ batchFileName }}（{{ batchPaths.length }} 条轨迹）</div>
        <div v-if="batchMessage" class="batch-message" :class="{ error: batchHasErrors }">{{ batchMessage }}</div>
        <template v-if="batchResults.length">
          <div class="export-row">
            <select v-model="batchExportType" aria-label="批量导出格式"><option value="csv">导出 CSV</option><option value="json">导出 JSON</option></select>
            <button class="secondary-action" @click="downloadBatch">导出补全结果</button>
          </div>
          <div v-if="batchErrors.length" class="error-list">
            <strong>未能补全的轨迹</strong>
            <p v-for="item in batchErrors.slice(0, 10)" :key="item.track_id">{{ item.track_id }}：{{ item.error }}</p>
            <small v-if="batchErrors.length > 10">其余 {{ batchErrors.length - 10 }} 条错误未在此处展开。</small>
          </div>
          <p class="preview-hint">地图预览第一条成功轨迹；导出文件包含全部成功轨迹。</p>
        </template>
      </section>
    </main>

    <aside class="map-panel">
      <h2>轨迹补全地图</h2>
      <div id="completion-map"></div>
      <div class="map-legend" aria-label="地图图例">
        <span><i class="legend-dot"></i>原始点</span>
        <span><i class="legend-line original-line"></i>原始轨迹</span>
        <span><i class="legend-dot filled-dot"></i>补全点</span>
        <span><i class="legend-line completed-line"></i>模型补全路段</span>
      </div>
    </aside>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import Papa from 'papaparse'

const singleText = ref('')
const singleResult = ref(null)
const singleExportType = ref('csv')
const batchExportType = ref('csv')
const batchPaths = ref([])
const batchFileName = ref('')
const batchResults = ref([])
const batchMessage = ref('')
const fileHelpDialog = ref(null)
const busy = ref(false)
const activeTask = ref('')
const batchErrors = computed(() => batchResults.value.filter(item => item.error))
const batchHasErrors = computed(() => batchErrors.value.length > 0)

let map
let overlays = []

onMounted(() => {
  map = new AMap.Map('completion-map', { zoom: 11, center: [104.066541, 30.572269] })
})

function normalizePoint(row) {
  const coordinate = (value, direction, positive, negative, label) => {
    if (value === '' || value === null || value === undefined) return ''
    const number = Number(value)
    if (!Number.isFinite(number)) throw new Error(`${label}必须是有效数字。`)
    const normalizedDirection = String(direction ?? '').trim().toUpperCase()
    if (!normalizedDirection) return number
    if (normalizedDirection !== positive && normalizedDirection !== negative) {
      throw new Error(`${label}方向只能填写 ${positive} 或 ${negative}。`)
    }
    return normalizedDirection === negative ? -Math.abs(number) : Math.abs(number)
  }
  const longitude = row.longitude ?? row.lng ?? ''
  const latitude = row.latitude ?? row.lat ?? ''
  return {
    timestamp: row.timestamp ?? row.time ?? row.datetime,
    longitude: coordinate(longitude, row.longitude_dir ?? row.lng_dir ?? row.lon_dir, 'E', 'W', '经度'),
    latitude: coordinate(latitude, row.latitude_dir ?? row.lat_dir, 'N', 'S', '纬度'),
  }
}

function parseText(text, batch = false) {
  const trimmed = text.trim()
  if (!trimmed) throw new Error('文件或输入内容为空。')
  let groups
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    const parsed = JSON.parse(trimmed)
    if (Array.isArray(parsed) && parsed.every(item => item && Array.isArray(item.points))) {
      groups = parsed.map((item, index) => ({ track_id: String(item.track_id ?? index + 1), points: item.points.map(normalizePoint) }))
    } else if (Array.isArray(parsed)) {
      groups = [{ track_id: 'single', points: parsed.map(normalizePoint) }]
    } else if (Array.isArray(parsed.points)) {
      groups = [{ track_id: String(parsed.track_id ?? 'single'), points: parsed.points.map(normalizePoint) }]
    } else throw new Error('JSON 顶层应为轨迹点数组，或包含 track_id 和 points 的数组。')
  } else {
    const parsed = Papa.parse(trimmed, { header: true, skipEmptyLines: true, transformHeader: value => value.trim().toLowerCase() })
    if (parsed.errors.length) throw new Error(`CSV 解析失败：${parsed.errors[0].message}`)
    const rows = parsed.data
    const hasTrack = rows.some(row => row.track_id)
    const grouped = new Map()
    rows.forEach((row, index) => {
      const id = hasTrack ? String(row.track_id ?? '').trim() : 'single'
      if (!id) throw new Error(`CSV 第 ${index + 2} 行缺少 track_id。`)
      if (!grouped.has(id)) grouped.set(id, [])
      grouped.get(id).push(normalizePoint(row))
    })
    groups = [...grouped].map(([track_id, points]) => ({ track_id, points }))
  }
  if (!groups.length || groups.some(group => !Array.isArray(group.points) || !group.points.length)) throw new Error('没有读到有效轨迹点。')
  if (!batch && groups.length !== 1) throw new Error('单条补全输入只能包含一条轨迹。')
  return groups
}

async function requestCompletion(paths) {
  const response = await fetch('/api/path-completion', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ paths }),
  })
  const payload = await response.json().catch(() => ({}))
  if (!response.ok) throw new Error(payload.message || '请求模型补全失败，请稍后重试。')
  return payload.results ?? []
}

async function completeSingle() {
  try {
    busy.value = true
    activeTask.value = 'single'
    const [input] = parseText(singleText.value)
    const [result] = await requestCompletion([input])
    if (result.error) throw new Error(result.error)
    singleResult.value = result
    await drawPaths([result])
  } catch (error) {
    alert(error instanceof Error ? error.message : '单条路径补全失败。')
  } finally {
    busy.value = false
    activeTask.value = ''
  }
}

async function handleBatchFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  batchFileName.value = file.name
  batchResults.value = []
  batchMessage.value = ''
  try {
    const text = await file.text()
    batchPaths.value = parseText(text, true)
    batchMessage.value = `已读取 ${batchPaths.value.length} 条轨迹，可以开始补全。`
  } catch (error) {
    batchPaths.value = []
    batchMessage.value = error instanceof Error ? error.message : '文件读取失败。'
    batchResults.value = [{ track_id: '文件', error: batchMessage.value }]
  }
}

async function completeBatch() {
  if (!batchPaths.value.length) return
  try {
    busy.value = true
    activeTask.value = 'batch'
    batchResults.value = await requestCompletion(batchPaths.value)
    const completed = batchResults.value.filter(item => !item.error)
    const pointCount = completed.reduce((sum, item) => sum + item.points.length, 0)
    batchMessage.value = `批量处理完成：成功 ${completed.length} 条，失败 ${batchErrors.value.length} 条；成功结果共 ${pointCount} 个轨迹点。`
    if (completed.length) await drawPaths([completed[0]])
  } catch (error) {
    batchMessage.value = error instanceof Error ? error.message : '批量补全失败。'
  } finally {
    busy.value = false
    activeTask.value = ''
  }
}

function flattenResults(results) {
  return results.filter(item => !item.error).flatMap(item => item.points.map(point => ({
    track_id: item.track_id,
    timestamp: point.timestamp,
    longitude: point.longitude,
    latitude: point.latitude,
    filled: point.filled,
  })))
}

function saveFile(rows, format, name) {
  if (!rows.length) return alert('暂无可导出的补全结果。')
  const safeFormat = format === 'json' ? 'json' : 'csv'
  const content = safeFormat === 'json' ? JSON.stringify(rows, null, 2) : `\uFEFF${Papa.unparse(rows)}`
  const mime = safeFormat === 'json' ? 'application/json;charset=utf-8' : 'text/csv;charset=utf-8'
  const blob = new Blob([content], { type: mime })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `${name}.${safeFormat}`
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  // Keep the blob URL alive long enough for Chromium/Edge to start the download.
  window.setTimeout(() => URL.revokeObjectURL(url), 1500)
}

function downloadSingle() {
  saveFile(flattenResults([singleResult.value]), singleExportType.value, 'single_path_completed')
}

function downloadBatch() {
  saveFile(flattenResults(batchResults.value), batchExportType.value, 'batch_paths_completed')
}

function clearOverlays() {
  overlays.forEach(overlay => map?.remove(overlay))
  overlays = []
}

function drawPaths(results) {
  if (!map || !window.AMap) return Promise.resolve()
  clearOverlays()
  const points = results[0]?.points ?? []
  if (points.length < 2) return Promise.resolve()
  const gpsPoints = points.map(point => [point.longitude, point.latitude])
  return new Promise(resolve => {
    AMap.convertFrom(gpsPoints, 'gps', (status, result) => {
      const displayPoints = status === 'complete' && result?.locations?.length
        ? result.locations.map(location => [location.lng, location.lat])
        : gpsPoints
      const segments = []
      for (let index = 0; index < points.length - 1; index += 1) {
        const type = points[index].filled || points[index + 1].filled ? 'completed' : 'original'
        let segment = segments.at(-1)
        if (!segment || segment.type !== type) {
          segment = { type, path: [displayPoints[index], displayPoints[index + 1]] }
          segments.push(segment)
        } else {
          segment.path.push(displayPoints[index + 1])
        }
      }

      const originalLines = segments.filter(segment => segment.type === 'original').map(segment => new AMap.Polyline({
        path: segment.path,
        strokeColor: '#2f8064',
        strokeWeight: 5,
        strokeOpacity: 0.95,
        lineJoin: 'round',
      }))
      const completedSegments = segments.filter(segment => segment.type === 'completed')
      const completedOutlines = completedSegments.map(segment => new AMap.Polyline({
        path: segment.path,
        strokeColor: '#17212b',
        strokeWeight: 8,
        strokeOpacity: 0.95,
        lineJoin: 'round',
      }))
      const completedLines = completedSegments.map(segment => new AMap.Polyline({
        path: segment.path,
        strokeColor: '#2878e8',
        strokeWeight: 4,
        strokeOpacity: 1,
        lineJoin: 'round',
      }))
      const originalIndexes = points.map((point, index) => !point.filled ? index : -1).filter(index => index >= 0)
      const markerStride = Math.max(1, Math.ceil(originalIndexes.length / 1500))
      const originalMarkers = originalIndexes.filter((_, index) => index % markerStride === 0).map(index => new AMap.CircleMarker({
        center: displayPoints[index],
        radius: 5,
        strokeColor: '#fff',
        strokeWeight: 1.5,
        fillColor: '#f4c542',
        fillOpacity: 1,
        zIndex: 120,
      }))
      const filledMarkers = points.map((point, index) => point.filled ? new AMap.CircleMarker({
        center: displayPoints[index],
        radius: 6,
        strokeColor: '#fff',
        strokeWeight: 1.5,
        fillColor: '#8b1e2d',
        fillOpacity: 1,
        zIndex: 130,
      }) : null).filter(Boolean)
      overlays = [...originalLines, ...completedOutlines, ...completedLines, ...originalMarkers, ...filledMarkers]
      map.add(overlays)
      map.setFitView(overlays, false, [32, 32, 32, 32])
      resolve()
    })
  })
}
</script>

<style scoped>
.completion-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 3fr);
  align-items: start;
  align-content: start;
  gap: 20px;
  min-height: 100vh;
  padding: clamp(16px, 3vw, 28px);
  background: #f5f7fb;
}
.left-panel { min-width: 0; }
.back { display: inline-block; margin: 0 0 22px; color: #2563eb; text-decoration: none; }
h1 { margin: 0 0 12px; color: #1f2937; font-size: 30px; }
.desc { margin: 0 0 24px; color: #667085; line-height: 1.65; }
.section { margin-bottom: 20px; padding: 22px; border-radius: 14px; background: #fff; box-shadow: 0 2px 10px rgb(0 0 0 / 6%); }
.query-heading { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: 8px; margin-bottom: 12px; }
h2 { margin: 0; color: #2563eb; font-size: 21px; line-height: 1.3; }
.section-hint,.preview-hint { margin: 0 0 12px; color: #68756e; font-size: 13px; line-height: 1.55; }
button { border: 0; border-radius: 8px; padding: 11px 16px; background: #2563eb; color: #fff; font-size: 14px; cursor: pointer; }
button:hover:not(:disabled) { background: #1d4ed8; }
button:disabled { opacity: .6; cursor: wait; }
.query-action { white-space: nowrap; }
.trajectory-input { box-sizing: border-box; display: block; width: 100%; min-height: 170px; padding: 12px; resize: vertical; border: 1px solid #d1d5db; border-radius: 9px; color: #273444; background: #fbfdff; font: 12px/1.55 Consolas, 'Courier New', monospace; }
.result-summary { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 6px 12px; margin-top: 12px; padding: 12px; border: 1px solid #a7f3d0; border-radius: 9px; background: #ecfdf5; color: #047857; font-size: 13px; }
.export-row { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 8px; margin-top: 12px; }
select,.file-input { box-sizing: border-box; width: 100%; min-width: 0; padding: 10px; border: 1px solid #d1d5db; border-radius: 8px; background: #fff; }
.secondary-action { white-space: nowrap; background: #2f8064; }
.secondary-action:hover:not(:disabled) { background: #276d55; }
.batch-heading .file-help-button { grid-column: 1 / -1; justify-self: start; }
button.file-help-button { width: auto; padding: 4px 9px; border: 1px solid #a8aeb8; border-radius: 4px; background: #f3f4f6; color: #1f2937; font-size: 13px; }
button.file-help-button:hover { background: #e5e7eb; }
.file-help-dialog { box-sizing: border-box; width: min(680px, calc(100% - 32px)); max-height: 82vh; margin: auto; overflow-y: auto; padding: 24px; border: 1px solid #d1d5db; border-radius: 14px; color: #263238; line-height: 1.6; }
.file-help-dialog::backdrop { background: rgb(15 23 42 / 48%); }
.file-help-dialog h3 { margin-top: 0; }
.file-help-dialog ul { padding-left: 22px; }
.file-help-dialog form { margin-top: 18px; }
.file-input { padding: 12px; }
.file-name { margin-top: 10px; color: #52615a; font-size: 13px; overflow-wrap: anywhere; }
.batch-message { margin-top: 12px; padding: 12px; border: 1px solid #a7f3d0; border-radius: 9px; background: #ecfdf5; color: #047857; font-size: 14px; line-height: 1.5; }
.batch-message.error { border-color: #fecaca; background: #fff7f7; color: #b42318; }
.error-list { margin-top: 14px; padding: 12px; border-radius: 9px; background: #fff7f7; color: #8c2923; font-size: 13px; }
.error-list p { margin: 6px 0; overflow-wrap: anywhere; }
.error-list small { color: #667085; }
.preview-hint { margin: 12px 0 0; }
.result-preview { max-height: 240px; overflow: auto; margin-top: 12px; border: 1px solid #e5eaf2; border-radius: 8px; }
.preview-header,.preview-row { display: grid; grid-template-columns: 1.8fr 1fr 1fr .8fr; gap: 6px; padding: 7px; border-bottom: 1px solid #edf0f2; font-size: 11px; }
.preview-header { position: sticky; top: 0; background: #f7faf8; color: #2f8064; font-weight: 700; }
.preview-row span { min-width: 0; overflow-wrap: anywhere; }
.result-preview small { display: block; padding: 7px; color: #667085; }
.map-panel { box-sizing: border-box; display: flex; min-width: 0; flex-direction: column; align-self: stretch; contain: size; padding: clamp(12px, 2vw, 20px); border: 1px solid #e5e7eb; border-radius: 16px; background: #fff; }
.map-panel h2 { margin-bottom: 12px; color: #1f2937; }
#completion-map { width: 100%; min-height: 0; flex: 1; overflow: hidden; border-radius: 12px; }
.map-legend { display: flex; flex-wrap: wrap; gap: 12px 20px; padding: 12px 4px 0; color: #52615a; font-size: 13px; }
.map-legend span { display: inline-flex; align-items: center; gap: 7px; }
.legend-dot { width: 11px; height: 11px; border: 1px solid #fff; border-radius: 50%; background: #f4c542; box-shadow: 0 0 0 1px #d3a923; }
.filled-dot { background: #8b1e2d; box-shadow: 0 0 0 1px #6f1522; }
.legend-line { position: relative; display: inline-block; width: 24px; height: 4px; border-radius: 3px; }
.original-line { background: #2f8064; }
.completed-line { height: 8px; background: #17212b; }
.completed-line::after { position: absolute; inset: 2px 0; border-radius: 3px; background: #2878e8; content: ''; }
@media (max-width: 760px) {
  .completion-page { grid-template-columns: minmax(0, 1fr); }
  .map-panel { min-height: 420px; contain: none; }
}
</style>
