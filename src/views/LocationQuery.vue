<template>
  <div class="location-page">
    <div class="query-panel">
      <router-link to="/academic" class="back">← 返回首页</router-link>

      <h1>地点经纬度查询</h1>
      <p class="desc">
        输入地点名称，查询详细地址和经纬度，并在地图上标记所选地点。
      </p>

      <div class="section">
        <div class="query-heading">
          <h2>单个地点查询</h2>
          <button type="button" class="query-action" @click="searchPlace">查询经纬度</button>
        </div>

        <input
          v-model="placeName"
          type="text"
          placeholder="请输入地点名称，例如：四川师范大学"
        />

        <div v-if="candidateList.length" class="candidate-picker">
          <label for="location-candidate">候选地点</label>
          <select id="location-candidate" v-model="candidateIndex" @change="selectCandidate(candidateList[candidateIndex])">
            <option :value="null" disabled>请选择匹配的地点</option>
            <option v-for="(poi, index) in candidateList" :key="poi.id || index" :value="index">
              {{ poi.name }} — {{ [poi.pname, poi.cityname, poi.adname, poi.address].filter(Boolean).join(' ') }}
            </option>
          </select>
        </div>
      </div>

      <div v-if="singleResult" class="result">
        <h3>查询结果</h3>
        <p>地点名称：{{ singleResult.name }}</p>
        <p v-if="singleResult.address">详细地址：{{ singleResult.address }}</p>
        <p>经度：{{ formatLng(singleResult.lng) }}</p>
        <p>纬度：{{ formatLat(singleResult.lat) }}</p>
      </div>

     <div class="section">
      <div class="query-heading batch-query-heading">
        <h2>批量地点查询</h2>
        <button type="button" class="query-action" @click="batchSearch">批量查询</button>
        <button type="button" class="file-help-button" @click="fileHelpDialog.showModal()">
          查看输入/输出文件详情
        </button>
      </div>

      <dialog ref="fileHelpDialog" class="file-help-dialog" aria-labelledby="file-help-title">
        <h3 id="file-help-title">输入/输出文件要求</h3>
        <h4>输入文件</h4>
        <ul>
          <li>CSV（UTF-8）：第一行表头填写 <code>place</code>，下面每行填写一个地点名称。</li>
          <li>TXT（UTF-8）：不写表头，每行填写一个地点名称，空行会被忽略。</li>
        </ul>
        <h4>输出文件</h4>
        <p>可导出 CSV 或 JSON，字段含义如下：</p>
        <ul>
          <li><code>place</code>：原始输入的地点名称</li>
          <li><code>name</code>：高德地图匹配到的地点名称</li>
          <li><code>address</code>：匹配地点的详细地址</li>
          <li><code>longitude</code>：经度，E 为东经，W 为西经</li>
          <li><code>latitude</code>：纬度，N 为北纬，S 为南纬</li>
        </ul>
        <form method="dialog">
          <button type="submit" class="file-help-button" autofocus>关闭</button>
        </form>
      </dialog>

      <input type="file" accept=".csv,.txt" @change="handleFileUpload" />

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

    <div v-if="batchResults.length > 0" class="result batch-table">
      <h3>批量查询结果</h3>

      <div class="table-header">
        <span>原始地点</span>
        <span>匹配名称</span>
        <span>经度</span>
        <span>纬度</span>
      </div>

      <div
        v-for="item in batchResults"
        :key="item.place"
        class="table-row"
      >
        <span>{{ item.place }}</span>
        <span>{{ item.name }}</span>
        <span>{{ formatLng(item.lng) }}</span>
        <span>{{ formatLat(item.lat) }}</span>
      </div>
    </div>
    </div>

    <section class="map-panel" aria-labelledby="location-map-title">
      <h2 id="location-map-title">地点地图</h2>
      <div id="map-container"></div>
    </section>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { searchLocation } from '../api/amap'
import Papa from 'papaparse'

const fileHelpDialog = ref(null)

const batchMessage = ref('')
const placeName = ref('')
const singleResult = ref(null)
const candidateList = ref([])
const candidateIndex = ref(null)
const fileName = ref('')
const placeList = ref([])
const batchResults = ref([])
const exportType = ref('csv')

let map = null
let marker = null

function formatLng(lng) {
  if (lng === '') return ''
  return `${Math.abs(lng)}°${lng >= 0 ? 'E' : 'W'}`
}

function formatLat(lat) {
  if (lat === '') return ''
  return `${Math.abs(lat)}°${lat >= 0 ? 'N' : 'S'}`
}

onMounted(() => {
  map = new AMap.Map('map-container', {
    zoom: 11,
    center: [104.066541, 30.572269]
  })
})

async function searchPlace() {
  if (!placeName.value) {
    alert('请输入地点名称')
    return
  }

  try {
    const data = await searchLocation(placeName.value)
    candidateIndex.value = null

    if (data.pois && data.pois.length > 0) {
      candidateList.value = data.pois
      singleResult.value = null
    } else {
      candidateList.value = []
      alert('未找到该地点')
    }
  } catch (error) {
    console.error(error)
    alert('查询失败')
  }
}

function selectCandidate(poi) {

  placeName.value = poi.name

  const location = poi.location.split(',')

  const lng = Number(location[0])
  const lat = Number(location[1])

  singleResult.value = {
    name: poi.name,
    address: poi.address,
    lng,
    lat
  }

  showLocationOnMap(lng, lat, poi.name)
}

function showLocationOnMap(lng, lat, name) {
  if (marker) {
    map.remove(marker)
  }

  marker = new AMap.Marker({
    position: [lng, lat],
    title: name
  })

  map.add(marker)
  map.setZoomAndCenter(16, [lng, lat])
}

function handleFileUpload(event) {
  const file = event.target.files[0]

  if (!file) return

  fileName.value = file.name

  Papa.parse(file, {
    header: true,
    skipEmptyLines: true,
    complete: (result) => {
      if (result.data.length > 0 && result.data[0].place) {
        placeList.value = result.data.map(row => row.place).filter(Boolean)
      } else {
        const reader = new FileReader()

        reader.onload = (e) => {
          placeList.value = e.target.result
            .split(/\r?\n/)
            .map(line => line.trim())
            .filter(Boolean)
        }

        reader.readAsText(file)
      }
    }
  })
}

async function batchSearch() {
  if (placeList.value.length === 0) {
    alert('请先上传地点文件')
    return
  }

  batchResults.value = []

  for (const place of placeList.value) {
    try {
      const data = await searchLocation(place)

      if (data.pois && data.pois.length > 0) {
        const poi = data.pois[0]
        const [lng, lat] = poi.location.split(',').map(Number)

        batchResults.value.push({
          place,
          name: poi.name,
          address: poi.address,
          lng,
          lat
        })
      } else {
        batchResults.value.push({
          place,
          name: '未找到',
          address: '',
          lng: '',
          lat: ''
        })
      }
    } 
   
    catch (error) {
      batchResults.value.push({
        place,
        name: '查询失败',
        address: '',
        lng: '',
        lat: ''
      })
    }
  }
   batchMessage.value = `批量查询完成，共处理 ${batchResults.value.length} 条地点数据。`
}


function exportResult() {
  if (batchResults.value.length === 0) {
    alert('暂无可导出的结果')
    return
  }

  if (exportType.value === 'csv') {
    exportCSV()
  } else {
    exportJSON()
  }

  alert(`导出成功，文件格式为 ${exportType.value.toUpperCase()}，内容包含原始地点、匹配名称、地址、经度和纬度。`)
}

function getExportData() {
  return batchResults.value.map(item => ({
    place: item.place,
    name: item.name,
    address: item.address,
    longitude: item.lng === '' ? '' : formatLng(item.lng),
    latitude: item.lat === '' ? '' : formatLat(item.lat)
  }))
}

function exportCSV() {
  const csv = Papa.unparse(getExportData())
  downloadFile(csv, 'location_result.csv', 'text/csv;charset=utf-8;')
}

function exportJSON() {
  const json = JSON.stringify(getExportData(), null, 2)
  downloadFile(json, 'location_result.json', 'application/json;charset=utf-8;')
}

function downloadFile(content, fileName, type) {
  const blob = new Blob([content], { type })
  const url = URL.createObjectURL(blob)

  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  a.click()

  URL.revokeObjectURL(url)
}

</script>

<style scoped>
.query-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.query-heading h2 {
  margin: 0;
  font-size: 1.25rem;
  line-height: 1.3;
  font-weight: 700;
}

.query-heading .query-action {
  width: auto;
  margin: 0 0 0 auto;
  padding: 8px 12px;
  white-space: nowrap;
}

.batch-query-heading {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
}

.batch-query-heading .file-help-button {
  grid-column: 1 / -1;
  justify-self: start;
}

button.file-help-button {
  width: auto;
  padding: 3px 8px;
  border: 1px solid #a8aeb8;
  border-radius: 4px;
  background: #f3f4f6;
  color: #1f2937;
  font-size: 13px;
}

button.file-help-button:hover {
  background: #e5e7eb;
}

.file-help-dialog {
  margin: auto;
  width: min(32rem, calc(100% - 32px));
  padding: 24px;
  border: 1px solid #d1d5db;
  border-radius: 12px;
  line-height: 1.6;
}

.file-help-dialog::backdrop {
  background: rgb(15 23 42 / 45%);
}

.file-help-dialog ul {
  padding-inline-start: 20px;
  margin-bottom: 12px;
}

.location-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 3fr);
  align-items: start;
  align-content: start;
  gap: 20px;
  min-height: 100vh;
  padding: clamp(16px, 3vw, 28px);
  background-color: #f5f7fb;
}

.query-panel,
.map-panel {
  width: 100%;
}

.map-panel {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  padding: clamp(12px, 2vw, 20px);
  background: white;
  border: 1px solid #e5e7eb;
  border-radius: 16px;
}

@media (max-width: 760px) {
  .location-page {
    grid-template-columns: minmax(0, 1fr);
  }

}

.map-panel h2 {
  margin-bottom: 12px;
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
#map-container {
  width: 100%;
  height: clamp(320px, 60vh, 640px);
  border-radius: 12px;
  overflow: hidden;
}

@media (width > 760px) {
  .map-panel {
    align-self: stretch;
    contain: size;
  }

  #map-container {
    flex: 1;
    min-height: 0;
    height: auto;
  }
}

.export-select {
  width: 100%;
  padding: 12px;
  margin: 14px 0;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
}

.batch-table {
  max-height: 360px;
  overflow-y: auto;
}

.table-header,
.table-row {
  display: grid;
  grid-template-columns: 1.2fr 1.2fr 1fr 1fr;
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

.candidate-picker {
  margin-top: 16px;
}

.candidate-picker label {
  display: block;
  margin-bottom: 8px;
  color: #2563eb;
  font-weight: 600;
}

.candidate-picker select {
  width: 100%;
  padding: 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: #f8fbff;
  font: inherit;
}

.result p {
  margin-bottom: 8px;
  color: #333;
}

.file-result {
  margin-top: 12px;
  color: #555;
}
</style>
