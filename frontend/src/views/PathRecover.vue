<template>
  <div class="recover-page">
    <div class="left-panel">
      <router-link to="/academic" class="back">← 返回首页</router-link>

      <h1>时空轨迹重建</h1>
      <p class="desc">
        输入起终点经纬度和出行时间，再选择速度变化方式，重建每一分钟的位置轨迹。
      </p>

      <div class="section">
        <div class="query-heading">
          <h2>单条时空轨迹重建</h2>
          <button type="button" class="query-action" @click="recoverPath">重建轨迹</button>
        </div>

        <div class="time-fields">
          <label>出发时间<input v-model="startTime" type="time" /></label>
          <label>终止时间<input v-model="endTime" type="time" /></label>
        </div>

        <div class="coordinate-heading">起点经纬度</div>
        <div class="coordinate-grid">
          <input v-model="startLng" type="number" aria-label="起点经度" placeholder="经度" />
          <select v-model="startLngDir" aria-label="起点经度方向">
            <option value="E">东经 E</option>
            <option value="W">西经 W</option>
          </select>
          <input v-model="startLat" type="number" aria-label="起点纬度" placeholder="纬度" />
          <select v-model="startLatDir" aria-label="起点纬度方向">
            <option value="N">北纬 N</option>
            <option value="S">南纬 S</option>
          </select>
        </div>

        <div class="coordinate-heading">终点经纬度</div>
        <div class="coordinate-grid">
          <input v-model="endLng" type="number" aria-label="终点经度" placeholder="经度" />
          <select v-model="endLngDir" aria-label="终点经度方向">
            <option value="E">东经 E</option>
            <option value="W">西经 W</option>
          </select>
          <input v-model="endLat" type="number" aria-label="终点纬度" placeholder="纬度" />
          <select v-model="endLatDir" aria-label="终点纬度方向">
            <option value="N">北纬 N</option>
            <option value="S">南纬 S</option>
          </select>
        </div>

        <label class="label" for="recover-profile-mode">速度变化方式</label>
        <select id="recover-profile-mode" v-model="profileMode" class="mode-select">
          <option value="custom">自定义速度函数</option>
          <option value="smart">快捷智能波动</option>
          <option value="code">用户编写函数代码</option>
        </select>

        <template v-if="profileMode === 'smart'">
          <div class="speed-constraints">
            <label>
              μ（分布均值/对称轴，km/h）
              <input v-model="speedMeanKmh" type="number" min="0.1" step="1" placeholder="留空按路线平均速度" />
            </label>
            <label>
              σ（标准差，km/h）
              <input v-model="speedSigmaKmh" type="number" min="0" max="100" step="1" />
              <small class="constraint-range">范围：0–100 km/h</small>
            </label>
            <label>
              最低速度下限（km/h）
              <input v-model="speedMinKmh" type="number" min="0.1" step="1" />
            </label>
            <label>
              最高速度上限（km/h）
              <input v-model="speedMaxKmh" type="number" min="0.1" step="1" />
            </label>
          </div>
          <p class="field-hint">μ 是正态分布速度轴上的均值，σ 控制随机速度的离散程度，单位均为 km/h。σ 越小，抽样速度越集中在 μ 附近；σ 越大，速度起伏越明显，也越容易触及最低/最高速度限制。σ 范围为 0–100 km/h（0 表示不产生随机起伏）。系统每分钟独立抽样、限制速度范围并整体校正，使总路程与总时长吻合。μ 留空时按路线平均速度取值。</p>
        </template>
        <div v-else-if="profileMode === 'custom'" class="custom-profile-fields">
          <label class="label" for="recover-speed-function">速度与时间函数</label>
          <input
            id="recover-speed-function"
            v-model="speedFunctionExpression"
            type="text"
            maxlength="200"
            placeholder="例如：60 + 15 * sin(2 * pi * t / T)"
            autocomplete="off"
            spellcheck="false"
          />
          <p class="field-hint">
            t 表示出发后的分钟数，T 表示总分钟数；系统在每分钟区间中点计算函数。支持 pi、sin、cos、abs、sqrt、log、exp、min、max、pow 等函数。函数值必须始终大于 0，系统会按实际道路距离和总时长整体校准曲线。
          </p>
        </div>
        <div v-else class="custom-profile-fields">
          <label class="label" for="recover-speed-code">速度函数代码</label>
          <textarea
            id="recover-speed-code"
            v-model="speedFunctionCode"
            rows="8"
            maxlength="4000"
            spellcheck="false"
            aria-describedby="speed-code-hint"
          ></textarea>
          <p id="speed-code-hint" class="field-hint">
            函数只运行一次并返回时间—速度控制点列表，不会逐分钟调用。minute 是出发后的分钟数，T 是总分钟数，speed 是相对速度权重；点之间按直线插值，首尾以最近控制点延伸。系统会按道路长度和总时长整体校准。
          </p>
        </div>

        <details class="mode-help">
          <summary>查看三种模式的用法和函数代码示例</summary>
          <h3>1. 自定义速度函数</h3>
          <p>输入一个关于 t、T 的数学表达式，例如 <code>60 + 15 * sin(2 * pi * t / T)</code>。t 是出发后的分钟数，T 是本次恢复的总分钟数。</p>
          <h3>2. 快捷智能波动</h3>
          <p>无需编写函数。每分钟的速度从以 μ 为均值、σ 为标准差的正态分布中随机抽取，再限制在设定上下限内。μ 是速度值，不是时间；σ 的单位也是 km/h。路线距离和时长固定，因此抽样后会统一校正总速度和，同时保持上下限。</p>
          <pre><code>speed[i] ~ Normal(μ, σ²)
speed[i] = clamp(speed[i], minSpeed, maxSpeed)
speed[i] = boundedAdjust(speed[i], routeAverageSpeed)</code></pre>
          <h3>3. 用户编写函数代码</h3>
          <p>函数签名固定为 <code>speedProfile(T)</code>，一次性返回若干个时间—速度控制点。可使用变量 T 和本页支持的数学函数；控制点之间会线性插值，不需要为每一分钟单独写点：</p>
          <pre><code>function speedProfile(T) {
  const speedList = [
    { minute: 0, speed: 0.8 },
    { minute: T * 0.25, speed: 1.3 },
    { minute: T * 0.7, speed: 0.9 },
    { minute: T, speed: 1.1 }
  ];
  return speedList;
}</code></pre>
          <p>minute 必须在 0 到 T 之间；speed 必须大于 0。列表中的速度是相对权重，系统会自动缩放为符合实际路线长度和总时长的速度。</p>
          <h3>批量恢复原有的随机权重实现</h3>
          <pre><code>function generateFluctuatedPathByRoute(path, totalMinutes, fluctuation) {
  const weights = [];
  for (let i = 0; i &lt; totalMinutes; i++) {
    const randomFactor = 1 + (Math.random() * 2 - 1) * fluctuation;
    weights.push(Math.max(0.1, randomFactor));
  }
  return generatePathByWeights(path, weights);
}</code></pre>
          <ul>
            <li><code>path</code>：高德返回的实际道路坐标序列。</li>
            <li><code>totalMinutes</code>：出发到终止的分钟数。</li>
            <li><code>fluctuation</code>：随机起伏强度，范围 0–1。</li>
            <li><code>weights</code>：每分钟路段的相对速度权重。</li>
          </ul>
        </details>
      </div>

      <div v-if="recoverResult" class="result">
        <div class="result-heading">
          <h3>轨迹重建结果</h3>
          <button
            v-if="minutePoints.length > 1"
            type="button"
            class="chart-toggle"
            @click="speedChartDialog?.showModal()"
          >
            查看速度折线图
          </button>
        </div>
        <p><strong>总时间：</strong>{{ recoverResult.totalMinutes }} 分钟</p>
        <p><strong>路径总长度：</strong>{{ recoverResult.distance }} km</p>
        <p><strong>平均速度：</strong>{{ recoverResult.avgSpeed }} km/h</p>

      </div>

      <dialog ref="speedChartDialog" class="speed-chart-dialog" aria-labelledby="speed-chart-title" @click.self="closeSpeedChartDialog">
        <div class="speed-chart-dialog-heading">
          <h3 id="speed-chart-title">速度变化折线图</h3>
          <button type="button" class="chart-close" aria-label="关闭速度折线图" @click="closeSpeedChartDialog">×</button>
        </div>
        <div class="speed-chart" role="img" aria-label="单条时空轨迹重建速度折线图">
          <div class="chart-title">逐分钟速度变化 <span>km/h</span></div>
          <svg viewBox="0 0 640 260" preserveAspectRatio="none" aria-hidden="true">
            <line v-for="tick in speedChartTicks" :key="`grid-${tick}`" x1="54" :y1="speedChartY(tick)" x2="620" :y2="speedChartY(tick)" class="chart-grid" />
            <text v-for="tick in speedChartTicks" :key="`label-${tick}`" x="46" :y="speedChartY(tick) + 4" text-anchor="end" class="chart-axis-label">{{ tick }}</text>
            <polyline :points="speedChartPolyline" class="chart-line" />
            <circle v-for="(point, index) in minutePoints" :key="`speed-point-${index}`" :cx="speedChartX(index)" :cy="speedChartY(Number(point.speed))" r="3" class="chart-point">
              <title>{{ point.time }} · {{ point.speed }} km/h</title>
            </circle>
            <text x="54" y="250" class="chart-axis-label">{{ minutePoints[0]?.time }}</text>
            <text x="620" y="250" text-anchor="end" class="chart-axis-label">{{ minutePoints[minutePoints.length - 1]?.time }}</text>
          </svg>
        </div>
      </dialog>

      <div v-if="minutePoints.length > 0" class="result minute-table">
        <h3>每分钟路径点</h3>

        <div class="table-header">
            <span>时间</span>
            <span>经度</span>
            <span>纬度</span>
            <span>速度</span>
        </div>

        <div
          v-for="point in minutePoints"
          :key="point.time"
          class="table-row"
        >
          <span>{{ point.time }}</span>
          <span>{{ formatLng(point.lng) }}</span>
          <span>{{ formatLat(point.lat) }}</span>
          <span>{{ point.speed }} km/h</span>
        </div>
      </div>


      <div class="section">
      <div class="query-heading batch-heading">
        <h2>批量时空轨迹重建</h2>
        <button type="button" class="query-action" @click="batchRecover">批量重建</button>
        <button type="button" class="file-help-button" @click="fileHelpDialog.showModal()">查看输入/输出文件详情</button>
      </div>

      <dialog ref="fileHelpDialog" class="file-help-dialog" aria-labelledby="recover-file-title">
        <h3 id="recover-file-title">输入/输出文件详情</h3>
        <h4>输入文件</h4>
        <p>上传带表头的 CSV 文件，每行填写一条待恢复的轨迹。</p>
        <ul>
          <li><code>track_id</code> 为轨迹编号。</li>
          <li><code>start_time</code> 和 <code>end_time</code> 为出发和终止时间，例如 08:00 和 08:30。</li>
          <li><code>start_lng</code>、<code>end_lng</code> 为经度数值，<code>start_lng_dir</code>、<code>end_lng_dir</code> 填 E 或 W。</li>
          <li><code>start_lat</code>、<code>end_lat</code> 为纬度数值，<code>start_lat_dir</code>、<code>end_lat_dir</code> 填 N 或 S。</li>
          <li><code>fluctuation</code> 为可选的速度波动强度，范围 0–1，留空默认 0.4。数值越大，速度波动越明显。</li>
        </ul>
        <h4>输出文件</h4>
        <p>CSV 每行或 JSON 数组中的每一项对应一个恢复出的轨迹点。</p>
        <ul>
          <li><code>track_id</code> 为轨迹编号，<code>time</code> 为轨迹点对应的时刻。</li>
          <li><code>longitude</code> 和 <code>latitude</code> 为带方向的经纬度。</li>
          <li><code>minute</code> 为出发后经过的分钟数，从 0 开始。</li>
          <li><code>speed_kmh</code> 为估算速度，单位为 km/h。</li>
        </ul>
        <form method="dialog">
          <button type="submit" class="file-help-button" autofocus>关闭</button>
        </form>
      </dialog>

      <input type="file" accept=".csv" aria-label="上传批量时空轨迹重建文件" @change="handleFileUpload" />

      <div v-if="fileName" class="file-result">
        已选择文件：{{ fileName }}
      </div>

      <select v-model="exportType" class="export-select" aria-label="导出格式">
        <option value="csv">导出 CSV</option>
        <option value="json">导出 JSON</option>
      </select>

      <button @click="exportResult">导出结果</button>
    </div>

    <div v-if="batchMessage" class="notice">
      {{ batchMessage }}
    </div>

    <div v-if="batchRecoverResults.length > 0" class="result batch-table">
      <h3>批量轨迹重建结果</h3>

      <div class="table-header">
        <span>轨迹编号</span>
        <span>时间</span>
        <span>经度</span>
        <span>纬度</span>
        <span>速度</span>
      </div>

      <div
        v-for="item in batchRecoverResults.slice(0, 100)"
        :key="item.track_id + item.time"
        class="table-row"
      >
        <span>{{ item.track_id }}</span>
        <span>{{ item.time }}</span>
        <span>{{ item.longitude }}</span>
        <span>{{ item.latitude }}</span>
        <span>{{ item.speed_kmh }} km/h</span>
      </div>

      <p class="table-tip">
        页面仅预览前 100 条结果，完整数据请通过导出文件查看。
      </p>

      </div>
    </div>

    <section class="right-map" aria-labelledby="recover-map-title">
      <h2 id="recover-map-title">时空轨迹重建地图</h2>
      <div id="recover-map"></div>
    </section>

  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import Papa from 'papaparse'
import { searchDrivingRoute } from '../api/amap'

const startTime = ref('')
const endTime = ref('')

const batchRecoverList = ref([])
const batchRecoverResults = ref([])
const batchMessage = ref('')
const exportType = ref('csv')
const fileHelpDialog = ref(null)
const startLng = ref('')
const startLat = ref('')
const endLng = ref('')
const endLat = ref('')

const startLngDir = ref('E')
const startLatDir = ref('N')
const endLngDir = ref('E')
const endLatDir = ref('N')

const profileMode = ref('smart')
const speedMeanKmh = ref('')
const speedSigmaKmh = ref(10)
const speedMinKmh = ref(10)
const speedMaxKmh = ref(100)
const speedFunctionExpression = ref('60 + 15 * sin(2 * pi * t / T)')
const speedFunctionCode = ref(`function speedProfile(T) {
  const speedList = [
    { minute: 0, speed: 0.8 },
    { minute: T * 0.25, speed: 1.3 },
    { minute: T * 0.7, speed: 0.9 },
    { minute: T, speed: 1.1 }
  ];
  return speedList;
}`)

const recoverResult = ref(null)
const minutePoints = ref([])
const speedChartDialog = ref(null)
const fileName = ref('')

const speedChartTicks = computed(() => {
  const maxSpeed = Math.max(1, ...minutePoints.value.map(point => Number(point.speed) || 0))
  const chartMax = Math.ceil(maxSpeed / 4) * 4 || 4
  return [0, 1, 2, 3, 4].map(step => (chartMax / 4) * step)
})

function getSpeedChartMax() {
  const maxSpeed = Math.max(1, ...minutePoints.value.map(point => Number(point.speed) || 0))
  return Math.ceil(maxSpeed / 4) * 4 || 4
}

function speedChartX(index) {
  const count = Math.max(1, minutePoints.value.length - 1)
  return 54 + (index / count) * 566
}

function speedChartY(speed) {
  return 218 - (Math.max(0, speed) / getSpeedChartMax()) * 190
}

function getSpeedChartPolyline() {
  return minutePoints.value
    .map((point, index) => `${speedChartX(index)},${speedChartY(Number(point.speed) || 0)}`)
    .join(' ')
}

const speedChartPolyline = computed(getSpeedChartPolyline)

let map = null
let routeLine = null
let startMarker = null
let endMarker = null
let startCircle = null
let endCircle = null

onMounted(() => {
  map = new AMap.Map('recover-map', {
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

function getMinuteDiff(start, end) {
  const [startHour, startMinute] = start.split(':').map(Number)
  const [endHour, endMinute] = end.split(':').map(Number)

  let startTotal = startHour * 60 + startMinute
  let endTotal = endHour * 60 + endMinute

  if (endTotal <= startTotal) {
    endTotal += 24 * 60
  }

  return endTotal - startTotal
}

function addMinutesToTime(timeString, minutesToAdd) {
  const [hour, minute] = timeString.split(':').map(Number)

  const totalMinutes = hour * 60 + minute + minutesToAdd

  const finalHour = Math.floor((totalMinutes % (24 * 60)) / 60)
  const finalMinute = totalMinutes % 60

  return `${String(finalHour).padStart(2, '0')}:${String(finalMinute).padStart(2, '0')}`
}

async function recoverPath() {
  if (
    !startTime.value ||
    !endTime.value ||
    !startLng.value ||
    !startLat.value ||
    !endLng.value ||
    !endLat.value
  ) {
    alert('请完整填写时间和经纬度')
    return
  }

  const totalMinutes = getMinuteDiff(startTime.value, endTime.value)

  if (totalMinutes <= 0) {
    alert('终止时间必须晚于出发时间')
    return
  }

  const sLng = convertCoordinate(startLng.value, startLngDir.value)
  const sLat = convertCoordinate(startLat.value, startLatDir.value)
  const eLng = convertCoordinate(endLng.value, endLngDir.value)
  const eLat = convertCoordinate(endLat.value, endLatDir.value)

  if (
    isNaN(sLng) ||
    isNaN(sLat) ||
    isNaN(eLng) ||
    isNaN(eLat)
  ) {
    alert('经纬度格式不正确')
    return
  }

  try {
    const origin = `${sLng},${sLat}`
    const destination = `${eLng},${eLat}`

    const routeData = await searchDrivingRoute(origin, destination)

    if (
      !routeData.route ||
      !routeData.route.paths ||
      routeData.route.paths.length === 0
    ) {
      alert('未查询到真实道路路线')
      return
    }

    const pathInfo = routeData.route.paths[0]
    const realRoadPath = getRoutePath(pathInfo.steps)

    let points
    if (profileMode.value === 'custom') {
      const customWeights = getCustomSpeedWeights(speedFunctionExpression.value, totalMinutes)
      points = generatePathByWeights(realRoadPath, customWeights)
    } else if (profileMode.value === 'code') {
      const customWeights = getSpeedWeightsFromCode(speedFunctionCode.value, totalMinutes)
      points = generatePathByWeights(realRoadPath, customWeights)
    } else {
      const routeDistanceKm = calculatePathDistance(realRoadPath) / 1000
      const averageSpeedKmh = routeDistanceKm / (totalMinutes / 60)
      const meanSpeed = speedMeanKmh.value === ''
        ? averageSpeedKmh
        : Number(speedMeanKmh.value)
      const gaussianSpeeds = generateGaussianSpeedSamples({
        totalMinutes,
        meanSpeed,
        sigmaSpeed: Number(speedSigmaKmh.value),
        minSpeed: Number(speedMinKmh.value),
        maxSpeed: Number(speedMaxKmh.value),
        averageSpeed: averageSpeedKmh
      })
      points = generatePathByWeights(realRoadPath, gaussianSpeeds)
    }

    minutePoints.value = points.map((point, index) => {
    let speed = 0

    if (index > 0) {
        const distance = AMap.GeometryUtil.distance(points[index - 1], point) / 1000
        speed = distance * 60
    }

    return {
        time: addMinutesToTime(startTime.value, index),
        lng: point[0],
        lat: point[1],
        speed: speed.toFixed(2)
    }
    })

    const distance = Number(pathInfo.distance) / 1000
    const avgSpeed = distance / (totalMinutes / 60)

    recoverResult.value = {
      totalMinutes,
      distance: distance.toFixed(2),
      avgSpeed: avgSpeed.toFixed(2)
    }

    drawRecoverPath(points)
  } catch (error) {
    console.error(error)
    alert(error instanceof Error ? error.message : '路径恢复失败')
  }
}

function closeSpeedChartDialog() {
  speedChartDialog.value?.close()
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

function generateFluctuatedPathByRoute(path, totalMinutes, fluctuation) {
  const weights = []

  for (let i = 0; i < totalMinutes; i++) {
    const randomFactor = 1 + (Math.random() * 2 - 1) * fluctuation
    weights.push(Math.max(0.1, randomFactor))
  }

  return generatePathByWeights(path, weights)
}

function generateGaussianSpeedSamples({ totalMinutes, meanSpeed, sigmaSpeed, minSpeed, maxSpeed, averageSpeed }) {
  if (!Number.isFinite(minSpeed) || !Number.isFinite(maxSpeed) || minSpeed <= 0 || maxSpeed < minSpeed) {
    throw new Error('请设置有效的最低速度和最高速度，且最高速度不能低于最低速度。')
  }
  if (!Number.isFinite(meanSpeed) || meanSpeed < minSpeed || meanSpeed > maxSpeed) {
    throw new Error('正态分布均值 μ 必须位于最低速度和最高速度范围内。')
  }
  if (!Number.isFinite(sigmaSpeed) || sigmaSpeed < 0) {
    throw new Error('正态分布标准差 σ 必须是大于或等于 0 的数值。')
  }
  if (!Number.isFinite(averageSpeed) || averageSpeed < minSpeed || averageSpeed > maxSpeed) {
    throw new Error(`当前路线平均速度约为 ${Number(averageSpeed).toFixed(2)} km/h，必须位于最低速度与最高速度之间。`)
  }

  const samples = Array.from({ length: totalMinutes }, () => {
    const u1 = Math.max(Number.EPSILON, Math.random())
    const u2 = Math.random()
    const standardNormal = Math.sqrt(-2 * Math.log(u1)) * Math.cos(2 * Math.PI * u2)
    return Math.min(maxSpeed, Math.max(minSpeed, meanSpeed + sigmaSpeed * standardNormal))
  })

  if (minSpeed === maxSpeed) return samples.map(() => minSpeed)

  let lowOffset = minSpeed - Math.max(...samples)
  let highOffset = maxSpeed - Math.min(...samples)
  for (let iteration = 0; iteration < 70; iteration++) {
    const offset = (lowOffset + highOffset) / 2
    const adjustedAverage = samples.reduce(
      (sum, speed) => sum + Math.min(maxSpeed, Math.max(minSpeed, speed + offset)),
      0
    ) / totalMinutes
    if (adjustedAverage < averageSpeed) lowOffset = offset
    else highOffset = offset
  }

  const correction = (lowOffset + highOffset) / 2
  return samples.map(speed => Math.min(maxSpeed, Math.max(minSpeed, speed + correction)))
}

function generatePathByWeights(path, weights) {
  const totalDistance = calculatePathDistance(path)
  const weightSum = weights.reduce((sum, value) => sum + value, 0)

  if (!path.length || !weights.length || !Number.isFinite(weightSum) || weightSum <= 0) {
    throw new Error('速度曲线或道路路线无效')
  }

  const result = [path[0]]

  let currentDistance = 0

  for (let i = 0; i < weights.length; i++) {
    currentDistance += totalDistance * (weights[i] / weightSum)

    const point = getPointByDistance(path, currentDistance)

    result.push(point)
  }

  result[result.length - 1] = path[path.length - 1]

  return result
}

function getCustomSpeedWeights(expression, totalMinutes) {
  const evaluate = compileSpeedExpression(expression)
  return sampleSpeedWeights(evaluate, totalMinutes)
}

function getSpeedWeightsFromCode(code, totalMinutes) {
  const source = String(code || '').trim()
  const match = source.match(/^function\s+speedProfile\s*\(\s*T\s*\)\s*\{\s*const\s+speedList\s*=\s*\[([\s\S]*)\]\s*;\s*return\s+speedList\s*;?\s*\}$/)
  if (!match) {
    throw new Error('函数代码格式不正确。请先用 const speedList = [...] 初始化列表，再 return speedList。')
  }

  const entries = splitTopLevel(match[1], ',').map(entry => entry.trim()).filter(Boolean)
  if (entries.length === 0 || entries.length > 200) {
    throw new Error('速度关联列表不能为空，且最多支持 200 个控制点。')
  }

  const controls = entries.map((entry, index) => {
    const objectMatch = entry.match(/^\{([\s\S]*)\}$/)
    if (!objectMatch) throw new Error(`第 ${index + 1} 个列表项必须是 { minute: 时间, speed: 速度 } 对象。`)
    const properties = {}
    for (const property of splitTopLevel(objectMatch[1], ',')) {
      const propertyMatch = property.trim().match(/^(minute|speed)\s*:\s*([\s\S]+)$/)
      if (!propertyMatch || properties[propertyMatch[1]]) {
        throw new Error(`第 ${index + 1} 个控制点只支持 minute 和 speed 两个字段，且不能重复。`)
      }
      properties[propertyMatch[1]] = propertyMatch[2]
    }
    if (!properties.minute || !properties.speed) {
      throw new Error(`第 ${index + 1} 个控制点缺少 minute 或 speed 字段。`)
    }

    const minute = compileSpeedExpression(properties.minute)({ t: 0, T: totalMinutes })
    const speed = compileSpeedExpression(properties.speed)({ t: minute, T: totalMinutes })
    if (!Number.isFinite(minute) || minute < 0 || minute > totalMinutes) {
      throw new Error(`第 ${index + 1} 个控制点的 minute 必须在 0 到 ${totalMinutes} 之间。`)
    }
    if (!Number.isFinite(speed) || speed <= 0) {
      throw new Error(`第 ${index + 1} 个控制点的 speed 必须是大于 0 的有限数值。`)
    }
    return { minute, speed }
  }).sort((a, b) => a.minute - b.minute)

  for (let index = 1; index < controls.length; index++) {
    if (controls[index].minute === controls[index - 1].minute) {
      throw new Error('控制点 minute 不能重复，请使用递增的时间。')
    }
  }

  return Array.from({ length: totalMinutes }, (_, index) => {
    const minute = index + 0.5
    let rightIndex = controls.findIndex(control => control.minute >= minute)
    if (rightIndex < 0) return controls[controls.length - 1].speed
    if (rightIndex === 0) return controls[0].speed
    const left = controls[rightIndex - 1]
    const right = controls[rightIndex]
    const ratio = (minute - left.minute) / (right.minute - left.minute)
    return left.speed + (right.speed - left.speed) * ratio
  })
}

function splitTopLevel(source, separator) {
  const parts = []
  let start = 0
  let parentheses = 0
  let braces = 0
  let brackets = 0

  for (let index = 0; index < source.length; index++) {
    const character = source[index]
    if (character === '(') parentheses++
    else if (character === ')') parentheses--
    else if (character === '{') braces++
    else if (character === '}') braces--
    else if (character === '[') brackets++
    else if (character === ']') brackets--
    else if (character === separator && parentheses === 0 && braces === 0 && brackets === 0) {
      parts.push(source.slice(start, index))
      start = index + 1
    }
  }
  parts.push(source.slice(start))
  return parts
}

function sampleSpeedWeights(evaluate, totalMinutes) {
  const weights = Array.from({ length: totalMinutes }, (_, index) => {
    const t = index + 0.5
    const speed = evaluate({ t, T: totalMinutes })
    if (!Number.isFinite(speed) || speed <= 0) {
      throw new Error(`速度函数在第 ${index + 1} 分钟计算结果无效，请确保结果始终大于 0。`)
    }
    return speed
  })
  return weights
}

function compileSpeedExpression(expression) {
  const source = String(expression || '').trim()
  if (!source || source.length > 200) {
    throw new Error('请输入不超过 200 个字符的速度函数。')
  }

  const tokens = source.match(/(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?|[a-zA-Z_][a-zA-Z_0-9]*|[()+\-*/^,]/gi) || []
  if (tokens.join('').toLowerCase() !== source.replace(/\s+/g, '').toLowerCase() || tokens.length > 300) {
    throw new Error('速度函数包含不支持的字符或格式。')
  }

  let cursor = 0
  const peek = () => tokens[cursor]
  const consume = () => tokens[cursor++]
  const functions = {
    sin: { fn: Math.sin, min: 1, max: 1 },
    cos: { fn: Math.cos, min: 1, max: 1 },
    tan: { fn: Math.tan, min: 1, max: 1 },
    abs: { fn: Math.abs, min: 1, max: 1 },
    sqrt: { fn: Math.sqrt, min: 1, max: 1 },
    log: { fn: Math.log, min: 1, max: 1 },
    exp: { fn: Math.exp, min: 1, max: 1 },
    floor: { fn: Math.floor, min: 1, max: 1 },
    ceil: { fn: Math.ceil, min: 1, max: 1 },
    round: { fn: Math.round, min: 1, max: 1 },
    min: { fn: Math.min, min: 1, max: 20 },
    max: { fn: Math.max, min: 1, max: 20 },
    pow: { fn: Math.pow, min: 2, max: 2 }
  }

  function parsePrimary() {
    const token = consume()
    if (token === undefined) throw new Error('速度函数表达式不完整。')
    if (token === '+') return parsePrimary()
    if (token === '-') return { type: 'negate', value: parsePrimary() }
    if (token === '(') {
      const value = parseExpression(0)
      if (consume() !== ')') throw new Error('速度函数括号不匹配。')
      return value
    }
    if (/^(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(token)) {
      return { type: 'number', value: Number(token) }
    }
    if (/^[a-zA-Z_]/.test(token)) {
      const name = token.toLowerCase()
      if (peek() === '(') {
        const spec = functions[name]
        if (!spec) throw new Error(`不支持函数 ${token}。`)
        consume()
        const args = []
        if (peek() !== ')') {
          do {
            args.push(parseExpression(0))
            if (peek() !== ',') break
            consume()
          } while (true)
        }
        if (consume() !== ')') throw new Error('函数参数括号不匹配。')
        if (args.length < spec.min || args.length > spec.max) throw new Error(`${token} 函数参数数量不正确。`)
        return { type: 'call', fn: spec.fn, args }
      }
      if (token === 't' || token === 'T') return { type: 'variable', name: token }
      if (name === 'pi') return { type: 'number', value: Math.PI }
      if (name === 'e') return { type: 'number', value: Math.E }
      throw new Error(`不支持变量 ${token}。`)
    }
    throw new Error(`无法识别表达式内容：${token}`)
  }

  function parseExpression(minPrecedence) {
    let left = parsePrimary()
    const precedence = { '+': 1, '-': 1, '*': 2, '/': 2, '^': 3 }
    while (precedence[peek()] >= minPrecedence) {
      const operator = consume()
      const level = precedence[operator]
      const right = parseExpression(level + (operator === '^' ? 0 : 1))
      left = { type: 'binary', operator, left, right }
    }
    return left
  }

  const tree = parseExpression(0)
  if (cursor !== tokens.length) throw new Error(`无法识别表达式内容：${tokens[cursor]}`)

  function evaluate(node, variables) {
    if (node.type === 'number') return node.value
    if (node.type === 'variable') return variables[node.name]
    if (node.type === 'negate') return -evaluate(node.value, variables)
    if (node.type === 'call') return node.fn(...node.args.map(arg => evaluate(arg, variables)))
    const left = evaluate(node.left, variables)
    const right = evaluate(node.right, variables)
    if (node.operator === '+') return left + right
    if (node.operator === '-') return left - right
    if (node.operator === '*') return left * right
    if (node.operator === '/') return left / right
    return left ** right
  }

  return variables => evaluate(tree, variables)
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


function drawRecoverPath(points) {
  clearMap()

  routeLine = new AMap.Polyline({
    path: points,
    strokeColor: '#ff0000',
    strokeWeight: 6,
    strokeOpacity: 0.9,
    lineJoin: 'round',
    lineCap: 'round'
  })

  startMarker = new AMap.Marker({
    position: points[0],
    title: '起点',
    label: {
      content: '起点',
      direction: 'top'
    }
  })

  endMarker = new AMap.Marker({
    position: points[points.length - 1],
    title: '终点',
    label: {
      content: '终点',
      direction: 'top'
    }
  })

  startCircle = new AMap.CircleMarker({
    center: points[0],
    radius: 8,
    strokeColor: '#ffffff',
    strokeWeight: 3,
    fillColor: '#22c55e',
    fillOpacity: 1,
    zIndex: 200
  })

  endCircle = new AMap.CircleMarker({
    center: points[points.length - 1],
    radius: 8,
    strokeColor: '#ffffff',
    strokeWeight: 3,
    fillColor: '#ef4444',
    fillOpacity: 1,
    zIndex: 200
  })

  map.add([routeLine, startMarker, endMarker, startCircle, endCircle])
  map.setFitView([routeLine, startMarker, endMarker])
}

function clearMap() {
  if (routeLine) map.remove(routeLine)
  if (startMarker) map.remove(startMarker)
  if (endMarker) map.remove(endMarker)
  if (startCircle) map.remove(startCircle)
  if (endCircle) map.remove(endCircle)

  routeLine = null
  startMarker = null
  endMarker = null
  startCircle = null
  endCircle = null
}

function handleFileUpload(event) {
  const file = event.target.files[0]

  if (!file) return

  fileName.value = file.name

  Papa.parse(file, {
    header: true,
    skipEmptyLines: true,
    complete: (result) => {
      batchRecoverList.value = result.data
        .filter(row =>
          row.track_id &&
          row.start_time &&
          row.end_time &&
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
          track_id: row.track_id,
          start_time: row.start_time,
          end_time: row.end_time,
          start_lng: row.start_lng,
          start_lng_dir: row.start_lng_dir,
          start_lat: row.start_lat,
          start_lat_dir: row.start_lat_dir,
          end_lng: row.end_lng,
          end_lng_dir: row.end_lng_dir,
          end_lat: row.end_lat,
          end_lat_dir: row.end_lat_dir,
          fluctuation: Math.min(
            1,
            Math.max(0, Number(row.fluctuation || 0.4))
          )
        }))
    }
  })
}


async function batchRecover() {
  if (batchRecoverList.value.length === 0) {
    alert('请先上传路径恢复 CSV 文件')
    return
  }

  batchRecoverResults.value = []
  batchMessage.value = ''

  for (const item of batchRecoverList.value) {
    try {
      const totalMinutes = getMinuteDiff(item.start_time, item.end_time)

      if (totalMinutes <= 0) {
        continue
      }

      const sLng = convertCoordinate(item.start_lng, item.start_lng_dir)
      const sLat = convertCoordinate(item.start_lat, item.start_lat_dir)
      const eLng = convertCoordinate(item.end_lng, item.end_lng_dir)
      const eLat = convertCoordinate(item.end_lat, item.end_lat_dir)

      const origin = `${sLng},${sLat}`
      const destination = `${eLng},${eLat}`

      const routeData = await searchDrivingRoute(origin, destination)

      if (
        !routeData.route ||
        !routeData.route.paths ||
        routeData.route.paths.length === 0
      ) {
        continue
      }

      const pathInfo = routeData.route.paths[0]
      const realRoadPath = getRoutePath(pathInfo.steps)

      const points = generateFluctuatedPathByRoute(
        realRoadPath,
        totalMinutes,
        Number(item.fluctuation)
      )

      points.forEach((point, index) => {
        let speed = 0

        if (index > 0) {
          const distance = AMap.GeometryUtil.distance(points[index - 1], point) / 1000
          speed = distance * 60
        }

        batchRecoverResults.value.push({
          track_id: item.track_id,
          time: addMinutesToTime(item.start_time, index),
          longitude: formatLng(point[0]),
          latitude: formatLat(point[1]),
          minute: index,
          speed_kmh: speed.toFixed(2)
        })
      })
    } catch (error) {
      console.error(error)
    }
  }

  batchMessage.value = `批量路径恢复完成，共生成 ${batchRecoverResults.value.length} 条轨迹点数据。`
}

function exportResult() {
  if (batchRecoverResults.value.length === 0) {
    alert('暂无可导出的结果')
    return
  }

  if (exportType.value === 'csv') {
    exportCSV()
  } else {
    exportJSON()
  }

  alert(`导出成功，文件格式为 ${exportType.value.toUpperCase()}，内容包含轨迹编号、时间、经度、纬度、分钟序号和速度。`)
}

function exportCSV() {
  const csv = Papa.unparse(batchRecoverResults.value)
  downloadFile(csv, 'path_recover_result.csv', 'text/csv;charset=utf-8;')
}

function exportJSON() {
  const json = JSON.stringify(batchRecoverResults.value, null, 2)
  downloadFile(json, 'path_recover_result.json', 'application/json;charset=utf-8;')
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
.recover-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 3fr);
  align-items: start;
  align-content: start;
  gap: 20px;
  min-height: 100vh;
  padding: clamp(16px, 3vw, 28px);
  background-color: #f5f7fb;
}

.left-panel {
  min-width: 0;
}

.left-panel > :last-child {
  margin-bottom: 0;
}

.right-map {
  box-sizing: border-box;
  align-self: stretch;
  contain: size;
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: clamp(12px, 2vw, 20px);
  background: white;
  border: 1px solid #e5e7eb;
  border-radius: 16px;
}

.right-map h2 {
  margin-bottom: 12px;
}

#recover-map {
  width: 100%;
  flex: 1;
  min-height: 0;
  border-radius: 12px;
  overflow: hidden;
}

@media (max-width: 760px) {
  .recover-page {
    grid-template-columns: minmax(0, 1fr);
  }

  .right-map {
    contain: none;
  }

  #recover-map {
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

input {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  padding: 12px;
  margin-bottom: 14px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  font-size: 15px;
}

.time-fields,
.coordinate-grid {
  display: grid;
  gap: 8px;
}

.time-fields {
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 120px), 1fr));
}

.time-fields label,
.coordinate-heading {
  min-width: 0;
  font-weight: 600;
}

.coordinate-heading {
  margin-bottom: 8px;
}

.coordinate-grid {
  grid-template-columns: minmax(0, 1.4fr) minmax(62px, 0.95fr) minmax(0, 1.4fr) minmax(62px, 0.95fr);
  margin-bottom: 14px;
}

.coordinate-grid input {
  margin-bottom: 0;
  min-width: 0;
  padding: 10px 8px;
  font-size: 14px;
}

.coordinate-grid select {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  padding: 8px 4px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  font-size: 13px;
  background-color: white;
}

.label {
  display: block;
  margin-bottom: 8px;
  color: #333;
}

.mode-select {
  box-sizing: border-box;
  width: 100%;
  padding: 12px;
  margin: 0 0 14px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
  font-size: 15px;
}

.custom-profile-fields {
  margin-top: 4px;
}

.speed-constraints {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 10px;
}

.speed-constraints label {
  min-width: 0;
  color: #4b5a52;
  font-size: 12px;
  line-height: 1.4;
}

.speed-constraints input {
  margin: 5px 0 0;
  padding: 9px 7px;
  font-size: 13px;
}

.constraint-range {
  display: block;
  margin-top: 3px;
  color: #77837c;
  font-size: 11px;
}

.custom-profile-fields textarea {
  box-sizing: border-box;
  display: block;
  width: 100%;
  min-width: 0;
  margin-bottom: 12px;
  padding: 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  color: #273444;
  background: #fbfdff;
  font: 13px/1.55 Consolas, 'Courier New', monospace;
  resize: vertical;
}

.field-hint {
  margin: -6px 0 14px;
  color: #68756e;
  font-size: 13px;
  line-height: 1.55;
}

.mode-help {
  margin-top: 8px;
  padding: 12px 14px;
  border: 1px solid #e1e9e4;
  border-radius: 10px;
  background: #f8fbf9;
  color: #46574e;
  font-size: 13px;
  line-height: 1.55;
}

.mode-help summary {
  color: #2f8064;
  cursor: pointer;
  font-weight: 600;
}

.mode-help h3 {
  margin: 14px 0 4px;
  color: #315e4e;
  font-size: 14px;
}

.mode-help p {
  margin: 4px 0 8px;
}

.mode-help pre {
  max-width: 100%;
  overflow-x: auto;
  margin: 8px 0;
  padding: 10px;
  border-radius: 7px;
  background: #eef3f0;
  color: #263b32;
  font: 12px/1.5 Consolas, 'Courier New', monospace;
  white-space: pre;
}

.mode-help ul {
  padding-left: 20px;
}

button {
  width: 100%;
  padding: 12px 20px;
  background-color: #2563eb;
  color: white;
  border: none;
  border-radius: 8px;
  cursor: pointer;
  margin-top: 6px;
}

button:hover {
  background-color: #1d4ed8;
}

.query-heading {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.section .query-heading h2 {
  margin: 0;
}

.query-heading .query-action {
  width: auto;
  margin: 0;
  padding: 8px 12px;
  white-space: nowrap;
}

.batch-heading .file-help-button {
  grid-column: 1 / -1;
  justify-self: start;
}

button.file-help-button {
  width: auto;
  padding: 3px 8px;
  margin: 0;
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
  box-sizing: border-box;
  margin: auto;
  width: min(640px, calc(100% - 32px));
  max-height: 80vh;
  overflow-y: auto;
  overflow-wrap: anywhere;
  padding: 24px;
  border: 1px solid #d1d5db;
  border-radius: 12px;
  background: white;
  color: #111827;
  line-height: 1.6;
}

.file-help-dialog::backdrop {
  background: rgb(15 23 42 / 45%);
}

.file-help-dialog ul {
  padding-inline-start: 20px;
  margin-bottom: 12px;
}

.result p {
  margin-bottom: 8px;
  color: #333;
}

.result-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.result-heading h3 {
  margin: 0;
}

button.chart-toggle {
  width: auto;
  flex: none;
  margin: 0;
  padding: 8px 12px;
  background: #edf4ff;
  color: #2563eb;
  font-size: 14px;
}

button.chart-toggle:hover {
  background: #dbeafe;
}

.speed-chart-dialog {
  box-sizing: border-box;
  width: min(760px, calc(100% - 32px));
  max-width: 760px;
  max-height: min(80vh, 560px);
  margin: auto;
  padding: 22px;
  overflow: auto;
  border: 1px solid #dce5e0;
  border-radius: 18px;
  background: #fff;
  color: #263b32;
  box-shadow: 0 24px 80px rgb(15 23 42 / 22%);
}

.speed-chart-dialog::backdrop {
  background: rgb(24 39 34 / 48%);
  backdrop-filter: blur(2px);
}

.speed-chart-dialog-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.speed-chart-dialog-heading h3 {
  margin: 0;
  color: #2f8064;
  font-size: 20px;
}

button.chart-close {
  width: 34px;
  height: 34px;
  flex: none;
  margin: 0;
  padding: 0;
  border-radius: 50%;
  background: #edf5f0;
  color: #315e4e;
  font-size: 24px;
  line-height: 1;
}

button.chart-close:hover {
  background: #dcebe2;
}

.speed-chart {
  margin-top: 18px;
  padding: 16px 16px 8px;
  border: 1px solid #e5eaf2;
  border-radius: 10px;
  background: #fbfdff;
}

.chart-title {
  margin-bottom: 8px;
  color: #1f2937;
  font-size: 14px;
  font-weight: 600;
}

.chart-title span {
  margin-left: 4px;
  color: #6b7280;
  font-size: 12px;
  font-weight: 400;
}

.speed-chart svg {
  display: block;
  width: 100%;
  height: 240px;
  overflow: visible;
}

.chart-grid {
  stroke: #e5eaf2;
  stroke-width: 1;
}

.chart-axis-label {
  fill: #6b7280;
  font-size: 11px;
}

.chart-line {
  fill: none;
  stroke: #2f8064;
  stroke-width: 3;
  stroke-linecap: round;
  stroke-linejoin: round;
  vector-effect: non-scaling-stroke;
}

.chart-point {
  fill: #2f8064;
  stroke: white;
  stroke-width: 1.5;
  vector-effect: non-scaling-stroke;
}

.minute-table {
  max-height: 360px;
  overflow-y: auto;
}

.table-header,
.table-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px solid #e5e7eb;
  font-size: 13px;
  overflow-wrap: anywhere;
}

.table-header {
  font-weight: bold;
  color: #2563eb;
}

.table-row {
  color: #333;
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

.batch-table {
  max-height: 360px;
  overflow-y: auto;
}

.table-tip {
  margin-top: 12px;
  color: #666;
  font-size: 13px;
}

.batch-table .table-header,
.batch-table .table-row {
  grid-template-columns: repeat(5, minmax(0, 1fr));
}
</style>
